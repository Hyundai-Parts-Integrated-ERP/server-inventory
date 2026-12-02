package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.Stock;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "가용 재고 조회 결과. 조회 시점의 스냅샷이며 출고(decrease) 시점에 다시 검증됨")
public record StockAvailabilityResponse(
        @Schema(description = "조회한 창고 코드", example = "WH-HQ-001")
        String warehouseCode,

        @Schema(description = "SKU별 재고. 요청한 순서(중복 제거)이며, 재고 행이 없는 SKU는 모든 수량이 0")
        List<Item> stocks
) {

    @Schema(name = "StockAvailabilityItem", description = "SKU별 재고")
    public record Item(
            @Schema(description = "부품 SKU", example = "ENG-OIL-5W30-1L")
            String sku,

            @Schema(description = "현재고", example = "245")
            int currentQuantity,

            @Schema(description = "예약 재고(다른 주문에 배정되어 사용할 수 없는 수량)", example = "0")
            int reservedQuantity,

            @Schema(description = "가용 재고 = 현재고 - 예약 재고. 저장하지 않고 계산한 값", example = "245")
            int availableQuantity
    ) {
        public static Item from(Stock stock) {
            return new Item(
                    stock.getSku(),
                    stock.getCurrentQuantity(),
                    stock.getReservedQuantity(),
                    stock.availableQuantity()
            );
        }

        public static Item empty(String sku) {
            return new Item(sku, 0, 0, 0);
        }
    }
}
