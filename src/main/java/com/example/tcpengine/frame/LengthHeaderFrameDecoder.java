package com.example.tcpengine.frame;

import com.example.tcpengine.charset.ProtocolCharset;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.TooLongFrameException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.List;

/**
 * TCP 스트림에서 [8자리 길이헤더][body] 전문을 1건씩 조립하는 Netty Decoder.
 * <p>
 * body 구조: {@code [16 txKey][5 fixedCode][51 reserved][payload]}
 * <p>
 * <b>왜 Decoder가 필요한가?</b><br>
 * TCP는 스트림 프로토콜이라 write 1회가 read 1회와 1:1로 대응하지 않음.
 * OS가 패킷을 분할·병합할 수 있으므로, 8자리 헤더로 body 길이를 읽고
 * body가 모두 도착할 때까지 {@code readerIndex}를 되돌려 대기함.
 * <p>
 * <b>8자리 헤더 값의 의미</b><br>
 * body(txKey + fixedCode + reserved + payload)의 byte 길이. 문자 수가 아닌 byte 기준임.
 * <p>
 * 길이·최소 프레임 검증 값은 {@code application.yml}의 {@code max-body-length},
 * {@code min-frame-length}에서 주입받음.
 */
public class LengthHeaderFrameDecoder extends ByteToMessageDecoder {

    private static final Logger log = LoggerFactory.getLogger(LengthHeaderFrameDecoder.class);

    public static final int HEADER_LENGTH = 8;

    private final int maxBodyLength;
    private final int minFrameLength;

    /**
     * @param maxBodyLength  body 최대 byte 길이 (초과 시 {@link TooLongFrameException})
     * @param minFrameLength 전체 프레임(헤더 8 + body) 최소 byte 길이 (미만 시 연결 종료)
     */
    public LengthHeaderFrameDecoder(int maxBodyLength, int minFrameLength) {
        this.maxBodyLength = maxBodyLength;
        this.minFrameLength = minFrameLength;
    }

    /**
     * 수신 버퍼에서 완성된 전문을 꺼내 {@link TcpFrame}으로 변환함.
     * <p>
     * 처리 순서: 헤더 8byte 읽기 → body 길이 검증 → body 수신 대기 → 필드 파싱 → out에 추가
     */
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        while (true) {
            if (in.readableBytes() < HEADER_LENGTH) {
                return;
            }

            in.markReaderIndex();

            byte[] headerBytes = new byte[HEADER_LENGTH];
            in.readBytes(headerBytes);

            int bodyLength = parseBodyLength(headerBytes);
            int frameLength = HEADER_LENGTH + bodyLength;
            if (frameLength < minFrameLength) {
                InetSocketAddress remote = (InetSocketAddress) ctx.channel().remoteAddress();
                String remoteAddress = remote != null ? remote.getAddress().getHostAddress() : "unknown";
                log.warn("Receive Msg Minimum Size Fail - remote={} frameLength={} minFrameLength={} bodyLength={}",
                        remoteAddress, frameLength, minFrameLength, bodyLength);
                discardRemaining(in, bodyLength);
                ctx.close();
                return;
            }
            if (bodyLength > maxBodyLength) {
                throw new TooLongFrameException("body length " + bodyLength + " exceeds max " + maxBodyLength);
            }

            // body가 아직 다 안 왔으면 readerIndex 되돌리고 다음 수신 대기 (SPLIT_SEND 대응)
            if (in.readableBytes() < bodyLength) {
                in.resetReaderIndex();
                return;
            }

            byte[] body = new byte[bodyLength];
            in.readBytes(body);

            // body 필드 파싱: 0~15 txKey, 16~20 fixedCode, 21~71 reserved, 72~ payload
            int offset = 0;
            String txKey = new String(body, offset, TcpFrame.TX_KEY_LENGTH, ProtocolCharset.charset());
            offset += TcpFrame.TX_KEY_LENGTH;
            String fixedCode = new String(body, offset, TcpFrame.FIXED_CODE_LENGTH, ProtocolCharset.charset());
            offset += TcpFrame.FIXED_CODE_LENGTH;
            String reserved = new String(body, offset, TcpFrame.RESERVED_LENGTH, ProtocolCharset.charset());
            offset += TcpFrame.RESERVED_LENGTH;

            int payloadLength = bodyLength - offset;
            byte[] payload = new byte[payloadLength];
            System.arraycopy(body, offset, payload, 0, payloadLength);

            String header = new String(headerBytes, ProtocolCharset.charset());
            int totalBytes = HEADER_LENGTH + bodyLength;
            out.add(new TcpFrame(bodyLength, header, txKey, fixedCode, reserved, payload, totalBytes));
        }
    }

    /** 최소 길이 미달 등 비정상 프레임 수신 시 버퍼에 남은 데이터를 버림. */
    private static void discardRemaining(ByteBuf in, int bodyLength) {
        int bodyToSkip = Math.min(in.readableBytes(), bodyLength);
        in.skipBytes(bodyToSkip);
        if (in.isReadable()) {
            in.skipBytes(in.readableBytes());
        }
    }

    /** 8자리 ASCII 헤더를 정수 body 길이로 파싱함. 숫자가 아니면 {@link CorruptedFrameException}. */
    private static int parseBodyLength(byte[] headerBytes) {
        try {
            return Integer.parseInt(new String(headerBytes, ProtocolCharset.charset()).trim());
        } catch (NumberFormatException e) {
            throw new CorruptedFrameException(
                    "invalid length header: " + new String(headerBytes, ProtocolCharset.charset()));
        }
    }
}
