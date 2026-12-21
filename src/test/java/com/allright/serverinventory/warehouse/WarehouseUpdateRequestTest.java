package com.allright.serverinventory.warehouse;

import com.allright.serverinventory.global.config.JacksonConfig;
import com.allright.serverinventory.warehouse.dto.request.WarehouseUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

// PATCH 본문에서 address의 "생략"과 "명시적 null"이 구분되는지 확인한다
class WarehouseUpdateRequestTest {

    JsonMapper mapper;

    @BeforeEach
    void setUp() {
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfig().strictStringCoercionCustomizer().customize(builder);
        mapper = builder.build();
    }

    @Test
    @DisplayName("address를 생략하면 제공되지 않은 것으로 읽는다")
    void omitted() {
        WarehouseUpdateRequest request = mapper.readValue("{\"name\":\"n\",\"version\":1}", WarehouseUpdateRequest.class);

        assertThat(request.isAddressProvided()).isFalse();
        assertThat(request.getAddress()).isNull();
    }

    @Test
    @DisplayName("address를 null로 보내면 제공된 것으로 읽는다")
    void explicitNull() {
        WarehouseUpdateRequest request = mapper.readValue(
                "{\"name\":\"n\",\"address\":null,\"version\":1}", WarehouseUpdateRequest.class);

        assertThat(request.isAddressProvided()).isTrue();
        assertThat(request.getAddress()).isNull();
    }

    @Test
    @DisplayName("address에 값을 보내면 제공된 것으로 읽는다")
    void withValue() {
        WarehouseUpdateRequest request = mapper.readValue(
                "{\"name\":\"n\",\"address\":\"서울\",\"version\":1}", WarehouseUpdateRequest.class);

        assertThat(request.isAddressProvided()).isTrue();
        assertThat(request.getAddress()).isEqualTo("서울");
    }
}
