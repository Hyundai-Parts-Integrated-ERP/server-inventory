package com.allright.serverinventory.stock.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "전체 창고의 일별 입출고 이력 건수")
public record DailyStockMovementResponse(List<Day> days) {

    public record Day(
            @Schema(description = "발생일 (Asia/Seoul)", example = "2026-12-08")
            LocalDate date,

            @Schema(description = "입고 이력 건수", example = "12")
            long inbound,

            @Schema(description = "출고 이력 건수", example = "7")
            long outbound
    ) {
    }
}
