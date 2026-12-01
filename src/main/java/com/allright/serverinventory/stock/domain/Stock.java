package com.allright.serverinventory.stock.domain;

import com.allright.serverinventory.global.exception.BusinessException;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

import static com.allright.serverinventory.stock.exception.StockErrorCode.INSUFFICIENT_STOCK;

@Entity
@Table(name = "stocks", uniqueConstraints = @UniqueConstraint(columnNames = {"sku", "warehouse_code"}))
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String sku;

    @Column(name = "warehouse_code", nullable = false, length = 30)
    private String warehouseCode;

    @Column(nullable = false)
    private int currentQuantity;

    @Column(nullable = false)
    private int reservedQuantity;

    private Integer safetyStockOverride;

    private Integer excessThreshold;

    private OffsetDateTime lastMovedAt;

    @Version
    private long version;

    public int availableQuantity() {
        return currentQuantity - reservedQuantity;
    }

    public void increase(int quantity, OffsetDateTime at) {
        this.currentQuantity += quantity;
        this.lastMovedAt = at;
    }

    public void decrease(int quantity, OffsetDateTime at) {
        if (availableQuantity() < quantity) {
            throw new BusinessException(INSUFFICIENT_STOCK);
        }
        this.currentQuantity -= quantity;
        this.lastMovedAt = at;
    }

    public static Stock of(String sku, String warehouseCode, int current, int reserved, Integer safetyStockOverride) {
        return Stock.builder()
                .sku(sku)
                .warehouseCode(warehouseCode)
                .currentQuantity(current)
                .reservedQuantity(reserved)
                .safetyStockOverride(safetyStockOverride)
                .build();
    }
}
