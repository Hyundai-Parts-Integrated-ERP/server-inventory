package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.dto.response.StockResponse;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public record StockSort(Field field, boolean descending) {

    public enum Field {
        SKU("sku"),
        CURRENT_QUANTITY("currentQuantity"),
        SAFETY_STOCK("safetyStock"),
        LAST_MOVED_AT("lastMovedAt");

        private final String param;

        Field(String param) {
            this.param = param;
        }
    }

    private static final StockSort DEFAULT = new StockSort(Field.SKU, false);

    // "currentQuantity,desc" 형식. 방향을 생략하면 오름차순, 값이 없으면 sku 오름차순
    public static StockSort parse(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        String[] parts = value.split(",", -1);
        Field field = Arrays.stream(Field.values())
                .filter(f -> f.param.equals(parts[0]))
                .findFirst()
                .orElseThrow(StockSort::invalid);
        if (parts.length == 1) {
            return new StockSort(field, false);
        }
        if (parts.length == 2 && (parts[1].equals("asc") || parts[1].equals("desc"))) {
            return new StockSort(field, parts[1].equals("desc"));
        }
        throw invalid();
    }

    // 값이 없는 항목(안전재고, 마지막 이동 시각)은 방향과 관계없이 뒤로 보냄
    public Comparator<StockResponse> comparator() {
        Comparator<StockResponse> primary = switch (field) {
            case SKU -> Comparator.comparing(StockResponse::sku, this.<String>direction());
            case CURRENT_QUANTITY -> Comparator.comparing(StockResponse::currentQuantity, this.<Integer>direction());
            case SAFETY_STOCK -> Comparator.comparing(StockResponse::safetyStock,
                    Comparator.nullsLast(this.<Integer>direction()));
            case LAST_MOVED_AT -> Comparator.comparing(StockResponse::lastMovedAt,
                    Comparator.nullsLast(this.<OffsetDateTime>direction()));
        };
        // 같은 값이면 항상 같은 순서가 되도록 sku, 창고 코드로 정렬
        return primary.thenComparing(StockResponse::sku).thenComparing(StockResponse::warehouseCode);
    }

    private <T extends Comparable<? super T>> Comparator<T> direction() {
        return descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
    }

    private static BusinessException invalid() {
        return new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(new ErrorResponse.FieldViolation(
                "sort", "sku, currentQuantity, safetyStock, lastMovedAt 중 하나와 asc 또는 desc를 사용해야 합니다.")));
    }
}
