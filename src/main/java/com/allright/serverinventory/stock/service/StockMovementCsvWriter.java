package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.stock.dto.StockMovementResponse;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StockMovementCsvWriter {

    private static final String HEADER = "발생일시,SKU,부품명,단위,창고,유형,수량,잔량,원천,원천번호,작업자";
    private static final String NEW_LINE = "\r\n";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static String write(List<StockMovementResponse> rows, ZoneId zone) {
        StringBuilder csv = new StringBuilder(HEADER).append(NEW_LINE);
        for (StockMovementResponse row : rows) {
            csv.append(String.join(",",
                            row.occurredAt().atZoneSameInstant(zone).format(TIME),
                            escape(row.sku()),
                            escape(row.itemName()),
                            escape(row.unit()),
                            escape(row.warehouseName()),
                            row.type().name(),
                            String.valueOf(row.quantity()),
                            String.valueOf(row.balanceAfter()),
                            row.sourceType().name(),
                            escape(row.sourceNo()),
                            // 처리자 이름은 User 서비스 연동 전까지 없으므로 사번으로 대체
                            escape(row.performedByName() != null ? row.performedByName() : row.performedBy())))
                    .append(NEW_LINE);
        }
        return csv.toString();
    }

    // 쉼표, 큰따옴표, 줄바꿈이 있으면 큰따옴표로 감싸고 안의 큰따옴표는 두 개로 씀
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
