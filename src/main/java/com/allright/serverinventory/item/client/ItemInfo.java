package com.allright.serverinventory.item.client;

// Item 서비스에서 가져오는 부품 정보
public record ItemInfo(
        String sku,
        String name,
        String category,
        String unit,
        int safetyStock,
        boolean active
) {
}
