package com.allright.serverinventory.stock.domain;

import com.allright.serverinventory.global.exception.BusinessException;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

import static com.allright.serverinventory.stock.exception.StockErrorCode.INSUFFICIENT_STOCK;
import static com.allright.serverinventory.stock.exception.StockErrorCode.NEGATIVE_STOCK;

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

    // 보낸 필드만 반영. 안전재고와 과잉 기준의 선후 관계는 Service에서 검증함
    public void changeThresholds(boolean overrideProvided, Integer override,
                                 boolean excessProvided, Integer excess) {
        if (overrideProvided) {
            this.safetyStockOverride = override;
        }
        if (excessProvided) {
            this.excessThreshold = excess;
        }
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

    // 실물은 움직이지 않으므로 lastMovedAt은 바꾸지 않음
    public void reserve(int quantity) {
        this.reservedQuantity += quantity;
    }

    // 증감량을 부호 있게 받아 반영. 결과가 0보다 작으면 거부함
    public void adjust(int delta, OffsetDateTime at) {
        if (currentQuantity + delta < 0) {
            throw new BusinessException(NEGATIVE_STOCK);
        }
        this.currentQuantity += delta;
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

    public void release(int quantity) {
        this.reservedQuantity -= quantity;
    }

    public void shipReserved(int quantity, OffsetDateTime at) {
        this.currentQuantity -= quantity;
        this.reservedQuantity -= quantity;
        this.lastMovedAt = at;
    }
}
