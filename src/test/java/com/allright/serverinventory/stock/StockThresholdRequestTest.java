package com.allright.serverinventory.stock;

import com.allright.serverinventory.stock.dto.StockThresholdRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class StockThresholdRequestTest {

    JsonMapper mapper = JsonMapper.builder().build();

    @Test
    @DisplayName("생략한 필드는 provided가 false이고, null을 보낸 필드는 true임")
    void request_distinguishesOmittedAndNull() {
        StockThresholdRequest request = mapper.readValue(
                "{\"excessThreshold\":null}", StockThresholdRequest.class);

        assertThat(request.isSafetyStockOverrideProvided()).isFalse();
        assertThat(request.isExcessThresholdProvided()).isTrue();
        assertThat(request.getExcessThreshold()).isNull();
    }
}
