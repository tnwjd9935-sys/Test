package com.example.tcpengine.config;

import com.example.tcpengine.server.NettyServerInitializer;
import com.example.tcpengine.server.NettyTcpServer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Netty TCP 서버 구동에 필요한 {@link EventLoopGroup}, {@link ServerBootstrap}을 Spring Bean으로 등록함.
 * <p>
 * 이 클래스는 서버를 "실행"하지 않음. 포트 바인딩(bind)은 {@link NettyTcpServer}에서 수행함.
 * <p>
 * 소켓 옵션 요약:
 * <ul>
 *   <li>{@code SO_REUSEADDR} — 서버 재기동 시 TIME_WAIT 상태 포트를 즉시 재사용할 수 있게 함</li>
 *   <li>{@code SO_BACKLOG} — accept 대기 큐 크기. 동시 접속 시도가 많을 때 거절 전 대기 가능한 연결 수</li>
 *   <li>{@code TCP_NODELAY} — Nagle 알고리즘 비활성화. 작은 패킷도 버퍼링 없이 즉시 전송함</li>
 *   <li>{@code SO_LINGER} — 기존 {@code Socket.setSoLinger()} 대응. close 시 송신 버퍼 잔여 데이터 처리 방식 제어</li>
 * </ul>
 * <p>
 * {@code SO_LINGER=0} 적용 시 close 과정에서 RST(Connection Reset)가 발생할 수 있음.
 * JMeter TCP Sampler 검증 시 정상 응답 수신 후 Connection Reset으로 실패 처리되는 현상이 확인되어 기본 비활성화함.
 * 향후 강제 연결 종료나 특정 기관 요구사항이 있을 경우 재검토 가능함.
 * <p>
 * EventLoopGroup은 {@code destroyMethod = "shutdownGracefully"}로 등록하여
 * Spring Boot 종료 시 Netty I/O 스레드가 정상 해제되도록 함.
 */
@Configuration
public class NettyConfiguration {

    /**
     * bossGroup — 클라이언트 TCP 접속 accept 전용 스레드 풀.
     * <p>
     * 새 연결이 들어오면 accept만 수행하고, 이후 I/O 처리는 workerGroup으로 넘김.
     * 스레드 수는 {@code netty.server.boss-threads}로 설정함.
     */
    @Bean(destroyMethod = "shutdownGracefully")
    @Qualifier("serverBossGroup")
    EventLoopGroup serverBossEventLoopGroup(NettyProperties properties) {
        return new NioEventLoopGroup(properties.server().bossThreads());
    }

    /**
     * workerGroup — accept 이후 실제 TCP 전문 read/write 처리 담당 스레드 풀.
     * <p>
     * 디코딩, Handler 비즈니스 처리, 응답 전송 등 채널 단위 I/O가 이 그룹에서 실행됨.
     * 스레드 수는 {@code netty.server.worker-threads}로 설정함.
     */
    @Bean(destroyMethod = "shutdownGracefully")
    @Qualifier("serverWorkerGroup")
    EventLoopGroup serverWorkerEventLoopGroup(NettyProperties properties) {
        return new NioEventLoopGroup(properties.server().workerThreads());
    }

    /**
     * ServerBootstrap — Netty 서버 옵션과 {@link NettyServerInitializer}를 묶어 서버 실행 준비를 함.
     * <p>
     * bossGroup/workerGroup 배치, 서버 소켓 옵션({@code SO_REUSEADDR}, {@code SO_BACKLOG}),
     * 클라이언트 소켓 옵션({@code TCP_NODELAY}), Handler 파이프라인 초기화를 한곳에서 구성함.
     * 실제 {@code bind(port)} 호출은 {@link NettyTcpServer#start()}에서 수행함.
     */
    @Bean
    ServerBootstrap serverBootstrap(
            @Qualifier("serverBossGroup") EventLoopGroup bossGroup,
            @Qualifier("serverWorkerGroup") EventLoopGroup workerGroup,
            NettyProperties properties,
            NettyServerInitializer nettyServerInitializer) {
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                // SO_REUSEADDR: 서버 재기동 시 TIME_WAIT 포트 즉시 재사용
                .option(ChannelOption.SO_REUSEADDR, properties.server().soReuseaddr())
                // SO_BACKLOG: accept 대기 큐 크기 (동시 접속 시도 버퍼)
                .option(ChannelOption.SO_BACKLOG, properties.server().backlog())
                // TCP_NODELAY: Nagle 비활성화, 작은 패킷 즉시 전송
                .childOption(ChannelOption.TCP_NODELAY, properties.server().tcpNoDelay())
                // SO_LINGER: setSoLinger 대응. SO_LINGER=0 시 RST 발생 가능 → JMeter TCP Sampler Connection Reset 실패 확인
                // 강제 연결 종료·기관 요구사항 발생 시 재검토
                //.childOption(ChannelOption.SO_LINGER, properties.server().soLinger())
                .childHandler(nettyServerInitializer);
        return bootstrap;
    }
}
