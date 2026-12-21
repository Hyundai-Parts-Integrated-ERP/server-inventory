package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.response.StockResponse;
import com.allright.serverinventory.stock.dto.StockSearchCondition;
import com.allright.serverinventory.stock.dto.StockSort;
import com.allright.serverinventory.stock.dto.response.StockSummaryResponse;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.stock.service.StockQueryService;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockListQueryServiceTest {

    static final String HQ_WH = "WH-HQ-001";
    static final String BR_WH = "WH-BR-001";
    static final String BR_WH2 = "WH-BR-002";
    static final Tenancy HQ = new Tenancy("HQ", "HQ");
    static final Tenancy BRANCH = new Tenancy("BRANCH", BR_WH);

    @Mock
    WarehouseRepository warehouseRepository;
    @Mock
    StockRepository stockRepository;
    @Mock
    StockMovementRepository movementRepository;

    final Clock clock = Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"), ZoneId.of("Asia/Seoul"));

    // 모든 SKU의 부품 기본 안전재고는 10
    final ItemClient itemClient = skus -> skus.stream()
            .map(sku -> new ItemInfo(sku, sku + " 이름", "분류", "EA", 10, true))
            .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));

    StockQueryService service;

    @BeforeEach
    void setUp() {
        service = new StockQueryService(warehouseRepository, stockRepository, itemClient, movementRepository,
                branchCode -> 0, clock);
        when(warehouseRepository.findAll()).thenReturn(List.of(
                Warehouse.of(HQ_WH, "서울 창고", WarehouseType.HQ, "서울", null, true),
                Warehouse.of(BR_WH, "서울 강남지점", WarehouseType.BRANCH, "서울", HQ_WH, true),
                Warehouse.of(BR_WH2, "서울 서초지점", WarehouseType.BRANCH, "서울", HQ_WH, true)));
    }

    private Stock stock(String sku, String warehouse, int quantity) {
        return Stock.of(sku, warehouse, quantity, 0, null);
    }

    // 요청한 창고의 재고만 돌려주는 저장소
    private void givenStocks(Stock... stocks) {
        when(stockRepository.findByWarehouseCodeIn(any())).thenAnswer(invocation -> {
            Collection<String> codes = invocation.getArgument(0);
            return List.of(stocks).stream().filter(s -> codes.contains(s.getWarehouseCode())).toList();
        });
    }

    private PageResponse<StockResponse> list(String keyword, List<String> codes, List<StockStatus> statuses,
                                             Tenancy tenancy) {
        return service.getStocks(new StockSearchCondition(keyword, codes, statuses),
                StockSort.parse(null), new PageQuery(0, 20), tenancy);
    }

    @Test
    @DisplayName("목록: 본사는 모든 창고의 재고를 sku 순으로 본다")
    void hq_seesAll() {
        givenStocks(stock("B-SKU", HQ_WH, 20), stock("A-SKU", BR_WH, 20), stock("C-SKU", BR_WH2, 20));

        PageResponse<StockResponse> result = list(null, null, null, HQ);

        assertThat(result.content()).extracting(StockResponse::sku).containsExactly("A-SKU", "B-SKU", "C-SKU");
        assertThat(result.totalElements()).isEqualTo(3);
    }

    @Test
    @DisplayName("목록: 지점은 자기 지점 재고만 본다")
    void branch_seesOwnOnly() {
        givenStocks(stock("A-SKU", HQ_WH, 20), stock("A-SKU", BR_WH, 20), stock("A-SKU", BR_WH2, 20));

        assertThat(list(null, null, null, BRANCH).content())
                .extracting(StockResponse::warehouseCode).containsExactly(BR_WH);
        verify(stockRepository).findByWarehouseCodeIn(Set.of(BR_WH));
    }

    @Test
    @DisplayName("목록: 지점의 소속 코드가 본사 창고여도 본사 재고는 보이지 않는다")
    void branchWithHqCode_empty() {
        assertThat(list(null, null, null, new Tenancy("BRANCH", HQ_WH)).content()).isEmpty();
        verifyNoInteractions(stockRepository);
    }

    @Test
    @DisplayName("목록: 지점이 소속 밖 창고를 필터로 보내면 빈 결과이다")
    void branch_requestsOtherWarehouse() {
        PageResponse<StockResponse> result = list(null, List.of(HQ_WH, BR_WH2), null, BRANCH);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalPages()).isZero();
        verifyNoInteractions(stockRepository);
    }

    @Test
    @DisplayName("목록: warehouseCodes로 창고를 좁힌다")
    void filterByWarehouse() {
        givenStocks(stock("A-SKU", HQ_WH, 20), stock("A-SKU", BR_WH, 20));

        assertThat(list(null, List.of(HQ_WH), null, HQ).content())
                .extracting(StockResponse::warehouseCode).containsExactly(HQ_WH);
    }

    @Test
    @DisplayName("목록: keyword는 SKU 부분 일치이며 대소문자를 구분하지 않는다")
    void filterByKeyword() {
        givenStocks(stock("ENG-OIL-1", HQ_WH, 20), stock("OIL-FLT-1", HQ_WH, 20), stock("BRK-PAD-1", HQ_WH, 20));

        assertThat(list(" oil ", null, null, HQ).content())
                .extracting(StockResponse::sku).containsExactly("ENG-OIL-1", "OIL-FLT-1");
    }

    @Test
    @DisplayName("목록: keyword는 부품명도 부분 일치로 찾는다")
    void filterByItemName() {
        // 부품명은 "SKU 이름" 형식이라 SKU에 없는 "이름"으로는 부품명만 일치함
        givenStocks(stock("ENG-OIL-1", HQ_WH, 20), stock("BRK-PAD-1", HQ_WH, 20));

        assertThat(list("PAD-1 이름", null, null, HQ).content())
                .extracting(StockResponse::sku).containsExactly("BRK-PAD-1");
    }

    @Test
    @DisplayName("목록: status로 거른 뒤 전체 건수를 센다")
    void filterByStatus() {
        givenStocks(stock("A-SKU", HQ_WH, 0), stock("B-SKU", HQ_WH, 5), stock("C-SKU", HQ_WH, 50));

        PageResponse<StockResponse> result = list(null, null, List.of(StockStatus.LOW), HQ);

        assertThat(result.content()).extracting(StockResponse::sku).containsExactly("B-SKU");
        assertThat(result.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("목록: status를 여러 개 보내면 그중 하나에 해당하는 재고를 본다")
    void filterByStatuses() {
        givenStocks(stock("A-SKU", HQ_WH, 0), stock("B-SKU", HQ_WH, 5), stock("C-SKU", HQ_WH, 50));

        PageResponse<StockResponse> result = list(null, null, List.of(StockStatus.LOW, StockStatus.OUT), HQ);

        assertThat(result.content()).extracting(StockResponse::sku).containsExactly("A-SKU", "B-SKU");
        assertThat(result.totalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("목록: 정렬한 뒤 페이지를 자른다")
    void sortThenPage() {
        givenStocks(stock("A-SKU", HQ_WH, 10), stock("B-SKU", HQ_WH, 30), stock("C-SKU", HQ_WH, 20));

        PageResponse<StockResponse> result = service.getStocks(new StockSearchCondition(null, null, null),
                StockSort.parse("currentQuantity,desc"), new PageQuery(1, 2), HQ);

        assertThat(result.content()).extracting(StockResponse::sku).containsExactly("A-SKU");
        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.totalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("KPI: 행 수가 아니라 고유 SKU 수를 세고, 한 SKU가 부족과 없음에 모두 포함될 수 있다")
    void summary_countsDistinctSku() {
        givenStocks(
                stock("A-SKU", HQ_WH, 5), stock("A-SKU", BR_WH, 3),   // 두 창고에서 부족
                stock("B-SKU", HQ_WH, 0), stock("B-SKU", BR_WH, 4),   // 없음 + 부족
                stock("C-SKU", HQ_WH, 50));

        StockSummaryResponse summary = service.getSummary(null, HQ);

        assertThat(summary.totalSku()).isEqualTo(3);
        assertThat(summary.lowStockCount()).isEqualTo(2);
        assertThat(summary.outOfStockCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("KPI: 조정 건수는 조회 범위 창고의 최근 7일 ADJUST 이력을 센다")
    void summary_adjustments() {
        givenStocks(stock("A-SKU", BR_WH, 50));
        OffsetDateTime since = OffsetDateTime.now(clock).minusDays(7);
        when(movementRepository.countByTypeAndWarehouseCodeInAndOccurredAtGreaterThanEqual(
                eq(MovementType.ADJUST), eq(Set.of(BR_WH)), eq(since))).thenReturn(2L);

        assertThat(service.getSummary(null, BRANCH).adjustmentCountLast7Days()).isEqualTo(2);
    }

    @Test
    @DisplayName("KPI: 볼 수 있는 창고가 없으면 모두 0이고 이력을 조회하지 않는다")
    void summary_noVisibleWarehouse() {
        StockSummaryResponse summary = service.getSummary(List.of(HQ_WH), BRANCH);

        assertThat(summary).isEqualTo(new StockSummaryResponse(0, 0, 0, 0));
        verifyNoInteractions(stockRepository, movementRepository);
    }
}
