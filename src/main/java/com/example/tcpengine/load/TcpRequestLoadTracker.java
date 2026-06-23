package com.example.tcpengine.load;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Netty TCP 서버 전역 부하테스트 관측 카운터.
 * <p>
 * 채널(연결) 지표와 요청(처리) 지표를 분리하여 JMeter 부하 테스트 시
 * 동시 연결 수·동시 처리 수를 각각 확인할 수 있게 함.
 * <p>
 * INFO 로그에는 active/maxActive만 출력하고, 누적 건수(total)는 getter로만 조회함.
 * 향후 Semaphore 기반 동시 요청 제한 시 {@link #begin()} / {@link #releasePermit()}에 확장 가능.
 */
@Component
public class TcpRequestLoadTracker {

    private static final Logger log = LoggerFactory.getLogger(TcpRequestLoadTracker.class);

    private final AtomicInteger activeChannelCount = new AtomicInteger(0);
    private final AtomicInteger maxActiveChannelCount = new AtomicInteger(0);
    private final AtomicLong totalAcceptedCount = new AtomicLong(0);

    private final AtomicInteger activeRequestCount = new AtomicInteger(0);
    private final AtomicInteger maxActiveRequestCount = new AtomicInteger(0);
    private final AtomicLong totalRequestCount = new AtomicLong(0);

    // 향후 동시 요청 제한: private final Semaphore concurrencyLimit = new Semaphore(maxConcurrent);

    /** 허용된 TCP 채널이 연결되었을 때 호출함. */
    public void onChannelAccepted(String remoteAddress) {
        totalAcceptedCount.incrementAndGet();
        int activeChannel = activeChannelCount.incrementAndGet();
        updateMaxActiveChannel(activeChannel);

        log.info("[LOAD-CHANNEL] accepted activeChannel={}, maxActiveChannel={}, remote={}",
                activeChannel,
                maxActiveChannelCount.get(),
                remoteAddress);
    }

    /** TCP 채널이 종료되었을 때 호출함. accept된 채널에 대해서만 호출해야 함. */
    public void onChannelClosed() {
        int activeChannel = decrementChannelSafely();

        log.info("[LOAD-CHANNEL] closed activeChannel={}, maxActiveChannel={}",
                activeChannel,
                maxActiveChannelCount.get());
    }

    /**
     * 요청 전문 decode 완료 후 업무 처리 시작 시 호출함.
     *
     * @return 반드시 응답 완료·예외·연결 종료 시 해제할 {@link RequestLoadHandle}
     */
    public RequestLoadHandle begin() {
        // 향후: concurrencyLimit.acquire(); 또는 tryAcquire()로 거부 응답 처리

        totalRequestCount.incrementAndGet();
        int activeRequest = activeRequestCount.incrementAndGet();
        updateMaxActiveRequest(activeRequest);

        log.info("[LOAD-REQUEST] start activeRequest={}, maxActiveRequest={}",
                activeRequest,
                maxActiveRequestCount.get());

        return new RequestLoadHandle(this);
    }

    void onRequestComplete(boolean success) {
        int activeRequest = decrementRequestSafely();
        releasePermit();

        log.info("[LOAD-REQUEST] complete activeRequest={}, maxActiveRequest={}, success={}",
                activeRequest,
                maxActiveRequestCount.get(),
                success);
    }

    void onRequestError(String error) {
        int activeRequest = decrementRequestSafely();
        releasePermit();

        log.info("[LOAD-REQUEST] error activeRequest={}, maxActiveRequest={}, error={}",
                activeRequest,
                maxActiveRequestCount.get(),
                error);
    }

    private int decrementChannelSafely() {
        int activeChannel = activeChannelCount.decrementAndGet();
        if (activeChannel < 0) {
            activeChannelCount.set(0);
            log.warn("[LOAD-CHANNEL] activeChannel went negative; reset to 0");
            return 0;
        }
        return activeChannel;
    }

    private int decrementRequestSafely() {
        int activeRequest = activeRequestCount.decrementAndGet();
        if (activeRequest < 0) {
            activeRequestCount.set(0);
            log.warn("[LOAD-REQUEST] activeRequest went negative; reset to 0");
            return 0;
        }
        return activeRequest;
    }

    private void updateMaxActiveChannel(int currentActive) {
        maxActiveChannelCount.accumulateAndGet(currentActive, Math::max);
    }

    private void updateMaxActiveRequest(int currentActive) {
        maxActiveRequestCount.accumulateAndGet(currentActive, Math::max);
    }

    private void releasePermit() {
        // 향후: concurrencyLimit.release();
    }

    public int getActiveChannelCount() {
        return activeChannelCount.get();
    }

    public int getMaxActiveChannelCount() {
        return maxActiveChannelCount.get();
    }

    public long getTotalAcceptedCount() {
        return totalAcceptedCount.get();
    }

    public int getActiveRequestCount() {
        return activeRequestCount.get();
    }

    public int getMaxActiveRequestCount() {
        return maxActiveRequestCount.get();
    }

    public long getTotalRequestCount() {
        return totalRequestCount.get();
    }
}
