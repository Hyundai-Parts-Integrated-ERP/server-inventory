package com.allright.serverinventory.warehouse.dto.response;

import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "창고 정보")
public record WarehouseResponse(
        @Schema(description = "창고 코드", example = "WH-BR-001")
        String code,

        @Schema(description = "창고 이름", example = "서울 강남지점")
        String name,

        @Schema(description = "창고 유형 (HQ: 본사 창고, BRANCH: 지점)", example = "BRANCH")
        WarehouseType type,

        @Schema(description = "주소", example = "서울특별시 강남구 테헤란로", nullable = true)
        String address,

        @Schema(description = "담당 본사 창고 코드. HQ 창고는 null임", example = "WH-HQ-001", nullable = true)
        String supplyWarehouseCode,

        @Schema(description = "활성 여부. false이면 신규 입출고 대상에서 제외됨", example = "true")
        boolean active,

        @Schema(description = "수정 요청에 그대로 전달해야 하는 `version`. 수정, 활성 변경마다 1씩 증가함", example = "0")
        long version
) {

    public static WarehouseResponse from(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getType(),
                warehouse.getAddress(),
                warehouse.getSupplyWarehouseCode(),
                warehouse.isActive(),
                warehouse.getVersion()
        );
    }
}
