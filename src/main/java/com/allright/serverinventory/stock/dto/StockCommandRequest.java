package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.SourceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record StockCommandRequest(
        @NotBlank @Size(max = 100) String commandId,
        @NotNull SourceType sourceType,
        @NotBlank @Size(max = 50) String sourceNo,
        @NotBlank @Size(max = 30) String performedBy,
        @NotEmpty @Valid List<Line> lines
) {
    public record Line(
            @NotBlank String sku,
            @NotBlank String warehouseCode,
            @Positive @Max(1_000_000) int quantity
    ) {}
}
