package com.allright.serverinventory.stock.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "재고 조정 결과")
public record StockAdjustmentResponse(
        @Schema(description = "조정 후 재고. 같은 키로 재시도한 경우에는 현재 재고임")
        StockResponse stock,

        @Schema(description = "생성된 재고 이동 이력. 같은 키로 재시도한 경우에는 처음 생성된 이력임")
        StockMovementResponse movement
) {
}
