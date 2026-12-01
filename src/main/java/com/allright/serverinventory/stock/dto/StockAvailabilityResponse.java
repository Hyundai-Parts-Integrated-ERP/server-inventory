package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.Stock;

import java.util.List;

public record StockAvailabilityResponse(
        String warehouseCode,
        List<Item> stocks
) {

    public record Item(
            String sku,
            int currentQuantity,
            int reservedQuantity,
            int availableQuantity
    ) {
        public static Item from(Stock stock) {
            return new Item(
                    stock.getSku(),
                    stock.getCurrentQuantity(),
                    stock.getReservedQuantity(),
                    stock.availableQuantity()
            );
        }

        public static Item empty(String sku) {
            return new Item(sku, 0, 0, 0);
        }
    }
}
