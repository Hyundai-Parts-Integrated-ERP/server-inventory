package com.allright.serverinventory.sales.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpSalesClientTest {

    static final String SUMMARY_URL = "http://sales/internal/sales-orders/summary?branchCode=WH-BR-001";

    MockRestServiceServer server;
    HttpSalesClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpSalesClient(builder, "http://sales", "test-token");
    }

    @Test
    @DisplayName("지점 발주 요약의 approvedCount를 도착 대기 건수로 쓴다")
    void countAwaitingReceipt_usesApprovedCount() {
        server.expect(requestTo(SUMMARY_URL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"activeCount": 5, "requestedCount": 2, "approvedCount": 3, "delayedCount": 1}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.countAwaitingReceipt("WH-BR-001")).isEqualTo(3);
        server.verify();
    }

    @Test
    @DisplayName("Sales 호출이 실패하면 예외를 그대로 던진다")
    void countAwaitingReceipt_upstreamError() {
        server.expect(requestTo(SUMMARY_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.countAwaitingReceipt("WH-BR-001"))
                .isInstanceOf(RestClientException.class);
    }
}
