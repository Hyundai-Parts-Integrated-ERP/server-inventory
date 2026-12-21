package com.allright.serverinventory.stock.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@Schema(description = "재고 기준 설정 요청")
public class StockThresholdRequest {

    @Schema(description = "창고별 안전재고. 0 이상 정수. 생략하면 기존 값을 유지하고, null을 명시하면 설정을 해제해 부품 기본값을 씀",
            example = "80", minimum = "0", nullable = true,
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    @PositiveOrZero
    private Integer safetyStockOverride;

    @JsonIgnore
    private boolean safetyStockOverrideProvided;

    // JSON에 필드가 있으면 null이어도 호출되고, 생략되면 호출되지 않음
    @JsonSetter("safetyStockOverride")
    public void setSafetyStockOverride(Integer safetyStockOverride) {
        this.safetyStockOverride = safetyStockOverride;
        this.safetyStockOverrideProvided = true;
    }
}
