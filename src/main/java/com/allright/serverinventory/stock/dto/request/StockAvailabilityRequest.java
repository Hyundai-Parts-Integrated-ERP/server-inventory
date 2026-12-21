package com.allright.serverinventory.stock.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "가용 재고 조회 요청")
public record StockAvailabilityRequest(
        @Schema(description = "조회할 창고 코드. 존재하는 활성 창고여야 함", example = "WH-HQ-001",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String warehouseCode,

        @Schema(description = "조회할 SKU 목록. 1~50개. 중복은 제거되고 요청한 순서가 유지됨",
                example = "[\"ENG-OIL-5W30-1L\", \"BRK-PAD-FR-01\"]",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty @Size(max = 50) List<@NotBlank String> skus
) {
}
