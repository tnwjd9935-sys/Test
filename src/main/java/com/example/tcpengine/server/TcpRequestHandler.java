package com.example.tcpengine.server;

import com.example.tcpengine.frame.LengthHeaderFrameDecoder;
import com.example.tcpengine.frame.TcpFrame;
import com.example.tcpengine.frame.TcpResponseFactory;
import com.example.tcpengine.load.RequestLoadHandle;
import com.example.tcpengine.load.TcpRequestLoadTracker;
import com.example.tcpengine.logging.SocketStepLogger;
import com.example.tcpengine.logging.TxKeyMdc;
import com.example.tcpengine.security.AllowedIpChecker;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * TCP 요청 수신 → 응답 전송 → 소켓 종료를 담당하는 Netty Handler.
 * <p>
 * {@link LengthHeaderFrameDecoder}가 넘겨준 {@link TcpFrame} 1건을 처리함.
 * Handler는 Netty EventLoop 스레드에서 실행되므로 blocking 호출(DB 대기 등)을 넣으면
 * 같은 EventLoop의 다른 연결 I/O도 함께 멈춤.
 * <p>
 * 처리 흐름:
 * <ol>
 *   <li>연결 수립 시 허용 IP 검증 및 채널 카운터 증가 ({@link TcpRequestLoadTracker#onChannelAccepted(String)})</li>
 *   <li>요청 수신 시 부하 카운터 증가 ({@link TcpRequestLoadTracker#begin()})</li>
 *   <li>{@link TcpResponseFactory}로 응답 전문 생성 후 {@code writeAndFlush}</li>
 *   <li>write 완료 후 부하 카운터 감소 및 소켓 close</li>
 * </ol>
 */
public class TcpRequestHandler extends SimpleChannelInboundHandler<TcpFrame> {

    private static final Logger log = LoggerFactory.getLogger(TcpRequestHandler.class);
    private static final AttributeKey<Long> ACCEPT_TIME_KEY = AttributeKey.valueOf("acceptTime");
    private static final AttributeKey<Long> REQUEST_RECEIVED_TIME_KEY = AttributeKey.valueOf("requestReceivedTime");

    /** 채널당 아직 해제되지 않은 부하 측정 핸들. MULTI_REQUEST 등 동시 다건 처리 대비 */
    private static final AttributeKey<Queue<RequestLoadHandle>> PENDING_LOAD_HANDLES_KEY =
            AttributeKey.valueOf("pendingLoadHandles");

    private final AllowedIpChecker allowedIpChecker;
    private final TcpResponseFactory tcpResponseFactory;
    private final TcpRequestLoadTracker requestLoadTracker;

    public TcpRequestHandler(
            AllowedIpChecker allowedIpChecker,
            TcpResponseFactory tcpResponseFactory,
            TcpRequestLoadTracker requestLoadTracker) {
        this.allowedIpChecker = allowedIpChecker;
        this.tcpResponseFactory = tcpResponseFactory;
        this.requestLoadTracker = requestLoadTracker;
    }

    /**
     * TCP 연결 수립 시 호출됨. 허용 IP가 아니면 즉시 close함.
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        InetSocketAddress remote = (InetSocketAddress) ctx.channel().remoteAddress();
        if (!allowedIpChecker.isAllowed(remote)) {
            log.warn("rejected connection from {}",
                    remote != null ? remote.getAddress().getHostAddress() : "unknown");
            ctx.close();
            return;
        }
        log.info("socket accepted remote={}", remote.getAddress().getHostAddress());
        ctx.channel().attr(ACCEPT_TIME_KEY).set(System.currentTimeMillis());
        requestLoadTracker.onChannelAccepted(remote.getAddress().getHostAddress());
    }

    /**
     * Decoder가 조립한 전문 1건을 수신함. 전문 1건당 1회 호출됨.
     */
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, TcpFrame frame) {
        TxKeyMdc.set(frame.txKey());
        Map<String, String> mdcContext = TxKeyMdc.capture();

        RequestLoadHandle loadHandle = null;
        try {
            loadHandle = requestLoadTracker.begin();
            registerPendingHandle(ctx, loadHandle);
            final RequestLoadHandle activeLoadHandle = loadHandle;

            long requestReceivedTime = System.currentTimeMillis();
            ctx.channel().attr(REQUEST_RECEIVED_TIME_KEY).set(requestReceivedTime);

            log.info("request received connectElapsedMs={}ms header={} bodyBytes={} payloadBytes={}",
                    elapsedSinceAccept(ctx, requestReceivedTime),
                    frame.header(),
                    frame.length(),
                    frame.payload().length);

            SocketStepLogger stepLogger = new SocketStepLogger(log);
            stepLogger.logRequestFullMessage(frame);

            TcpFrame responseFrame = tcpResponseFactory.success(frame);

            stepLogger.responseWriteStart();
            long writeStart = System.nanoTime();

            // active 카운트는 writeAndFlush Future 완료 시(성공/실패 모두) 감소함
            ctx.writeAndFlush(Unpooled.wrappedBuffer(responseFrame.toBytes()))
                    .addListener(writeFuture -> {
                        try (TxKeyMdc.Scope ignored = TxKeyMdc.open(mdcContext)) {
                            boolean success = writeFuture.isSuccess();
                            if (!success) {
                                Throwable cause = writeFuture.cause();
                                log.warn("response write failed type={} message={}",
                                        cause != null ? cause.getClass().getName() : "unknown",
                                        cause != null ? cause.getMessage() : "unknown",
                                        cause);
                            } else {
                                stepLogger.responseWriteEnd(writeStart);
                                stepLogger.logResponseFullMessage(responseFrame);
                                stepLogger.socketCloseStart();
                                long closeStart = System.nanoTime();
                                ctx.close().addListener(closeFuture -> {
                                    try (TxKeyMdc.Scope ignoredClose = TxKeyMdc.open(mdcContext)) {
                                        stepLogger.socketCloseEnd(closeStart);
                                        long closeEndTime = System.currentTimeMillis();
                                        stepLogger.logEndToEndElapsedMs(elapsedSinceAccept(ctx, closeEndTime));
                                    }
                                });
                            }

                            activeLoadHandle.complete(success);
                            unregisterPendingHandle(ctx, activeLoadHandle);

                            if (!success) {
                                ctx.close();
                            }
                        }
                    });
        } catch (RuntimeException e) {
            if (loadHandle != null) {
                loadHandle.fail(e.getClass().getName() + ": " + e.getMessage());
                unregisterPendingHandle(ctx, loadHandle);
            }
            throw e;
        } finally {
            TxKeyMdc.clear();
        }
    }

    /** 클라이언트가 응답 전에 연결을 끊은 경우 등, 미해제 부하 핸들을 정리함. */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        failAllPendingHandles(ctx, "channel inactive");
        if (ctx.channel().attr(ACCEPT_TIME_KEY).get() != null) {
            requestLoadTracker.onChannelClosed();
        }
        super.channelInactive(ctx);
    }

    /** IdleStateHandler가 발생시킨 read idle timeout 이벤트 처리. */
    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent idleEvent && idleEvent.state() == IdleState.READER_IDLE) {
            log.info("read idle timeout connectElapsedMs={}ms", elapsedSinceAccept(ctx, System.currentTimeMillis()));
            failAllPendingHandles(ctx, "read idle timeout");
            ctx.close();
            return;
        }
        super.userEventTriggered(ctx, evt);
    }

    /** 파이프라인 예외 발생 시 미해제 부하 핸들을 정리하고 채널을 닫음. */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("channel error type={} message={}",
                cause.getClass().getName(),
                cause.getMessage(),
                cause);
        failAllPendingHandles(ctx, cause.getClass().getName() + ": " + cause.getMessage());
        ctx.close();
    }

    private void registerPendingHandle(ChannelHandlerContext ctx, RequestLoadHandle handle) {
        Queue<RequestLoadHandle> pendingHandles = ctx.channel().attr(PENDING_LOAD_HANDLES_KEY).get();
        if (pendingHandles == null) {
            pendingHandles = new ConcurrentLinkedQueue<>();
            ctx.channel().attr(PENDING_LOAD_HANDLES_KEY).set(pendingHandles);
        }
        pendingHandles.add(handle);
    }

    private void unregisterPendingHandle(ChannelHandlerContext ctx, RequestLoadHandle handle) {
        Queue<RequestLoadHandle> pendingHandles = ctx.channel().attr(PENDING_LOAD_HANDLES_KEY).get();
        if (pendingHandles != null) {
            pendingHandles.remove(handle);
        }
    }

    /** 채널 종료·예외 시 아직 해제되지 않은 모든 요청 카운터를 내림. */
    private void failAllPendingHandles(ChannelHandlerContext ctx, String error) {
        Queue<RequestLoadHandle> pendingHandles = ctx.channel().attr(PENDING_LOAD_HANDLES_KEY).getAndSet(null);
        if (pendingHandles == null) {
            return;
        }
        for (RequestLoadHandle handle : pendingHandles) {
            handle.fail(error);
        }
        pendingHandles.clear();
    }

    private long elapsedSinceAccept(ChannelHandlerContext ctx, long now) {
        Long acceptTime = ctx.channel().attr(ACCEPT_TIME_KEY).get();
        if (acceptTime == null) {
            return 0L;
        }
        return now - acceptTime;
    }
}
