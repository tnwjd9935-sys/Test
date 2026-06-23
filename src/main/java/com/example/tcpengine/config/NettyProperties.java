package com.example.tcpengine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * {@code application.yml}의 {@code netty.*} 설정을 Spring Bean으로 바인딩함.
 * <p>
 * 포트, 스레드 수, 타임아웃, 허용 IP, 전문 길이 제한 등 환경별로 달라지는 값은
 * 코드 하드코딩 대신 yml에서 관리함.
 * {@link ConfigurationProperties}가 yml 값을 이 record에 자동 주입함.
 */
@ConfigurationProperties(prefix = "netty")
public record NettyProperties(
        Server server
) {

    /**
     * Netty TCP 서버 운영 설정 묶음.
     *
     * @param port              TCP listen 포트
     * @param bossThreads       accept 전용 EventLoop 스레드 수
     * @param workerThreads     read/write 처리 EventLoop 스레드 수
     * @param backlog           SO_BACKLOG — accept 대기 큐 크기
     * @param maxBodyLength     body( txKey+fixedCode+reserved+payload ) 최대 byte 길이
     * @param minFrameLength    전체 프레임(8자리 헤더+body) 최소 byte 길이
     * @param idleTimeoutSeconds 수신 데이터 없을 때 연결 종료까지 대기 시간(초)
     * @param tcpNoDelay        TCP_NODELAY 적용 여부
     * @param soLinger          SO_LINGER 값 (현재 NettyConfiguration에서 미적용)
     * @param soReuseaddr       SO_REUSEADDR 적용 여부
     * @param allowIpList       접속 허용 IP 목록 (비어 있으면 전체 허용)
     */
    public record Server(
            int port,
            int bossThreads,
            int workerThreads,
            int backlog,
            int maxBodyLength,
            int minFrameLength,
            int idleTimeoutSeconds,
            boolean tcpNoDelay,
            int soLinger,
            boolean soReuseaddr,
            List<String> allowIpList
    ) {
    }
}
