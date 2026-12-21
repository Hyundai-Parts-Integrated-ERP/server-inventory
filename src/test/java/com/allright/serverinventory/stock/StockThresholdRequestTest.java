package com.allright.serverinventory.stock;

import com.allright.serverinventory.stock.dto.request.StockThresholdRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class StockThresholdRequestTest {

    JsonMapper mapper = JsonMapper.builder().build();

    @Test
    @DisplayName("생략하면 provided가 false이고, null을 보내면 true임")
    void request_distinguishesOmittedAndNull() {
        StockThresholdRequest omitted = mapper.readValue("{}", StockThresholdRequest.class);
        StockThresholdRequest explicitNull = mapper.readValue(
                "{\"safetyStockOverride\":null}", StockThresholdRequest.class);

        assertThat(omitted.isSafetyStockOverrideProvided()).isFalse();
        assertThat(explicitNull.isSafetyStockOverrideProvided()).isTrue();
        assertThat(explicitNull.getSafetyStockOverride()).isNull();
    }
}
