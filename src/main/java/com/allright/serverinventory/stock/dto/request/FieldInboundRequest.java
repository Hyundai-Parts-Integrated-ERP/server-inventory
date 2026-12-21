package com.allright.serverinventory.stock.dto.request;

import com.allright.serverinventory.stock.domain.InboundReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Schema(description = "현장 입고 요청. 발주와 연결되지 않은 부품 한 건을 지점 창고에 입고함")
public record FieldInboundRequest(
        @Schema(description = "부품 SKU. 영문 대문자, 숫자, 하이픈만 가능", example = "ENG-OIL-5W30-1L",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Pattern(regexp = "^[A-Z0-9-]+$", message = "SKU는 영문 대문자, 숫자, 하이픈만 사용할 수 있습니다.")
        String sku,

        @Schema(description = "입고할 창고 코드. 본인 지점의 활성 창고여야 하며, 소속 밖 창고는 없는 창고로 취급됨",
                example = "WH-BR-001", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String warehouseCode,

        @Schema(description = "입고 수량. 1 이상 1,000,000 이하", example = "5", minimum = "1", maximum = "1000000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1) @Max(1_000_000) Integer quantity,

        @Schema(description = "입고 사유. FOUND(발견), RETURN_FROM_CUSTOMER(고객 반품), OTHER(기타)이며 "
                + "이력의 사유 코드로 기록됨",
                example = "RETURN_FROM_CUSTOMER", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull InboundReason reasonCode,

        @Schema(description = "메모. 이력에 기록됨", example = "고객 반품 입고", maxLength = 500, nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 500) String memo
) {
}
