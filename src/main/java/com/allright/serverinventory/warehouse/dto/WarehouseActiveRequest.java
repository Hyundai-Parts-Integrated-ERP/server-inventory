package com.allright.serverinventory.warehouse.dto;

import jakarta.validation.constraints.NotNull;

public record WarehouseActiveRequest(
        @NotNull
        Boolean active,

        @NotNull
        Long version
) {
}
