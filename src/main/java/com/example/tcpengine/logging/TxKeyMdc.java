package com.example.tcpengine.logging;

import org.slf4j.MDC;

import java.util.Map;

/**
 * 거래키(txKey)를 SLF4J MDC에 넣어 logback 포맷에서 출력함.
 * <p>
 * txKey가 없을 때는 16자리 공백({@link #EMPTY_TX_KEY})을 사용함.
 */
public final class TxKeyMdc {

    public static final String KEY = "txKey";
    public static final String EMPTY_TX_KEY = "                ";

    private TxKeyMdc() {
    }

    public static void set(String txKey) {
        if (txKey == null || txKey.isBlank()) {
            MDC.put(KEY, EMPTY_TX_KEY);
            return;
        }
        MDC.put(KEY, txKey);
    }

    /** txKey 없는 로그용으로 16자리 공백을 설정함. */
    public static void clear() {
        MDC.put(KEY, EMPTY_TX_KEY);
    }

    /** 비동기 콜백(writeAndFlush listener 등)에서 txKey를 복원하기 위해 현재 MDC를 복사함. */
    public static Map<String, String> capture() {
        Map<String, String> context = MDC.getCopyOfContextMap();
        if (context == null) {
            return Map.of(KEY, EMPTY_TX_KEY);
        }
        return context;
    }

    /**
     * 캡처한 MDC를 복원함. {@link Scope#close()} 호출 시 이전 MDC로 되돌림.
     */
    public static Scope open(Map<String, String> context) {
        Map<String, String> previous = MDC.getCopyOfContextMap();
        if (context == null || context.isEmpty()) {
            clear();
        } else {
            MDC.setContextMap(context);
        }
        return new Scope(previous);
    }

    public static final class Scope implements AutoCloseable {

        private final Map<String, String> previous;

        private Scope(Map<String, String> previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (previous == null || previous.isEmpty()) {
                MDC.clear();
                MDC.put(KEY, EMPTY_TX_KEY);
                return;
            }
            MDC.setContextMap(previous);
        }
    }
}
