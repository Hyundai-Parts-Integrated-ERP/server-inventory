package com.allright.serverinventory.stock.repository;

import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long>, JpaSpecificationExecutor<StockMovement> {
    List<StockMovement> findByCommandIdOrderByIdAsc(String commandId);

    // 재고 조정 번호용 순번. 시퀀스는 db/adjustment-sequence.sql로 만듦
    @Query(value = "SELECT nextval('adjustment_no_seq')", nativeQuery = true)
    long nextAdjustmentNo();

    // 현장 출고 번호용 순번. 시퀀스는 db/adjustment-sequence.sql로 만듦
    @Query(value = "SELECT nextval('field_outbound_no_seq')", nativeQuery = true)
    long nextFieldOutboundNo();

    // 현장 입고 번호용 순번. 시퀀스는 db/adjustment-sequence.sql로 만듦
    @Query(value = "SELECT nextval('field_inbound_no_seq')", nativeQuery = true)
    long nextFieldInboundNo();

    long countByTypeAndWarehouseCodeInAndOccurredAtGreaterThanEqual(
            MovementType type, Collection<String> warehouseCodes, OffsetDateTime since);

    List<StockMovement> findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(
            String sku, Collection<String> warehouseCodes);

    List<StockMovement> findTop5ByWarehouseCodeInOrderByOccurredAtDescIdDesc(
            Collection<String> warehouseCodes);
}
