package com.allright.serverinventory.warehouse.repository;

import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    Optional<Warehouse> findByCode(String code);

    List<Warehouse> findAllByOrderByCodeAsc();

    boolean existsByCode(String code);

    long countByTypeAndActiveTrue(WarehouseType warehouseType);
}
