package com.allright.serverinventory.stock.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

@Entity
@Table(name = "stock_movements", indexes = {
        @Index(name = "idx_movement_sku_time", columnList = "sku, occurredAt"),
        @Index(name = "idx_movement_wh_time", columnList = "warehouseCode, occurredAt"),
        @Index(name = "idx_movement_user_time", columnList = "performedBy, occurredAt"),
        @Index(name = "idx_movement_command", columnList = "commandId")})
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String sku;

    @Column(name = "unit_at_movement", columnDefinition = "text")
    private String unitAtMovement;

    @Column(nullable = false, length = 30)
    private String warehouseCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MovementType type;

    /** 부호 있음: 입고 +, 출고 - */
    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int balanceAfter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SourceType sourceType;

    @Column(length = 50)
    private String sourceNo;

    @Column(length = 30)
    private String reasonCode;

    @Column(length = 500)
    private String memo;

    @Column(nullable = false, length = 30)
    private String performedBy;

    @Column(nullable = false)
    private OffsetDateTime occurredAt;

    @Column(nullable = false)
    private OffsetDateTime recordedAt;

    @Column(length = 100)
    private String commandId;

    public static StockMovement ofCommand(String commandId, String sku, String unitAtMovement, String warehouseCode,
                                          MovementType type, int signedQuantity, int balanceAfter,
                                          SourceType sourceType, String sourceNo,
                                          String performedBy, OffsetDateTime at) {
        return StockMovement.builder()
                .commandId(commandId)
                .sku(sku)
                .unitAtMovement(unitAtMovement)
                .warehouseCode(warehouseCode)
                .type(type)
                .quantity(signedQuantity)
                .balanceAfter(balanceAfter)
                .sourceType(sourceType)
                .sourceNo(sourceNo)
                .performedBy(performedBy)
                .occurredAt(at)
                .recordedAt(at)
                .build();
    }

    public static StockMovement ofAdjustment(String commandId, String sku, String unitAtMovement, String warehouseCode,
                                             int signedQuantity, int balanceAfter, String sourceNo,
                                             String reasonCode, String memo, String performedBy, OffsetDateTime at) {
        return StockMovement.builder()
                .commandId(commandId)
                .sku(sku)
                .unitAtMovement(unitAtMovement)
                .warehouseCode(warehouseCode)
                .type(MovementType.ADJUST)
                .quantity(signedQuantity)
                .balanceAfter(balanceAfter)
                .sourceType(SourceType.ADJUSTMENT)
                .sourceNo(sourceNo)
                .reasonCode(reasonCode)
                .memo(memo)
                .performedBy(performedBy)
                .occurredAt(at)
                .recordedAt(at)
                .build();
    }

    public static StockMovement ofField(String commandId, String sku, String unitAtMovement, String warehouseCode,
                                        MovementType type, int signedQuantity, int balanceAfter,
                                        SourceType sourceType, String sourceNo,
                                        String reasonCode, String memo,
                                        String performedBy, OffsetDateTime at) {
        return StockMovement.builder()
                .commandId(commandId)
                .sku(sku)
                .unitAtMovement(unitAtMovement)
                .warehouseCode(warehouseCode)
                .type(type)
                .quantity(signedQuantity)
                .balanceAfter(balanceAfter)
                .sourceType(sourceType)
                .sourceNo(sourceNo)
                .reasonCode(reasonCode)
                .memo(memo)
                .performedBy(performedBy)
                .occurredAt(at)
                .recordedAt(at)
                .build();
    }
}
