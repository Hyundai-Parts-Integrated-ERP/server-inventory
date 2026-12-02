package com.allright.serverinventory.warehouse.dto;

import com.allright.serverinventory.warehouse.domain.WarehouseType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WarehouseCreateRequest(
        @NotBlank
        @Size(max = 30)
        @Pattern(regexp = "^[A-Za-z0-9-]+$", message = "영어, 숫자, 하이픈만 사용할 수 있습니다.")
        String code,

        @NotBlank
        @Size(max = 50)
        String name,

        @NotNull
        WarehouseType type,

        @Size(max = 200)
        String address,

        @Size(max = 30)
        String supplyWarehouseCode
) {
}
