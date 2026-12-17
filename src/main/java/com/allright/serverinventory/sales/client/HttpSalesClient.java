package com.allright.serverinventory.sales.client;

import com.allright.serverinventory.global.auth.AuthHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class HttpSalesClient implements SalesClient {

    private final RestClient restClient;

    // Sales 내부 API는 지금 토큰을 검사하지 않지만, 내부 호출 규칙에 맞춰 함께 보냄
    public HttpSalesClient(
            RestClient.Builder builder,
            @Value("${services.sales.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    // 실패를 감싸지 않고 그대로 던짐. 모바일 요약이 이 값만 비우고 나머지는 응답하기 때문
    @Override
    public int countAwaitingReceipt(String branchCode) {
        SummaryResponse summary = restClient.get()
                .uri(uri -> uri.path("/internal/sales-orders/summary")
                        .queryParam("branchCode", branchCode)
                        .build())
                .retrieve()
                .body(SummaryResponse.class);
        if (summary == null) {
            throw new IllegalStateException("Sales 발주 요약 응답이 비어 있습니다.");
        }
        // 지점에서는 승인된 발주 요청이 곧 도착 대기 건수임
        return Math.toIntExact(summary.approvedCount());
    }

    private record SummaryResponse(long approvedCount) {
    }
}
