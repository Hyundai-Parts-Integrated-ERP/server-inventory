package com.allright.serverinventory.stock.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record StockAvailabilityRequest(
        @NotBlank String warehouseCode,
        @NotEmpty @Size(max = 50) List<@NotBlank String> skus
) {
}
