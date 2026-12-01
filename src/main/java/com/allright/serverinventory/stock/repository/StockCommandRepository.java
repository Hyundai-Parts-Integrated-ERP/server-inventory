package com.allright.serverinventory.stock.repository;

import com.allright.serverinventory.stock.domain.StockCommand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;

public interface StockCommandRepository extends JpaRepository<StockCommand, String> {

    @Modifying
    @Query(value = """
            INSERT INTO stock_commands (command_id, request_hash, created_at)
                        VALUES (:commandId, :requestHash, :createdAt)
                        ON CONFLICT (command_id) DO NOTHING 
            """, nativeQuery = true)
    int insertIfAbsent(@Param("commandId") String commandId,
                       @Param("requestHash") String requestHash,
                       @Param("createdAt") OffsetDateTime createdAt);
}
