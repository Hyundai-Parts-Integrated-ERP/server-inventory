package com.allright.serverinventory.warehouse.repository;

import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    Optional<Warehouse> findByCode(String code);

    List<Warehouse> findAllByOrderByCodeAsc();

    boolean existsByCodeIgnoreCase(String code);

    long countByTypeAndActiveTrue(WarehouseType warehouseType);

    // 해당 유형의 모든 행을 코드순으로 잠근다 (항상 같은 순서로 잠가 교착을 피한다)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Warehouse w where w.type = :type order by w.code")
    List<Warehouse> findAllByTypeForUpdate(@Param("type") WarehouseType type);
}
