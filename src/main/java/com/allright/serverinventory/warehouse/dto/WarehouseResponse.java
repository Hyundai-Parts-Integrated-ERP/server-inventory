package com.allright.serverinventory.warehouse.dto;

import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;

public record WarehouseResponse(
        String code,
        String name,
        WarehouseType type,
        String address,
        String supplyWarehouseCode,
        boolean active
) {

    public static WarehouseResponse from(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getType(),
                warehouse.getAddress(),
                warehouse.getSupplyWarehouseCode(),
                warehouse.isActive()
        );
    }
}
