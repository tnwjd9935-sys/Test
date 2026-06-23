package com.example.tcpengine.logging;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * logback 패턴에서 txKey를 출력함. MDC에 값이 없으면 16자리 공백을 출력함.
 */
public class TxKeyConverter extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent event) {
        String txKey = event.getMDCPropertyMap().get(TxKeyMdc.KEY);
        if (txKey == null || txKey.isBlank()) {
            return TxKeyMdc.EMPTY_TX_KEY;
        }
        return txKey;
    }
}
