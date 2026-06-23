package com.example.tcpengine.frame;

import com.example.tcpengine.charset.ProtocolCharset;

/**
 * {@link LengthHeaderFrameDecoder}가 조립한 TCP 전문 1건을 담는 순수 데이터 객체(DTO).
 * <p>
 * 전문 구조: {@code [8자리 길이헤더][body]}<br>
 * body 구조: {@code [16 txKey][5 fixedCode][51 reserved][payload]}
 * <p>
 * 응답 생성 로직은 {@link TcpResponseFactory}에 분리되어 있음.
 * 이 클래스는 데이터 보관과 {@link #toBytes()} 직렬화만 담당함.
 */
public record TcpFrame(
        int length,
        String header,
        String txKey,
        String fixedCode,
        String reserved,
        byte[] payload,
        int totalBytes
) {

    /** 8자리 ASCII 길이 헤더 byte 수 */
    public static final int HEADER_LENGTH = 8;
    /** 거래키(txKey) byte 수 */
    public static final int TX_KEY_LENGTH = 16;
    /** 기관 고정코드(fixedCode) byte 수 */
    public static final int FIXED_CODE_LENGTH = 5;
    /** reserved 영역 byte 수 */
    public static final int RESERVED_LENGTH = 51;
    /** body 최소 byte 수 (txKey + fixedCode + reserved, payload 제외) */
    public static final int MIN_BODY_LENGTH = TX_KEY_LENGTH + FIXED_CODE_LENGTH + RESERVED_LENGTH;

    /**
     * 전문을 wire format byte 배열로 직렬화함.
     * <p>
     * 순서: header → txKey → fixedCode → reserved → payload
     */
    public byte[] toBytes() {
        byte[] headerBytes = header.getBytes(ProtocolCharset.charset());
        byte[] txKeyBytes = txKey.getBytes(ProtocolCharset.charset());
        byte[] fixedCodeBytes = fixedCode.getBytes(ProtocolCharset.charset());
        byte[] reservedBytes = reserved.getBytes(ProtocolCharset.charset());

        byte[] frame = new byte[totalBytes];
        int offset = 0;
        System.arraycopy(headerBytes, 0, frame, offset, headerBytes.length);
        offset += headerBytes.length;
        System.arraycopy(txKeyBytes, 0, frame, offset, txKeyBytes.length);
        offset += txKeyBytes.length;
        System.arraycopy(fixedCodeBytes, 0, frame, offset, fixedCodeBytes.length);
        offset += fixedCodeBytes.length;
        System.arraycopy(reservedBytes, 0, frame, offset, reservedBytes.length);
        offset += reservedBytes.length;
        System.arraycopy(payload, 0, frame, offset, payload.length);
        return frame;
    }
}
