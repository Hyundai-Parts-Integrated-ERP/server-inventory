package com.allright.serverinventory.sales.client;

import org.springframework.stereotype.Component;

// TODO: Sales 서비스가 준비되면 내부 요약 API 호출 구현으로 교체
@Component
public class StubSalesClient implements SalesClient {

    @Override
    public int countAwaitingReceipt(String branchCode) {
        return 1;
    }
}
