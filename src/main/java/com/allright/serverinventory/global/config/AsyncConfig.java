package com.allright.serverinventory.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// 재고 부족 알림을 요청 스레드와 분리해서 보냄
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfig {
}
