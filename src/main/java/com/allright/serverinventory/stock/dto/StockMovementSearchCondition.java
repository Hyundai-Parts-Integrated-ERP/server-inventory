package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.MovementType;

import java.time.LocalDate;
import java.util.List;

public record StockMovementSearchCondition(
        String keyword,
        String sku,
        List<String> warehouseCodes,
        List<MovementType> types,
        String sourceNo,
        LocalDate from,
        LocalDate to,
        String performedBy
) {

    // 목록 조회는 처리자 조건이 없음
    public StockMovementSearchCondition(String keyword, String sku, List<String> warehouseCodes,
                                        List<MovementType> types, String sourceNo,
                                        LocalDate from, LocalDate to) {
        this(keyword, sku, warehouseCodes, types, sourceNo, from, to, null);
    }

    // 내 작업 이력: 로그인 사번의 이력만
    public StockMovementSearchCondition forPerformer(String employeeNumber) {
        return new StockMovementSearchCondition(
                keyword, sku, warehouseCodes, types, sourceNo, from, to, employeeNumber);
    }
}
