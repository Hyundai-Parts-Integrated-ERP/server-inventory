package com.allright.serverinventory.warehouse.dto;

import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "서비스 간 창고 검증 결과. 비활성 창고도 active=false로 조회됨")
public record WarehouseInternalResponse(
        @Schema(description = "창고 코드", example = "WH-BR-001")
        String code,

        @Schema(description = "창고 유형 (HQ: 본사 창고, BRANCH: 지점)", example = "BRANCH")
        WarehouseType type,

        @Schema(description = "담당 본사 창고 코드. HQ 창고는 null", example = "WH-HQ-001", nullable = true)
        String supplyWarehouseCode,

        @Schema(description = "활성 여부. false이면 신규 입출고·주문의 대상으로 사용할 수 없음", example = "true")
        boolean active
) {

    public static WarehouseInternalResponse from(Warehouse warehouse) {
        return new WarehouseInternalResponse(
                warehouse.getCode(),
                warehouse.getType(),
                warehouse.getSupplyWarehouseCode(),
                warehouse.isActive()
        );
    }
}
