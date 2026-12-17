package com.allright.serverinventory.notification.client;

import com.allright.serverinventory.global.auth.AuthHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class HttpNotificationClientTest {

    static final String URL = "http://notification/internal/notifications";

    MockRestServiceServer server;
    HttpNotificationClient client;

    final NotificationRequest request = new NotificationRequest(
            "STOCK_LOW", "HIGH",
            new NotificationRequest.Recipients(List.of("BRANCH_MANAGER", "BRANCH_STAFF"), "WH-BR-001"),
            "재고 부족", "배터리 12V 60Ah\n현재 5 EA · 안전재고 8 EA",
            "STOCK", "BAT-12V-60", List.of("INAPP"),
            "inventory:stock-low:WH-BR-001:BAT-12V-60:10235");

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpNotificationClient(builder, "http://notification", "test-token");
    }

    @Test
    @DisplayName("내부 토큰, 사번, 추적 ID 헤더와 함께 알림 본문을 보낸다")
    void publish_sendsHeadersAndBody() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(AuthHeaders.INTERNAL_TOKEN, "test-token"))
                .andExpect(header(HttpNotificationClient.USER_ID, "BR001"))
                .andExpect(header(HttpNotificationClient.TRACE_ID, "trace-1"))
                .andExpect(jsonPath("$.type").value("STOCK_LOW"))
                .andExpect(jsonPath("$.recipients.tenancyCode").value("WH-BR-001"))
                .andExpect(jsonPath("$.sourceType").value("STOCK"))
                .andExpect(jsonPath("$.eventId").value("inventory:stock-low:WH-BR-001:BAT-12V-60:10235"))
                .andRespond(withStatus(HttpStatus.ACCEPTED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"notificationIds\": [1], \"recipientCount\": 1}"));

        client.publish(request, "BR001", "trace-1");

        server.verify();
    }

    @Test
    @DisplayName("Notification이 실패로 응답하면 예외를 던진다")
    void publish_upstreamError() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.publish(request, "BR001", "trace-1"))
                .isInstanceOf(RestClientException.class);
    }
}
