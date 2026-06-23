package com.example.tcpengine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Spring Boot 애플리케이션 진입점.
 * <p>
 * {@code @SpringBootApplication} — 컴포넌트 스캔, 자동 설정, 설정 클래스 등록을 한 번에 수행함.<br>
 * {@code @ConfigurationPropertiesScan} — {@code application.yml}의 {@code netty.*} 설정을
 * {@link com.example.tcpengine.config.NettyProperties}에 자동 바인딩함.
 * <p>
 * main 실행 시 Spring 컨텍스트가 올라가고, {@link com.example.tcpengine.server.NettyTcpServer}가
 * TCP 포트를 bind하여 서버가 기동됨.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class TcpEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(TcpEngineApplication.class, args);
    }
}
