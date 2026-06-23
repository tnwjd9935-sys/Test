package com.example.tcpengine.frame;

import com.example.tcpengine.charset.ProtocolCharset;
import org.springframework.stereotype.Component;

/**
 * TCP 정상 응답 전문을 생성하는 Spring Bean.
 * <p>
 * {@link TcpFrame}은 전문 데이터만 보관하고, 응답 생성 책임은 이 컴포넌트가 담당함.
 * 향후 실패 응답({@code res_cd != 0000}) 등도 이 클래스에 추가할 수 있음.
 */
@Component
public class TcpResponseFactory {

    private static final String US = "\u001F";
    private static final String RESPONSE_PAYLOAD_TEXT = "res_cd=0000" + US + "res_msg=정상처리" + US;

    /**
     * 요청 전문의 txKey를 유지한 정상 처리 응답 {@link TcpFrame}을 생성함.
     */
    public TcpFrame success(TcpFrame requestFrame) {
        return success(requestFrame.txKey());
    }

    /**
     * 지정 txKey로 정상 처리 응답 {@link TcpFrame}을 생성함.
     * <p>
     * fixedCode·reserved는 공백으로 채우고, payload에 {@code res_cd=0000} 결과를 넣음.
     */
    public TcpFrame success(String txKey) {
        String fixedCode = " ".repeat(TcpFrame.FIXED_CODE_LENGTH);
        String reserved = " ".repeat(TcpFrame.RESERVED_LENGTH);
        byte[] payload = RESPONSE_PAYLOAD_TEXT.getBytes(ProtocolCharset.charset());
        int bodyLength = TcpFrame.TX_KEY_LENGTH + TcpFrame.FIXED_CODE_LENGTH
                + TcpFrame.RESERVED_LENGTH + payload.length;
        String header = String.format("%08d", bodyLength);
        int totalBytes = TcpFrame.HEADER_LENGTH + bodyLength;
        return new TcpFrame(
                bodyLength,
                header,
                txKey,
                fixedCode,
                reserved,
                payload,
                totalBytes
        );
    }

    /**
     * 요청 전문 기준 정상 처리 응답 byte 배열을 생성함.
     * {@link TcpFrame#toBytes()} 직렬화 결과를 바로 반환함.
     */
    public byte[] successBytes(TcpFrame requestFrame) {
        return success(requestFrame).toBytes();
    }
}
