package com.allright.serverinventory.stock.dto.response;

import com.allright.serverinventory.stock.domain.StockMovement;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "재고 반영 결과. 같은 `commandId`로 다시 요청해도 같은 내용이 반환됨")
public record StockCommandResponse(
        @Schema(description = "생성된 재고 이력 ID 목록. SKU, 창고 코드 오름차순이며 `stocks`와 같은 순서임",
                example = "[9901, 9902]")
        List<Long> movementIds,

        @Schema(description = "라인별 반영 후 현재고. SKU, 창고 코드 오름차순임")
        List<StockView> stocks
) {

    @Schema(description = "반영 후 재고")
    public record StockView(
            @Schema(description = "부품 SKU", example = "ENG-OIL-5W30-1L")
            String sku,

            @Schema(description = "창고 코드", example = "WH-HQ-001")
            String warehouseCode,

            @Schema(description = "반영 후 현재고", example = "225")
            int currentQuantity
    ) {
    }

    public static StockCommandResponse from(List<StockMovement> movements) {
        return new StockCommandResponse(
                movements.stream().map(StockMovement::getId).toList(),
                movements.stream()
                        .map(m -> new StockView(m.getSku(), m.getWarehouseCode(), m.getBalanceAfter()))
                        .toList());
    }
}
