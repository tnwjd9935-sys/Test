package com.example.tcpengine.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.charset.Charset;

/**
 * 애플리케이션 기동 직후 런타임 charset 정보를 로그로 출력함.
 * <p>
 * TCP 전문 인코딩은 {@link com.example.tcpengine.charset.ProtocolCharset}이
 * {@link Charset#defaultCharset()}을 따르므로, 운영·개발 환경 간 인코딩 차이를
 * 기동 시점에 바로 확인할 수 있게 함.
 * <p>
 * 운영 서버는 {@code -Dfile.encoding=COMPAT} 등 JVM 옵션으로 인코딩을 맞추며,
 * 소스에 EUC-KR/UTF-8을 직접 고정하지 않음.
 */
@Component
public class RuntimeCharsetLogger implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RuntimeCharsetLogger.class);

    /**
     * Spring Boot 기동 완료 후 1회 실행되어 charset 관련 시스템 프로퍼티를 출력함.
     */
    @Override
    public void run(ApplicationArguments args) {
        log.info("file.encoding={}", System.getProperty("file.encoding"));
        log.info("native.encoding={}", System.getProperty("native.encoding"));
        log.info("defaultCharset={}", Charset.defaultCharset());
        log.info("sun.stdout.encoding={}", System.getProperty("sun.stdout.encoding"));
        log.info("sun.stderr.encoding={}", System.getProperty("sun.stderr.encoding"));
    }
}
