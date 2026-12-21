package com.allright.serverinventory.stock.dto.request;

import com.allright.serverinventory.stock.domain.UsageReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Schema(description = "현장 출고 요청. 정비에 사용한 부품 한 건을 지점 창고에서 출고함")
public record FieldOutboundRequest(
        @Schema(description = "부품 SKU. 영문 대문자, 숫자, 하이픈만 가능", example = "ENG-OIL-5W30-1L",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Pattern(regexp = "^[A-Z0-9-]+$", message = "SKU는 영문 대문자, 숫자, 하이픈만 사용할 수 있습니다.")
        String sku,

        @Schema(description = "출고할 창고 코드. 본인 지점의 활성 창고여야 하며, 소속 밖 창고는 없는 창고로 취급됨",
                example = "WH-BR-001", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String warehouseCode,

        @Schema(description = "출고 수량. 1 이상 1,000,000 이하이며 가용 재고(현재고 - 예약 재고)를 넘을 수 없음",
                example = "2", minimum = "1", maximum = "1000000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1) @Max(1_000_000) Integer quantity,

        @Schema(description = "사용 사유. REPAIR(수리), REPLACEMENT(교체), INSPECTION(점검), OTHER(기타)이며 "
                + "OTHER이면 `memo`가 필수임. 이력의 사유 코드로 기록됨",
                example = "REPAIR", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull UsageReason usageReason,

        @Schema(description = "작업지시서 번호. 요청 동일성 확인에만 쓰이며 이력에는 저장되지 않음",
                example = "WO-2026-0123", maxLength = 50, nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 50) String workOrderNo,

        @Schema(description = "메모. 이력에 기록됨. `usageReason`이 OTHER이면 필수",
                example = "엔진오일 교환 작업", maxLength = 500, nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 500) String memo
) {
}
