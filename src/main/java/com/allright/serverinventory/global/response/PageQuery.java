package com.allright.serverinventory.global.response;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;

import java.util.List;

// 페이지 요청 값. page는 0부터, size는 1~100
public record PageQuery(int page, int size) {

    private static final int MAX_SIZE = 100;

    public static PageQuery of(int page, int size) {
        if (page < 0) {
            throw invalid("page", "0 이상이어야 합니다.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw invalid("size", "1 이상 100 이하여야 합니다.");
        }
        return new PageQuery(page, size);
    }

    private static BusinessException invalid(String field, String reason) {
        return new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                List.of(new ErrorResponse.FieldViolation(field, reason)));
    }
}
