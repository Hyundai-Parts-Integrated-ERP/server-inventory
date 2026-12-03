package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "부품 한 개의 창고 재고")
public record StockResponse(
        @Schema(description = "부품 SKU", example = "ENG-OIL-5W30-1L")
        String sku,

        @Schema(description = "부품 이름", example = "엔진오일 5W-30 1L", nullable = true)
        String itemName,

        @Schema(description = "단위", example = "EA", nullable = true)
        String unit,

        @Schema(description = "부품 활성 여부", example = "true", nullable = true)
        Boolean itemActive,

        @Schema(description = "창고 코드", example = "WH-HQ-001")
        String warehouseCode,

        @Schema(description = "창고 이름", example = "서울 창고")
        String warehouseName,

        @Schema(description = "현재고", example = "245")
        int currentQuantity,

        @Schema(description = "예약 재고", example = "0")
        int reservedQuantity,

        @Schema(description = "가용 재고 = 현재고 - 예약 재고", example = "245")
        int availableQuantity,

        @Schema(description = "유효 안전재고. 창고별 설정이 있으면 그 값, 없으면 부품 기본값임", example = "50", nullable = true)
        Integer safetyStock,

        @Schema(description = "창고별 안전재고 설정. 설정하지 않았으면 null임", example = "50", nullable = true)
        Integer safetyStockOverride,

        @Schema(description = "과잉 기준. 설정하지 않았으면 null임", example = "300", nullable = true)
        Integer excessThreshold,

        @Schema(description = "재고 상태. 현재고 기준으로 판정함", example = "NORMAL")
        StockStatus status,

        @Schema(description = "마지막 재고 이동 시각. 이동한 적이 없으면 null임",
                example = "2026-11-24T15:20:00+09:00", nullable = true)
        OffsetDateTime lastMovedAt,

        @Schema(description = "재고 버전. 재고 행이 아직 없으면 0임", example = "12")
        long version
) {

    // item은 부품 정보를 가져오지 못한 경우 null
    public static StockResponse of(Stock stock, Warehouse warehouse, ItemInfo item, Integer safetyStock) {
        return new StockResponse(
                stock.getSku(),
                item == null ? null : item.name(),
                item == null ? null : item.unit(),
                item == null ? null : item.active(),
                warehouse.getCode(),
                warehouse.getName(),
                stock.getCurrentQuantity(),
                stock.getReservedQuantity(),
                stock.availableQuantity(),
                safetyStock,
                stock.getSafetyStockOverride(),
                stock.getExcessThreshold(),
                StockStatus.of(stock.getCurrentQuantity(), safetyStock, stock.getExcessThreshold()),
                stock.getLastMovedAt(),
                stock.getVersion()
        );
    }
}
