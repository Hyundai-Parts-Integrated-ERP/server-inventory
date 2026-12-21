package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.response.DailyStockMovementResponse.Day;
import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
import com.allright.serverinventory.stock.dto.StockMovementSearchCondition;
import com.allright.serverinventory.stock.dto.StockMovementSort;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.service.StockMovementQueryService;
import com.allright.serverinventory.support.SeedItemClientConfig;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 DB가 필요한 통합 테스트. 테스트 전용 창고의 데이터만 만들고 지운다
@SpringBootTest
@Import(SeedItemClientConfig.class)
class StockMovementSearchTest {

    static final String WH1 = "WH-BR-TM1";
    static final String WH2 = "WH-BR-TM2";
    static final String SKU_A = "TEST-MV-A";
    static final String SKU_B = "TEST-MV-B";
    static final LocalDate DAY = LocalDate.of(2020, 1, 10);
    static final String NOON = "2020-01-10T12:00:00+09:00";
    static final Tenancy HQ = new Tenancy("HQ", "HQ");

    @Autowired
    StockMovementQueryService queryService;
    @Autowired
    StockMovementRepository movementRepository;
    @Autowired
    WarehouseRepository warehouseRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanUp();
        warehouseRepository.save(Warehouse.of(WH1, "이력 테스트 지점 1", WarehouseType.BRANCH, null, null, true));
        warehouseRepository.save(Warehouse.of(WH2, "이력 테스트 지점 2", WarehouseType.BRANCH, null, null, true));
    }

    @AfterEach
    void cleanUp() {
        for (String code : List.of(WH1, WH2)) {
            jdbcTemplate.update("delete from stock_movements where warehouse_code = ?", code);
            warehouseRepository.findByCode(code).ifPresent(warehouseRepository::delete);
        }
    }

    private Long save(String sku, String warehouse, MovementType type, String sourceNo, String occurredAt) {
        OffsetDateTime at = OffsetDateTime.parse(occurredAt);
        return movementRepository.save(StockMovement.builder()
                .sku(sku).warehouseCode(warehouse).type(type)
                .quantity(type == MovementType.OUTBOUND ? -1 : 1).balanceAfter(10)
                .sourceType(SourceType.SALES_ORDER).sourceNo(sourceNo)
                .performedBy("TEST001").occurredAt(at).recordedAt(at)
                .build()).getId();
    }

    // 테스트 창고만 대상으로 하루를 조회
    private List<Long> search(String keyword, String sku, List<MovementType> types, String sourceNo, Tenancy tenancy) {
        StockMovementSearchCondition condition = new StockMovementSearchCondition(
                keyword, sku, List.of(WH1, WH2), types, sourceNo, DAY, DAY);
        return queryService.getMovements(condition, StockMovementSort.parse(null), new PageQuery(0, 50), tenancy)
                .content().stream()
                .map(StockMovementResponse::id)
                .toList();
    }

    @Test
    @DisplayName("일별 집계는 서울 자정부터 전체 창고의 입출고 이력만 세고 빈 날짜를 채운다")
    void dailyMovementCountsIncludeDateBoundariesAndEmptyDays() {
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", "2020-01-09T14:59:59Z");
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-2", "2020-01-09T15:00:00Z");
        save(SKU_A, WH2, MovementType.INBOUND, "SO-TS-3", NOON);
        save(SKU_A, WH2, MovementType.ADJUST, "SO-TS-4", NOON);
        save(SKU_A, WH2, MovementType.TRANSFER, "SO-TS-5", NOON);
        save(SKU_A, WH1, MovementType.OUTBOUND, "SO-TS-6", "2020-01-12T14:59:59Z");
        save(SKU_A, WH2, MovementType.OUTBOUND, "SO-TS-7", "2020-01-12T15:00:00Z");

        assertThat(queryService.getDailyMovements(DAY, DAY.plusDays(2)).days()).containsExactly(
                new Day(DAY, 2, 0),
                new Day(DAY.plusDays(1), 0, 0),
                new Day(DAY.plusDays(2), 0, 1));
        assertThat(queryService.getDailyMovements(DAY, DAY).days()).containsExactly(new Day(DAY, 2, 0));
    }

    @Test
    @DisplayName("일별 집계는 최대 30일을 허용하고 기간이 역전되거나 넘으면 거절한다")
    void dailyMovementCountsValidateDateRange() {
        assertThat(queryService.getDailyMovements(DAY, DAY.plusDays(29)).days()).hasSize(30);
        assertThatThrownBy(() -> queryService.getDailyMovements(DAY, DAY.minusDays(1)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));
        assertThatThrownBy(() -> queryService.getDailyMovements(DAY, DAY.plusDays(30)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));
    }

    @Test
    @DisplayName("검색: 지점은 자기 지점 창고의 이력만 본다")
    void branch_seesOwnOnly() {
        Long own = save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", NOON);
        Long other = save(SKU_A, WH2, MovementType.INBOUND, "SO-TS-1", NOON);

        assertThat(search(null, null, null, null, new Tenancy("BRANCH", WH1))).containsExactly(own);
        assertThat(search(null, null, null, null, HQ)).containsExactlyInAnyOrder(own, other);
    }

    @Test
    @DisplayName("검색: 종료일의 마지막 시각까지 포함하고 다음 날은 제외한다")
    void includesWholeEndDate() {
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", "2020-01-09T23:59:59+09:00");
        Long first = save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", "2020-01-10T00:00:00+09:00");
        Long last = save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", "2020-01-10T23:59:59+09:00");
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", "2020-01-11T00:00:00+09:00");

        // 기본 정렬은 최신순
        assertThat(search(null, null, null, null, HQ)).containsExactly(last, first);
    }

    @Test
    @DisplayName("검색: keyword는 SKU 부분 일치이며 %와 _는 문자로 취급한다")
    void keywordEscapesWildcard() {
        Long a = save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", NOON);
        save(SKU_B, WH1, MovementType.INBOUND, "SO-TS-1", NOON);

        assertThat(search(" mv-a ", null, null, null, HQ)).containsExactly(a);
        assertThat(search("%", null, null, null, HQ)).isEmpty();
        assertThat(search("mv_a", null, null, null, HQ)).isEmpty();
        assertThat(search("\\", null, null, null, HQ)).isEmpty();
    }

    @Test
    @DisplayName("검색: sku, types, sourceNo 조건을 함께 적용한다")
    void combinesConditions() {
        Long match = save(SKU_A, WH1, MovementType.OUTBOUND, "SO-TS-1", NOON);
        save(SKU_B, WH1, MovementType.OUTBOUND, "SO-TS-1", NOON);
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", NOON);
        save(SKU_A, WH1, MovementType.OUTBOUND, "SO-TS-2", NOON);

        assertThat(search(null, SKU_A, List.of(MovementType.OUTBOUND), "SO-TS-1", HQ)).containsExactly(match);
    }

    @Test
    @DisplayName("검색: page × size가 int 범위를 넘으면 오류 없이 빈 목록과 전체 건수를 반환한다")
    void hugePage_returnsEmptyContent() {
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", NOON);
        save(SKU_B, WH1, MovementType.INBOUND, "SO-TS-2", NOON);
        StockMovementSearchCondition condition = new StockMovementSearchCondition(
                null, null, List.of(WH1), null, null, DAY, DAY);

        PageResponse<StockMovementResponse> result = queryService.getMovements(
                condition, StockMovementSort.parse(null), new PageQuery(Integer.MAX_VALUE, 100), HQ);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.totalPages()).isEqualTo(1);
        assertThat(result.page()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    @DisplayName("검색: 마지막 페이지를 넘는 일반 page도 빈 목록이다")
    void pageBeyondLast_returnsEmptyContent() {
        save(SKU_A, WH1, MovementType.INBOUND, "SO-TS-1", NOON);
        StockMovementSearchCondition condition = new StockMovementSearchCondition(
                null, null, List.of(WH1), null, null, DAY, DAY);

        PageResponse<StockMovementResponse> result = queryService.getMovements(
                condition, StockMovementSort.parse(null), new PageQuery(5, 20), HQ);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isEqualTo(1);
    }
}
