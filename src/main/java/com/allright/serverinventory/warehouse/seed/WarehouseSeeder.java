package com.allright.serverinventory.warehouse.seed;

import com.allright.serverinventory.global.util.SeedCsv;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(1)
@RequiredArgsConstructor
public class WarehouseSeeder implements ApplicationRunner {

    private final WarehouseRepository warehouseRepository;

    @Override
    public void run(ApplicationArguments args) {
        // 중복 적재 방지, update 모드에서 재기동해도 중복 적재 X
        if (warehouseRepository.count() > 0) {
            return ;
        }
        // code | name | type | address | supply_warehouse_code | active
        List<Warehouse> warehouses = SeedCsv.read("seed/warehouses.csv").stream()
                .map(c -> Warehouse.of(
                        c[0], c[1], WarehouseType.valueOf(c[2]), c[3],
                        c[4].isBlank() ? null : c[4],
                        Boolean.parseBoolean(c[5])))
                .toList();
        warehouseRepository.saveAll(warehouses);
    }
}
