package com.allright.serverinventory.warehouse.exception;

import com.allright.serverinventory.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum WarehouseErrorCode implements ErrorCode {

    DUPLICATE_WAREHOUSE_CODE(
            HttpStatus.CONFLICT, "DUPLICATE_WAREHOUSE_CODE", "이미 사용 중인 창고 코드입니다."),
    DUPLICATE_WAREHOUSE_NAME(
            HttpStatus.CONFLICT, "DUPLICATE_WAREHOUSE_NAME", "이미 사용 중인 창고 이름입니다."),
    LAST_HQ_WAREHOUSE(
            HttpStatus.CONFLICT, "LAST_HQ_WAREHOUSE", "마지막 활성 본사 창고는 비활성화할 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
