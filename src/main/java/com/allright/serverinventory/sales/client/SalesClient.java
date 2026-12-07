package com.allright.serverinventory.sales.client;

public interface SalesClient {

    // 지점으로 오는 입고 대기 건수. 호출에 실패하면 예외를 던짐
    int countAwaitingReceipt(String branchCode);
}
