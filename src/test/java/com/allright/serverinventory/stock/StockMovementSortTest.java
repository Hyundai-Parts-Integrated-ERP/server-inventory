package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.stock.dto.StockMovementSort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockMovementSortTest {

    @Test
    @DisplayName("정렬: 값이 없으면 최신순이다")
    void defaultDescending() {
        Sort expected = Sort.by(Sort.Direction.DESC, "occurredAt", "id");

        assertThat(StockMovementSort.parse(null)).isEqualTo(expected);
        assertThat(StockMovementSort.parse("  ")).isEqualTo(expected);
    }

    @Test
    @DisplayName("정렬: 방향을 생략하면 오름차순이다")
    void withoutDirection_ascending() {
        assertThat(StockMovementSort.parse("occurredAt"))
                .isEqualTo(Sort.by(Sort.Direction.ASC, "occurredAt", "id"));
    }

    @Test
    @DisplayName("정렬: 발생 시각이 같으면 id를 같은 방향으로 정렬한다")
    void tieBreakById() {
        assertThat(StockMovementSort.parse("occurredAt,desc"))
                .extracting(Sort.Order::getProperty, Sort.Order::getDirection)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("occurredAt", Sort.Direction.DESC),
                        org.assertj.core.groups.Tuple.tuple("id", Sort.Direction.DESC));
    }

    @Test
    @DisplayName("정렬: 허용하지 않은 필드나 방향이면 VALIDATION_ERROR이다")
    void invalidValue() {
        for (String value : List.of("sku,asc", "occurredAt,up", "occurredAt,desc,id")) {
            assertThatThrownBy(() -> StockMovementSort.parse(value))
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));
        }
    }
}
