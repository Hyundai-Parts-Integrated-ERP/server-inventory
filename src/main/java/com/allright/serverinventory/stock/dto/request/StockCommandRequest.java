package com.allright.serverinventory.stock.dto.request;

import com.allright.serverinventory.stock.domain.SourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

@Schema(description = "재고 증가, 차감, 예약, 해제, 예약분 출고 요청. 같은 `commandId`로 재시도해도 재고는 한 번만 반영됨")
public record StockCommandRequest(
        @Schema(description = """
                멱등성 키. 호출 측이 `{kind}:{문서번호}` 형식으로 만듦 (kind: PO_RECEIPT, SO_SHIPMENT, SO_RECEIPT, SO_RESERVE, SO_RELEASE)
                - 같은 문서에는 항상 같은 값이어야 함 (시간, UUID 사용 금지)
                - 같은 값과 같은 본문이면 이전 결과를 반환하고, 본문이 다르면 409를 반환함""",
                example = "SO_SHIPMENT:SO-2026-0001", maxLength = 100,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String commandId,

        @Schema(description = "재고 변동의 출처 유형. PURCHASE_ORDER(구매 주문), SALES_ORDER(발주 요청), "
                + "ADJUSTMENT(재고 조정), FIELD_OUTBOUND(현장 출고), FIELD_INBOUND(현장 입고)",
                example = "SALES_ORDER", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull SourceType sourceType,

        @Schema(description = "출처 문서 번호(PO, SO, 조정, 현장 작업 번호). 재고 이력에 기록됨",
                example = "SO-2026-0001", maxLength = 50, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 50) String sourceNo,

        @Schema(description = "처리자 사번임", example = "HQ002", maxLength = 30,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 30) String performedBy,

        @Schema(description = "반영할 라인 목록(1개 이상). 같은 SKU, 창고 라인은 합산하여 처리하고, "
                + "한 요청은 전부 반영되거나 전부 반영되지 않음",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty @Valid List<Line> lines
) {

    @Schema(name = "StockCommandLine", description = "재고 반영 라인")
    public record Line(
            @Schema(description = "부품 SKU. 영문 대문자, 숫자, 하이픈만 가능. 존재 여부는 호출 측이 보장해야 함",
                    example = "ENG-OIL-5W30-1L", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank
            @Pattern(regexp = "^[A-Z0-9-]+$", message = "SKU는 영문 대문자, 숫자, 하이픈만 사용할 수 있습니다.")
            String sku,

            @Schema(description = "창고 코드. 존재하는 활성 창고여야 함", example = "WH-HQ-001",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank String warehouseCode,

            @Schema(description = "수량. 1 이상 1,000,000 이하이며 증가, 차감 모두 양수로 보내야 함", example = "20",
                    minimum = "1", maximum = "1000000", requiredMode = Schema.RequiredMode.REQUIRED)
            @Positive @Max(1_000_000) int quantity
    ) {}
}
