package com.allright.serverinventory.stock.exception;

import com.allright.serverinventory.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum StockErrorCode implements ErrorCode {
    INSUFFICIENT_STOCK(
            HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "가용 재고가 부족합니다."),
    INSUFFICIENT_RESERVED_STOCK(
            HttpStatus.CONFLICT, "INSUFFICIENT_RESERVED_STOCK", "예약 재고가 부족합니다."),
    IDEMPOTENCY_KEY_REUSED(
            HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED", "같은 명령 ID로 다른 요청이 들어왔습니다."),
    STOCK_COMMAND_NOT_COMMITTED(
            HttpStatus.NOT_FOUND, "STOCK_COMMAND_NOT_COMMITTED", "아직 반영되지 않은 재고 명령입니다."),
    WAREHOUSE_NOT_FOUND(
            HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND", "창고를 찾을 수 없습니다."),
    INACTIVE_WAREHOUSE(
            HttpStatus.BAD_REQUEST, "INACTIVE_WAREHOUSE", "비활성 창고입니다."),
    ITEM_NOT_FOUND(
            HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "부품을 찾을 수 없습니다."),
    MOVEMENT_NOT_FOUND(
            HttpStatus.NOT_FOUND, "MOVEMENT_NOT_FOUND", "재고 이동 이력을 찾을 수 없습니다."),
    NEGATIVE_STOCK(
            HttpStatus.CONFLICT, "NEGATIVE_STOCK", "조정 후 재고가 0보다 작을 수 없습니다."),
    NO_STOCK_CHANGE(
            HttpStatus.CONFLICT, "NO_STOCK_CHANGE", "조정 전후 재고가 같습니다."),
    INACTIVE_ITEM(
            HttpStatus.BAD_REQUEST, "INACTIVE_ITEM", "비활성 부품입니다."),
    EXPORT_TOO_LARGE(
            HttpStatus.BAD_REQUEST, "EXPORT_TOO_LARGE", "내보낼 이력이 10,000건을 초과합니다. 조회 조건을 좁혀 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
