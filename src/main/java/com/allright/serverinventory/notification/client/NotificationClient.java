package com.allright.serverinventory.notification.client;

public interface NotificationClient {

    // userId는 원 요청 사용자 사번, traceId는 원 요청 추적 ID. 호출에 실패하면 예외를 던짐
    void publish(NotificationRequest request, String userId, String traceId);
}
