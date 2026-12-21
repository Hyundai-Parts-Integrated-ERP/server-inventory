package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.response.StockResponse;
import com.allright.serverinventory.stock.dto.StockSort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockSortTest {

    private StockResponse response(String sku, Integer safetyStock, OffsetDateTime lastMovedAt) {
        return new StockResponse(sku, null, null, null, "WH-HQ-001", "서울 창고", 1, 0, 1,
                safetyStock, null, StockStatus.NORMAL, lastMovedAt, 0);
    }

    private List<String> sorted(String sort, StockResponse... responses) {
        return Stream.of(responses).sorted(StockSort.parse(sort).comparator()).map(StockResponse::sku).toList();
    }

    @Test
    @DisplayName("값이 없으면 sku 오름차순이다")
    void defaultSort() {
        assertThat(StockSort.parse(null)).isEqualTo(new StockSort(StockSort.Field.SKU, false));
        assertThat(StockSort.parse("  ")).isEqualTo(new StockSort(StockSort.Field.SKU, false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"itemName", "sku,up", "sku,", "sku,asc,x", ",asc"})
    @DisplayName("지원하지 않는 정렬 값은 VALIDATION_ERROR이다")
    void invalidSort(String value) {
        assertThatThrownBy(() -> StockSort.parse(value))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
                    assertThat(e.getErrors()).singleElement()
                            .satisfies(v -> assertThat(v.field()).isEqualTo("sort"));
                });
    }

    @Test
    @DisplayName("안전재고가 없는 항목은 방향과 관계없이 뒤에 온다")
    void nullSafetyStockLast() {
        StockResponse low = response("A", 10, null);
        StockResponse none = response("B", null, null);
        StockResponse high = response("C", 50, null);

        assertThat(sorted("safetyStock,asc", none, high, low)).containsExactly("A", "C", "B");
        assertThat(sorted("safetyStock,desc", none, high, low)).containsExactly("C", "A", "B");
    }

    @Test
    @DisplayName("마지막 이동 시각이 없는 항목은 방향과 관계없이 뒤에 온다")
    void nullLastMovedAtLast() {
        StockResponse old = response("A", 1, OffsetDateTime.parse("2026-12-01T00:00:00+09:00"));
        StockResponse never = response("B", 1, null);
        StockResponse recent = response("C", 1, OffsetDateTime.parse("2026-12-03T00:00:00+09:00"));

        assertThat(sorted("lastMovedAt", never, recent, old)).containsExactly("A", "C", "B");
        assertThat(sorted("lastMovedAt,desc", never, recent, old)).containsExactly("C", "A", "B");
    }
}
