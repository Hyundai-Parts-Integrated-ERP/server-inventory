package com.allright.serverinventory.stock;

import com.allright.serverinventory.stock.domain.StockStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class StockStatusTest {

    @ParameterizedTest(name = "현재고 {0}, 안전재고 {1} -> {2}")
    @CsvSource(nullValues = "null", value = {
            "0,   50,   OUT",
            "0,   null, OUT",
            "49,  50,   LOW",
            "50,  50,   NORMAL",
            "1,   null, NORMAL",
            "1,   0,    NORMAL",
            "999, 50,   NORMAL"
    })
    @DisplayName("현재고 기준 재고 상태 판정과 경계값")
    void status(int current, Integer safety, StockStatus expected) {
        assertThat(StockStatus.of(current, safety)).isEqualTo(expected);
    }
}
