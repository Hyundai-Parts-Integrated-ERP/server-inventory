package com.allright.serverinventory.global.config;

import com.allright.serverinventory.stock.dto.request.StockAvailabilityRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JacksonConfigTest {

    JsonMapper mapper;

    @BeforeEach
    void setUp() {
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfig().strictStringCoercionCustomizer().customize(builder);
        mapper = builder.build();
    }

    @Test
    @DisplayName("skus에 문자열만 있으면 정상 변환된다")
    void strings_ok() {
        StockAvailabilityRequest request = mapper.readValue(
                "{\"warehouseCode\":\"WH-HQ-001\",\"skus\":[\"A\",\"B\"]}", StockAvailabilityRequest.class);

        assertThat(request.skus()).containsExactly("A", "B");
    }

    @Test
    @DisplayName("skus에 숫자나 불리언이 있으면 문자열로 바꾸지 않고 거부한다")
    void numberAndBoolean_rejected() {
        assertThatThrownBy(() -> mapper.readValue(
                "{\"warehouseCode\":\"WH-HQ-001\",\"skus\":[123,true]}", StockAvailabilityRequest.class))
                .isInstanceOf(JacksonException.class);
    }

    @Test
    @DisplayName("warehouseCode에 숫자가 오면 거부한다")
    void numericWarehouseCode_rejected() {
        assertThatThrownBy(() -> mapper.readValue(
                "{\"warehouseCode\":123,\"skus\":[\"A\"]}", StockAvailabilityRequest.class))
                .isInstanceOf(JacksonException.class);
    }
}
