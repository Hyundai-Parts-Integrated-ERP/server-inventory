package com.allright.serverinventory.stock.repository;

import com.allright.serverinventory.stock.domain.Stock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockRepository extends JpaRepository<Stock, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Stock s where s.sku = :sku and s.warehouseCode = :warehouseCode")
    Optional<Stock> findForUpdate(@Param("sku") String sku,
                                  @Param("warehouseCode") String warehouseCode);

    @Modifying
    @Query(value = """
            INSERT INTO stocks (sku, warehouse_code, current_quantity, reserved_quantity, version)
            VALUES (:sku, :warehouseCode, 0, 0, 0)
            ON CONFLICT (sku, warehouse_code) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("sku") String sku,
                       @Param("warehouseCode") String warehouseCode);

    List<Stock> findByWarehouseCodeAndSkuIn(String warehouseCode, Collection<String> skus);

    Optional<Stock> findBySkuAndWarehouseCode(String sku, String warehouseCode);

    List<Stock> findByWarehouseCodeIn(Collection<String> warehouseCodes);

    List<Stock> findBySkuAndWarehouseCodeInOrderByWarehouseCodeAsc(String sku, Collection<String> warehouseCodes);
}
