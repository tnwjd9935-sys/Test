package com.example.tcpengine.charset;

import java.nio.charset.Charset;

/**
 * TCP 전문 문자열 ↔ byte 변환 시 사용하는 charset 기준을 제공함.
 * <p>
 * {@link Charset#defaultCharset()}을 반환하므로 JVM 실행 옵션({@code -Dfile.encoding})에 따라
 * 인코딩이 결정됨. 소스에 EUC-KR/UTF-8을 직접 고정하지 않음.
 * <p>
 * 사용처: {@link com.example.tcpengine.frame.LengthHeaderFrameDecoder},
 * {@link com.example.tcpengine.frame.TcpFrame}, {@link com.example.tcpengine.frame.TcpResponseFactory}
 */
public final class ProtocolCharset {

    private ProtocolCharset() {
    }

    /** TCP 전문 처리에 사용할 charset을 반환함. */
    public static Charset charset() {
        return Charset.defaultCharset();
    }
}
