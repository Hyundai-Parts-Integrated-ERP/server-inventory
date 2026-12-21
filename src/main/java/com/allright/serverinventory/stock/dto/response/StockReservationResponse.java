package com.allright.serverinventory.stock.dto.response;

import com.allright.serverinventory.stock.domain.Stock;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

// 예약 후 재고 상태를 담는 응답
@Schema(description = "재고 예약, 해제 결과")
public record StockReservationResponse(
        @Schema(description = "라인별 처리 후 재고. SKU, 창고 코드 오름차순임")
        List<StockView> stocks
) {

    @Schema(name = "StockReservationLine", description = "처리 후 재고")
    public record StockView(
            @Schema(description = "부품 SKU", example = "ENG-OIL-5W30-1L")
            String sku,

            @Schema(description = "창고 코드", example = "WH-HQ-001")
            String warehouseCode,

            @Schema(description = "현재고", example = "245")
            int currentQuantity,

            @Schema(description = "예약 재고", example = "20")
            int reservedQuantity,

            @Schema(description = "가용 재고(현재고 - 예약 재고)", example = "225")
            int availableQuantity
    ) {

        public static StockView from(Stock stock) {
            return new StockView(stock.getSku(), stock.getWarehouseCode(),
                    stock.getCurrentQuantity(), stock.getReservedQuantity(), stock.availableQuantity());
        }
    }
}
