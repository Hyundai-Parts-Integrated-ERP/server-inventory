package com.allright.serverinventory.stock.dto;

public record StockMovementExportFile(
        String filename,
        byte[] content
) {
}
