package com.allright.serverinventory.notification.client;

import com.allright.serverinventory.global.auth.AuthHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class HttpNotificationClient implements NotificationClient {

    static final String USER_ID = "X-User-Id";
    static final String TRACE_ID = "X-Trace-Id";

    private final RestClient restClient;

    public HttpNotificationClient(
            RestClient.Builder builder,
            @Value("${services.notification.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    // 응답 본문(저장된 알림 ID)은 쓰지 않음. 2xx가 아니면 RestClientException을 던짐
    @Override
    public void publish(NotificationRequest request, String userId, String traceId) {
        restClient.post()
                .uri("/internal/notifications")
                .header(USER_ID, userId)
                .header(TRACE_ID, traceId)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }
}
