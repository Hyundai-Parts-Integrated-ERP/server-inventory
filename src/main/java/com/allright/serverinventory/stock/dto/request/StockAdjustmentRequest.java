package com.allright.serverinventory.stock.dto.request;

import com.allright.serverinventory.stock.domain.AdjustmentReason;
import com.allright.serverinventory.stock.domain.AdjustmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Schema(description = "재고 조정 요청. 한 부품의 한 창고 재고를 조정함")
public record StockAdjustmentRequest(
        @Schema(description = "부품 SKU. 영문 대문자, 숫자, 하이픈만 가능", example = "ENG-OIL-5W30-1L",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Pattern(regexp = "^[A-Z0-9-]+$", message = "SKU는 영문 대문자, 숫자, 하이픈만 사용할 수 있습니다.")
        String sku,

        @Schema(description = "창고 코드. 존재하는 활성 창고여야 함", example = "WH-HQ-001",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String warehouseCode,

        @Schema(description = "조정 유형. INCREASE(증가), DECREASE(감소)는 `quantity`가 변동량이고, "
                + "PHYSICAL_COUNT(실사)는 `quantity`가 실측 최종 수량임",
                example = "PHYSICAL_COUNT", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull AdjustmentType adjustmentType,

        @Schema(description = "수량. INCREASE, DECREASE는 1 이상, PHYSICAL_COUNT는 0 이상이며 최대 1,000,000",
                example = "240", minimum = "0", maximum = "1000000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0) @Max(1_000_000) Integer quantity,

        @Schema(description = "사유 코드. PHYSICAL_COUNT(실사 차이), DAMAGED(파손), LOST(분실), OTHER(기타)",
                example = "PHYSICAL_COUNT", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull AdjustmentReason reasonCode,

        @Schema(description = "메모. 이력에 기록됨", example = "11월 정기 실사", maxLength = 500, nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 500) String memo,

        @Schema(description = "조회 시점의 재고 `version`. 보내면 현재 값과 같을 때만 처리하고 다르면 409임. "
                + "재고 행이 없으면 0임", example = "12", nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long expectedVersion
) {
}
