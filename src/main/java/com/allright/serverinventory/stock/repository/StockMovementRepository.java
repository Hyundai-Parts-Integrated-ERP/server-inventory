package com.allright.serverinventory.stock.repository;

import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long>, JpaSpecificationExecutor<StockMovement> {
    List<StockMovement> findByCommandIdOrderByIdAsc(String commandId);

    long countByTypeAndWarehouseCodeInAndOccurredAtGreaterThanEqual(
            MovementType type, Collection<String> warehouseCodes, OffsetDateTime since);

    List<StockMovement> findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(
            String sku, Collection<String> warehouseCodes);
}
