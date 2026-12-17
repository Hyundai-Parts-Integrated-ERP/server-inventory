package com.allright.serverinventory.stock.domain;

// 재고 조정 사유. 프론트 사유 목록과 같게 유지
public enum AdjustmentReason {
    PHYSICAL_COUNT,
    DAMAGED,
    LOST,
    OTHER
}
