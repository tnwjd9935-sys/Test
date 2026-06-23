package com.example.tcpengine.server;

import com.example.tcpengine.config.NettyProperties;
import com.example.tcpengine.frame.LengthHeaderFrameDecoder;
import com.example.tcpengine.frame.TcpResponseFactory;
import com.example.tcpengine.load.TcpRequestLoadTracker;
import com.example.tcpengine.security.AllowedIpChecker;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 클라이언트 TCP 연결마다 Netty Handler 파이프라인을 구성함.
 * <p>
 * {@link com.example.tcpengine.config.NettyConfiguration}의 {@link io.netty.bootstrap.ServerBootstrap}이
 * 이 클래스를 {@code childHandler}로 등록하며, 새 연결 수립 시 {@link #initChannel(SocketChannel)}이 호출됨.
 * <p>
 * 파이프라인 순서 (앞 → 뒤, 수신 데이터 흐름):
 * <ol>
 *   <li>{@link IdleStateHandler} — 수신 idle 감지 (기존 {@code Socket.setSoTimeout} 대응)</li>
 *   <li>{@link LengthHeaderFrameDecoder} — byte 스트림 → {@link com.example.tcpengine.frame.TcpFrame} 변환</li>
 *   <li>{@link TcpRequestHandler} — 비즈니스 처리, 응답 전송, 연결 종료</li>
 * </ol>
 */
@Component
public class NettyServerInitializer extends ChannelInitializer<SocketChannel> {

    private final NettyProperties properties;
    private final AllowedIpChecker allowedIpChecker;
    private final TcpResponseFactory tcpResponseFactory;
    private final TcpRequestLoadTracker requestLoadTracker;

    public NettyServerInitializer(
            NettyProperties properties,
            AllowedIpChecker allowedIpChecker,
            TcpResponseFactory tcpResponseFactory,
            TcpRequestLoadTracker requestLoadTracker) {
        this.properties = properties;
        this.allowedIpChecker = allowedIpChecker;
        this.tcpResponseFactory = tcpResponseFactory;
        this.requestLoadTracker = requestLoadTracker;
    }

    /**
     * 채널 1개당 Handler 체인을 등록함.
     * Handler 인스턴스는 연결마다 새로 생성됨 (상태 공유 없음, Thread-safe).
     */
    @Override
    protected void initChannel(SocketChannel ch) {
        int idleTimeoutSeconds = properties.server().idleTimeoutSeconds();
        ch.pipeline()
                // 수신 데이터가 idleTimeoutSeconds 동안 없으면 READER_IDLE 이벤트 발생
                .addLast(new IdleStateHandler(idleTimeoutSeconds, 0, 0, TimeUnit.SECONDS))
                // byte 스트림을 TcpFrame 1건씩 조립
                .addLast(new LengthHeaderFrameDecoder(
                        properties.server().maxBodyLength(),
                        properties.server().minFrameLength()))
                // 요청 처리·응답·부하 카운터·IP 검증
                .addLast(new TcpRequestHandler(allowedIpChecker, tcpResponseFactory, requestLoadTracker));
    }
}
