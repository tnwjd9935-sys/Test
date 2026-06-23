package com.example.tcpengine.security;

import com.example.tcpengine.config.NettyProperties;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.List;

/**
 * TCP 접속 IP 허용 여부를 검사함.
 * <p>
 * 기존 Java Socket 연동에서 접속 IP를 검증하던 로직의 Netty 대응 구현임.
 * Netty에서는 {@code channel.remoteAddress()}로 클라이언트 IP를 확인함.
 * <p>
 * 허용 목록은 {@code application.yml}의 {@code netty.server.allow-ip-list}에서 설정함.
 * {@link com.example.tcpengine.server.TcpRequestHandler#channelActive}에서 연결 수립 직후 검사함.
 */
@Component
public class AllowedIpChecker {

    private final List<String> allowIpList;

    public AllowedIpChecker(NettyProperties properties) {
        this.allowIpList = properties.server().allowIpList();
    }

    /**
     * 접속 IP 허용 여부를 반환함.
     *
     * @return 허용 목록이 비어 있으면 모두 허용, 아니면 목록에 있는 IP만 허용
     */
    public boolean isAllowed(InetSocketAddress remoteAddress) {
        if (allowIpList == null || allowIpList.isEmpty()) {
            return true;
        }
        if (remoteAddress == null || remoteAddress.getAddress() == null) {
            return false;
        }
        return allowIpList.contains(remoteAddress.getAddress().getHostAddress());
    }
}
