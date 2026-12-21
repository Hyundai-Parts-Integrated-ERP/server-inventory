package com.allright.serverinventory.stock.dto.response;

import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "재고 이동 이력")
public record StockMovementResponse(
        @Schema(description = "이력 ID", example = "9812")
        Long id,

        @Schema(description = "업무 발생 시각", example = "2026-11-24T15:20:00+09:00")
        OffsetDateTime occurredAt,

        @Schema(description = "시스템 기록 시각", example = "2026-11-24T15:20:03+09:00")
        OffsetDateTime recordedAt,

        @Schema(description = "부품 SKU", example = "ENG-OIL-5W30-1L")
        String sku,

        @Schema(description = "부품 이름. 부품 정보가 없으면 null임", example = "엔진오일 5W-30 1L", nullable = true)
        String itemName,

        @Schema(description = "이동 당시 부품 단위. 저장된 단위가 없으면 현재 단위, 둘 다 없으면 null", example = "EA", nullable = true)
        String unit,

        @Schema(description = "창고 코드", example = "WH-HQ-001")
        String warehouseCode,

        @Schema(description = "창고 이름", example = "서울 창고")
        String warehouseName,

        @Schema(description = "이동 유형", example = "OUTBOUND")
        MovementType type,

        @Schema(description = "이동 수량. 증가는 양수, 감소는 음수임", example = "-30")
        int quantity,

        @Schema(description = "이동 후 현재고", example = "245")
        int balanceAfter,

        @Schema(description = "원천 유형", example = "SALES_ORDER")
        SourceType sourceType,

        @Schema(description = "원천 문서 번호", example = "SO-2026-0012", nullable = true)
        String sourceNo,

        @Schema(description = "사유 코드", example = "DAMAGED", nullable = true)
        String reasonCode,

        @Schema(description = "메모", example = "파손 확인", nullable = true)
        String memo,

        @Schema(description = "처리자 사번", example = "HQ002")
        String performedBy,

        @Schema(description = "처리자 이름. User 서비스 연동 전까지 null임", nullable = true)
        String performedByName
) {

    // item은 부품 정보를 가져오지 못한 경우 null. 처리자 이름은 User 서비스 연동 전까지 null
    public static StockMovementResponse of(StockMovement movement, Warehouse warehouse, ItemInfo item) {
        String unit = movement.getUnitAtMovement();
        if (unit == null && item != null) {
            unit = item.unit();
        }
        return new StockMovementResponse(
                movement.getId(),
                movement.getOccurredAt(),
                movement.getRecordedAt(),
                movement.getSku(),
                item == null ? null : item.name(),
                unit,
                movement.getWarehouseCode(),
                warehouse.getName(),
                movement.getType(),
                movement.getQuantity(),
                movement.getBalanceAfter(),
                movement.getSourceType(),
                movement.getSourceNo(),
                movement.getReasonCode(),
                movement.getMemo(),
                movement.getPerformedBy(),
                null
        );
    }
}
