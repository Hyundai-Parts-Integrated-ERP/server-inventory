package com.allright.serverinventory.warehouse.domain;

import com.allright.serverinventory.global.auth.Tenancy;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "warehouses", uniqueConstraints = {
        @UniqueConstraint(name = "uk_warehouses_code", columnNames = "code"),
        @UniqueConstraint(name = "uk_warehouses_name", columnNames = "name")
})
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private WarehouseType type;

    @Column(length = 30)
    private String supplyWarehouseCode;

    @Column(length = 200)
    private String address;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private long version;

    public static Warehouse of(String code, String name, WarehouseType type, String address, String supplyWarehouseCode, boolean active) {
        return Warehouse.builder()
                .code(code)
                .name(name)
                .type(type)
                .address(address)
                .supplyWarehouseCode(supplyWarehouseCode)
                .active(active)
                .build();
    }

    public void updateInfo(String name, String address) {
        this.name = name;
        this.address = address;
    }

    public void changeActive(boolean active) {
        this.active = active;
    }

    public boolean isVisibleTo(Tenancy tenancy) {
        return tenancy.canAccess(code) && (!tenancy.isBranch() || type == WarehouseType.BRANCH);
    }
}
