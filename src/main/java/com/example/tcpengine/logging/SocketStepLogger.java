package com.example.tcpengine.logging;

import com.example.tcpengine.charset.ProtocolCharset;
import com.example.tcpengine.frame.TcpFrame;
import org.slf4j.Logger;

/**
 * 요청·응답 처리 단계별 로그를 출력함.
 * <p>
 * txKey는 {@link TxKeyMdc}로 출력하며, 메시지 본문에는 중복 포함하지 않음.
 * fullMessage 로그는 부하테스트 시 과도하므로 DEBUG 레벨로 출력함.
 */
public final class SocketStepLogger {

    private static final int MAX_LOG_LENGTH = 300;

    private final Logger logger;

    public SocketStepLogger(Logger logger) {
        this.logger = logger;
    }

    public void logRequestFullMessage(TcpFrame frame) {
        logger.debug("request fullMessage=[{}]", formatFullMessage(frame.toBytes()));
    }

    public void logResponseFullMessage(TcpFrame frame) {
        logger.debug("response fullMessage=[{}]", formatFullMessage(frame.toBytes()));
    }

    public void responseWriteStart() {
        logger.info("response write start");
    }

    public void responseWriteEnd(long writeStartNanos) {
        logger.info("response write end elapsedMs={}", elapsedMs(writeStartNanos));
    }

    public void socketCloseStart() {
        logger.info("socket close start");
    }

    public void socketCloseEnd(long closeStartNanos) {
        logger.info("socket close end elapsedMs={}", elapsedMs(closeStartNanos));
    }

    public void logProcessElapsedMs(long processElapsedMs) {
        logger.info("processElapsedMs={}ms", processElapsedMs);
    }

    public void logEndToEndElapsedMs(long endToEndElapsedMs) {
        logger.info("endToEndElapsedMs={}ms", endToEndElapsedMs);
    }

    private String formatFullMessage(byte[] frameBytes) {
        String message = toLogString(frameBytes);
        if (message.length() <= MAX_LOG_LENGTH) {
            return message;
        }
        return message.substring(0, MAX_LOG_LENGTH) + "...(truncated)";
    }

    private String toLogString(byte[] bytes) {
        return new String(bytes, ProtocolCharset.charset())
                .replace("\n", "")
                .replace("\r", "");
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
