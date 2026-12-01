package com.allright.serverinventory.warehouse.dto;

import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;

public record WarehouseInternalResponse(
        String code,
        WarehouseType type,
        String supplyWarehouseCode,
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
