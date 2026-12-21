package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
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
                            text(row.sku()),
                            text(row.itemName()),
                            text(row.unit()),
                            text(row.warehouseName()),
                            row.type().name(),
                            String.valueOf(row.quantity()),
                            String.valueOf(row.balanceAfter()),
                            row.sourceType().name(),
                            text(row.sourceNo()),
                            // 처리자 이름은 User 서비스 연동 전까지 없으므로 사번으로 대체
                            text(row.performedByName() != null ? row.performedByName() : row.performedBy())))
                    .append(NEW_LINE);
        }
        return csv.toString();
    }

    // 엑셀이 수식으로 실행하지 않도록 =, +, -, @, 탭, 줄바꿈으로 시작하는 텍스트 앞에 작은따옴표를 붙임
    // 숫자 열(수량, 잔량)은 음수가 정상 값이므로 이 처리를 거치지 않음
    private static String text(String value) {
        if (value != null && !value.isEmpty() && "=+-@\t\r\n".indexOf(value.charAt(0)) >= 0) {
            return escape("'" + value);
        }
        return escape(value);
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
