package com.allright.serverinventory.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WarehouseUpdateRequest(
        @NotBlank
        @Size(max = 50)
        String name,

        @Size(max = 200)
        String address,

        @NotNull
        Long version
) {
}
