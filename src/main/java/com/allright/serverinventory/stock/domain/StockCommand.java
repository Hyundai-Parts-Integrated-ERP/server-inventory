package com.allright.serverinventory.stock.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "stock_commands")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockCommand {

    @Id
    @Column(name = "command_id", length = 100)
    private String commandId;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
