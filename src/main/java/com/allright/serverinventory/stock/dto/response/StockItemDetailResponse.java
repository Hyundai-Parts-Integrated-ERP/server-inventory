package com.allright.serverinventory.stock.dto.response;

import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "부품별 창고 재고와 최근 이동")
public record StockItemDetailResponse(
        @Schema(description = "부품 SKU", example = "ENG-OIL-5W30-1L")
        String sku,

        @Schema(description = "부품 이름", example = "엔진오일 5W-30 1L")
        String itemName,

        @Schema(description = "부품 분류", example = "엔진/오일")
        String category,

        @Schema(description = "단위", example = "EA")
        String unit,

        @Schema(description = "부품 활성 여부", example = "true")
        boolean itemActive,

        @Schema(description = "창고별 재고. 조회 가능한 창고에 재고가 없으면 빈 목록임")
        List<WarehouseStock> warehouses,

        @Schema(description = "최근 재고 이동. 최신순 최대 5건")
        List<RecentMovement> recentMovements
) {

    public static StockItemDetailResponse of(ItemInfo item, List<WarehouseStock> warehouses,
                                             List<RecentMovement> recentMovements) {
        return new StockItemDetailResponse(
                item.sku(), item.name(), item.category(), item.unit(), item.active(),
                warehouses, recentMovements);
    }

    @Schema(name = "StockItemWarehouse", description = "창고별 재고")
    public record WarehouseStock(
            @Schema(description = "창고 코드", example = "WH-HQ-001")
            String warehouseCode,

            @Schema(description = "창고 이름", example = "서울 창고")
            String warehouseName,

            @Schema(description = "현재고", example = "245")
            int currentQuantity,

            @Schema(description = "가용 재고 = 현재고 - 예약 재고", example = "245")
            int availableQuantity,

            @Schema(description = "유효 안전재고", example = "50", nullable = true)
            Integer safetyStock
    ) {
        public static WarehouseStock of(Stock stock, Warehouse warehouse, Integer safetyStock) {
            return new WarehouseStock(
                    warehouse.getCode(), warehouse.getName(),
                    stock.getCurrentQuantity(), stock.availableQuantity(), safetyStock);
        }
    }

    @Schema(name = "StockRecentMovement", description = "재고 이동")
    public record RecentMovement(
            @Schema(description = "이력 ID", example = "9812")
            Long id,

            @Schema(description = "발생 시각", example = "2026-11-24T15:20:00+09:00")
            OffsetDateTime occurredAt,

            @Schema(description = "이동 유형", example = "OUTBOUND")
            MovementType type,

            @Schema(description = "수량. 입고는 양수, 출고는 음수임", example = "-30")
            int quantity,

            @Schema(description = "창고 코드", example = "WH-HQ-001")
            String warehouseCode,

            @Schema(description = "처리자 사번", example = "HQ002")
            String performedBy,

            @Schema(description = "처리자 이름. User 서비스 연동 전까지 null임", example = "박철수", nullable = true)
            String performedByName
    ) {
        public static RecentMovement from(StockMovement movement) {
            return new RecentMovement(
                    movement.getId(), movement.getOccurredAt(), movement.getType(), movement.getQuantity(),
                    movement.getWarehouseCode(), movement.getPerformedBy(), null);
        }
    }
}
