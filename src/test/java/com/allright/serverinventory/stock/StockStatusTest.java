package com.allright.serverinventory.stock;

import com.allright.serverinventory.stock.domain.StockStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class StockStatusTest {

    @ParameterizedTest(name = "현재고 {0}, 안전재고 {1}, 과잉 기준 {2} -> {3}")
    @CsvSource(nullValues = "null", value = {
            "0,   50,   300,  OUT",
            "0,   null, null, OUT",
            "49,  50,   null, LOW",
            "50,  50,   null, NORMAL",
            "300, 50,   300,  NORMAL",
            "301, 50,   300,  EXCESS",
            "1,   null, null, NORMAL",
            "1,   0,    null, NORMAL",
            "999, 50,   null, NORMAL"
    })
    @DisplayName("현재고 기준 재고 상태 판정과 경계값")
    void status(int current, Integer safety, Integer excess, StockStatus expected) {
        assertThat(StockStatus.of(current, safety, excess)).isEqualTo(expected);
    }
}
