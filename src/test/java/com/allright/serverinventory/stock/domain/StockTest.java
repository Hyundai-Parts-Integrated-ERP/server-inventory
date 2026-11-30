package com.allright.serverinventory.stock.domain;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-30T09:00:00+09:00");

    private Stock stock(int current, int reserved) {
        return Stock.of("SKU-1", "WH-HQ-001", current, reserved, null);
    }

    @Test
    @DisplayName("가용 재고는 현재고에서 예약 수량을 뺀 값이다")
    void availableQuantity_isCurrentMinusReserved() {
        assertThat(stock(18, 8).availableQuantity()).isEqualTo(10);
        assertThat(stock(5, 0).availableQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("증가: 현재고가 늘고 마지막 이동 시각이 갱신된다")
    void increase() {
        Stock stock = stock(100, 0);

        stock.increase(10, NOW);

        assertThat(stock.getCurrentQuantity()).isEqualTo(110);
        assertThat(stock.getLastMovedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("차감: 현재고가 줄고 마지막 이동 시각이 갱신된다")
    void decrease() {
        Stock stock = stock(100, 0);

        stock.decrease(30, NOW);

        assertThat(stock.getCurrentQuantity()).isEqualTo(70);
        assertThat(stock.getLastMovedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("차감: 가용 수량과 같은 양까지는 차감할 수 있고, 예약분은 남는다")
    void decrease_exactlyAvailable() {
        Stock stock = stock(18, 8);

        stock.decrease(10, NOW);

        assertThat(stock.getCurrentQuantity()).isEqualTo(8);
        assertThat(stock.availableQuantity()).isZero();
    }

    @Test
    @DisplayName("차감: 가용 수량을 넘으면 INSUFFICIENT_STOCK이고 재고는 변하지 않는다")
    void decrease_overAvailable_throwsAndKeepsState() {
        Stock stock = stock(18, 8);

        assertThatThrownBy(() -> stock.decrease(11, NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INSUFFICIENT_STOCK));

        assertThat(stock.getCurrentQuantity()).isEqualTo(18);
        assertThat(stock.getLastMovedAt()).isNull();
    }
}
