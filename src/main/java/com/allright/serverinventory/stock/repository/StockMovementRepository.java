package com.allright.serverinventory.stock.repository;

import com.allright.serverinventory.stock.domain.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findByCommandIdOrderByIdAsc(String commandId);
}
