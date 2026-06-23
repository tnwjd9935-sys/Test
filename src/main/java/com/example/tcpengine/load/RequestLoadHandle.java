package com.example.tcpengine.load;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 요청 1건에 대한 부하 측정 "입장권".
 * <p>
 * {@link TcpRequestLoadTracker#begin()} 호출 시 생성되며,
 * 응답 전송 완료·예외·연결 종료 시 {@link #complete(boolean)} 또는 {@link #fail()}로
 * 반드시 한 번만 해제해야 함.
 * <p>
 * {@link AtomicBoolean}으로 중복 해제를 막아 active 카운트가 음수로 내려가지 않게 함.
 */
public final class RequestLoadHandle {

    private final TcpRequestLoadTracker tracker;
    private final AtomicBoolean released = new AtomicBoolean(false);

    RequestLoadHandle(TcpRequestLoadTracker tracker) {
        this.tracker = tracker;
    }

    /**
     * writeAndFlush Future 완료 시 호출함.
     *
     * @param success 응답 전송 성공 여부 (실패 시에도 active 카운트는 감소함)
     */
    public void complete(boolean success) {
        if (released.compareAndSet(false, true)) {
            tracker.onRequestComplete(success);
        }
    }

    /** 예외·연결 강제 종료 등 비정상 경로에서 호출함. */
    public void fail() {
        fail("unknown");
    }

    /** 예외·연결 강제 종료 등 비정상 경로에서 호출함. */
    public void fail(String error) {
        if (released.compareAndSet(false, true)) {
            tracker.onRequestError(error != null ? error : "unknown");
        }
    }
}
