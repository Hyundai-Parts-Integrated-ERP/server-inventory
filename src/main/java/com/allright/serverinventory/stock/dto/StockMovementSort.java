package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Sort;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class StockMovementSort {

    private static final String FIELD = "occurredAt";

    // "occurredAt,desc" 형식. 값이 없으면 최신순, 방향을 생략하면 오름차순
    public static Sort parse(String value) {
        if (value == null || value.isBlank()) {
            return by(Sort.Direction.DESC);
        }
        return switch (value) {
            case FIELD, FIELD + ",asc" -> by(Sort.Direction.ASC);
            case FIELD + ",desc" -> by(Sort.Direction.DESC);
            default -> throw new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                    List.of(new ErrorResponse.FieldViolation(
                            "sort", "occurredAt과 asc 또는 desc를 사용해야 합니다.")));
        };
    }

    // 발생 시각이 같으면 id로 순서를 고정함 (페이지 사이 중복, 누락 방지)
    private static Sort by(Sort.Direction direction) {
        return Sort.by(direction, FIELD, "id");
    }
}
