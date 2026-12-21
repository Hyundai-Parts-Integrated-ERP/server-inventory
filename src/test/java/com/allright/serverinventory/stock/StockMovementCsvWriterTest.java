package com.allright.serverinventory.stock;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.time.ZoneId;
import java.time.OffsetDateTime;
import com.allright.serverinventory.stock.service.StockMovementCsvWriter;
import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.MovementType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StockMovementCsvWriterTest {

    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    static final String HEADER = "발생일시,SKU,부품명,단위,창고,유형,수량,잔량,원천,원천번호,작업자\r\n";

    private StockMovementResponse row(String occurredAt, String itemName, String sourceNo, String performedByName) {
        return new StockMovementResponse(1L, OffsetDateTime.parse(occurredAt), OffsetDateTime.parse(occurredAt),
                "ENG-OIL-5W30-1L", itemName, itemName == null ? null : "EA", "WH-HQ-001", "서울 창고", MovementType.OUTBOUND, -30, 245,
                SourceType.SALES_ORDER, sourceNo, null, null, "HQ002", performedByName);
    }

    private String write(StockMovementResponse... rows) {
        return StockMovementCsvWriter.write(List.of(rows), SEOUL);
    }

    @Test
    @DisplayName("CSV 작성: 이력이 없으면 헤더 한 줄만 쓴다")
    void emptyRows_headerOnly() {
        assertThat(StockMovementCsvWriter.write(List.of(), SEOUL)).isEqualTo(HEADER);
    }

    @Test
    @DisplayName("CSV 작성: 한 행을 열 순서와 형식대로 쓴다")
    void writesRow() {
        String csv = write(row("2026-11-24T06:20:00Z", "엔진오일 5W-30 1L", "SO-2026-0012", null));

        assertThat(csv).isEqualTo(HEADER
                + "2026-11-24 15:20,ENG-OIL-5W30-1L,엔진오일 5W-30 1L,EA,서울 창고,OUTBOUND,-30,245,SALES_ORDER,SO-2026-0012,HQ002\r\n");
    }

    @Test
    @DisplayName("CSV 작성: 발생일시를 Asia/Seoul 기준으로 분 단위까지 쓴다")
    void formatsTimeInZone() {
        // UTC 15:00은 서울에서 다음 날 00:00
        assertThat(write(row("2026-11-24T15:00:00Z", "이름", "SO-1", null)))
                .contains("\r\n2026-11-25 00:00,");
        assertThat(write(row("2026-11-24T06:20:59+09:00", "이름", "SO-1", null)))
                .contains("\r\n2026-11-24 06:20,");
    }

    @Test
    @DisplayName("CSV 작성: 쉼표, 큰따옴표, 줄바꿈이 있는 값은 큰따옴표로 감싼다")
    void escapesSpecialCharacters() {
        String csv = write(row("2026-11-24T06:20:00Z", "볼트, \"M8\"\n세트", "SO-1", null));

        assertThat(csv).contains(",\"볼트, \"\"M8\"\"\n세트\",EA,서울 창고,");
    }

    @Test
    @DisplayName("CSV 작성: 부품 이름이나 원천 번호가 없으면 빈 칸이다")
    void nullValues_empty() {
        String csv = write(row("2026-11-24T06:20:00Z", null, null, null));

        assertThat(csv).endsWith("2026-11-24 15:20,ENG-OIL-5W30-1L,,,서울 창고,OUTBOUND,-30,245,SALES_ORDER,,HQ002\r\n");
    }

    @Test
    @DisplayName("CSV 작성: 처리자 이름이 없으면 사번을 쓰고 있으면 이름을 쓴다")
    void performer_nameOrNumber() {
        assertThat(write(row("2026-11-24T06:20:00Z", "이름", "SO-1", "박철수"))).endsWith(",박철수\r\n");
        assertThat(write(row("2026-11-24T06:20:00Z", "이름", "SO-1", null))).endsWith(",HQ002\r\n");
    }

    @Test
    @DisplayName("CSV 작성: =, +, -, @로 시작하는 텍스트는 앞에 작은따옴표를 붙여 수식 실행을 막는다")
    void formulaPrefix_isNeutralized() {
        String csv = write(row("2026-11-24T06:20:00Z", "=SUM(A1)", "@cmd", "+박철수"));

        assertThat(csv).contains(",'=SUM(A1),EA,");
        assertThat(csv).contains(",'@cmd,");
        assertThat(csv).endsWith(",'+박철수\r\n");
    }

    @Test
    @DisplayName("CSV 작성: 수식 방지는 텍스트 열에만 적용하고 음수 수량은 그대로 쓴다")
    void formulaPrefix_notAppliedToNumbers() {
        assertThat(write(row("2026-11-24T06:20:00Z", "이름", "SO-1", null)))
                .contains(",OUTBOUND,-30,245,");
    }

    @Test
    @DisplayName("CSV 작성: 수식 문자로 시작하면서 쉼표가 있는 텍스트는 작은따옴표를 붙이고 큰따옴표로 감싼다")
    void formulaPrefix_withComma() {
        assertThat(write(row("2026-11-24T06:20:00Z", "-1,2", "SO-1", null)))
                .contains(",\"'-1,2\",EA,");
    }
}
