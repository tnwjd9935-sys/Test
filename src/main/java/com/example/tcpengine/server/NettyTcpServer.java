package com.example.tcpengine.server;

import com.example.tcpengine.config.NettyProperties;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Netty TCP 서버를 Spring Boot 생명주기와 연동함.
 * <p>
 * {@link com.example.tcpengine.config.NettyConfiguration}이 {@link ServerBootstrap} Bean을
 * 준비해 두면, 이 클래스가 실제 {@code bind(port)}를 수행하여 서버를 기동함.
 * <p>
 * {@link SmartLifecycle}을 구현하여 Spring Boot가 모든 Bean 초기화를 마친 뒤
 * {@link #start()}를 호출하고, 종료 시 {@link #stop()}으로 서버 Channel을 닫음.
 * EventLoopGroup 종료는 {@link com.example.tcpengine.config.NettyConfiguration} Bean의
 * {@code destroyMethod = shutdownGracefully}가 담당함.
 */
@Component
public class NettyTcpServer implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(NettyTcpServer.class);

    private final ServerBootstrap serverBootstrap;
    private final NettyProperties properties;

    private volatile boolean running;
    private Channel serverChannel;

    public NettyTcpServer(
            @Qualifier("serverBootstrap") ServerBootstrap serverBootstrap,
            NettyProperties properties) {
        this.serverBootstrap = serverBootstrap;
        this.properties = properties;
    }

    /**
     * {@code netty.server.port}로 TCP 포트 bind를 수행함.
     * bind 성공 시 클라이언트 접속을 accept하기 시작함.
     */
    @Override
    public void start() {
        try {
            ChannelFuture bindFuture = serverBootstrap.bind(properties.server().port()).sync();
            serverChannel = bindFuture.channel();
            running = true;
            log.info("NettyTcpServer started on port {}", properties.server().port());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Failed to start NettyTcpServer", e);
        }
    }

    /**
     * 서버 listen Channel을 닫고 accept를 중단함.
     * 이미 연결된 클라이언트 채널은 각 Handler에서 별도로 종료됨.
     */
    @Override
    public void stop() {
        running = false;
        if (serverChannel != null) {
            serverChannel.close().syncUninterruptibly();
            log.info("NettyTcpServer stopped");
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
