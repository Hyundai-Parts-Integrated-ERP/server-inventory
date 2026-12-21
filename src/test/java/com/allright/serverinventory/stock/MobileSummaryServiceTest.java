package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.sales.client.SalesClient;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.response.MobileSummaryResponse;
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
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// StockQueryService.getMobileSummary 확인 (DB 불필요, 저장소와 클라이언트는 mock)
@ExtendWith(MockitoExtension.class)
class MobileSummaryServiceTest {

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
    @Mock
    SalesClient salesClient;

    // NO-ITEM 말고는 모두 부품 기본 안전재고 10, 이름은 "{sku} 이름"
    final ItemClient itemClient = skus -> skus.stream()
            .filter(sku -> !sku.equals("NO-ITEM"))
            .map(sku -> new ItemInfo(sku, sku + " 이름", "분류", "EA", 10, true))
            .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));

    StockQueryService service;

    @BeforeEach
    void setUp() {
        service = new StockQueryService(warehouseRepository, stockRepository, itemClient,
                movementRepository, salesClient, Clock.systemUTC());
        lenient().when(warehouseRepository.findAll()).thenReturn(List.of(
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

    private StockMovement movement(String sku, int quantity, String at) {
        return StockMovement.ofCommand("c-" + sku, sku, null, BR_WH, MovementType.OUTBOUND, quantity, 10,
                SourceType.SALES_ORDER, "SO-1", "BR001", OffsetDateTime.parse(at));
    }

    @Test
    @DisplayName("소속 유형이 지점이 아니면 403(FORBIDDEN)이다")
    void notBranchTenancy_forbidden() {
        assertThatThrownBy(() -> service.getMobileSummary(HQ))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));

        verifyNoInteractions(stockRepository, movementRepository, salesClient);
    }

    @Test
    @DisplayName("안전재고 미만 SKU는 자기 지점 창고 기준으로 세고 재고 없음은 제외한다")
    void lowStockSkuCount_branchOnly_excludesOut() {
        givenStocks(
                stock("A-SKU", BR_WH, 5),   // 부족
                stock("B-SKU", BR_WH, 0),   // 없음
                stock("C-SKU", BR_WH, 50)); // 정상

        MobileSummaryResponse response = service.getMobileSummary(BRANCH);

        assertThat(response.lowStockSkuCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 지점과 본사 창고의 재고는 집계하지 않는다")
    void lowStockSkuCount_ignoresOtherWarehouses() {
        givenStocks(
                stock("A-SKU", BR_WH, 5),
                stock("B-SKU", BR_WH2, 5),
                stock("C-SKU", HQ_WH, 5));

        MobileSummaryResponse response = service.getMobileSummary(BRANCH);

        assertThat(response.lowStockSkuCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("최근 이동은 최신순 5건이고 부품 이름이 채워진다")
    void recentMovements_top5_withItemName() {
        when(movementRepository.findTop5ByWarehouseCodeInOrderByOccurredAtDescIdDesc(Set.of(BR_WH)))
                .thenReturn(List.of(
                        movement("A-SKU", -4, "2026-12-05T10:00:00+09:00"),
                        movement("B-SKU", 10, "2026-12-04T10:00:00+09:00")));

        MobileSummaryResponse response = service.getMobileSummary(BRANCH);

        assertThat(response.recentMovements())
                .extracting(MobileSummaryResponse.RecentMovement::sku,
                        MobileSummaryResponse.RecentMovement::itemName,
                        MobileSummaryResponse.RecentMovement::quantity)
                .containsExactly(
                        tuple("A-SKU", "A-SKU 이름", -4),
                        tuple("B-SKU", "B-SKU 이름", 10));
    }

    @Test
    @DisplayName("Item 서비스에 없는 SKU의 이동은 itemName이 null이다")
    void recentMovements_unknownItem_nullName() {
        when(movementRepository.findTop5ByWarehouseCodeInOrderByOccurredAtDescIdDesc(Set.of(BR_WH)))
                .thenReturn(List.of(movement("NO-ITEM", -1, "2026-12-05T10:00:00+09:00")));

        MobileSummaryResponse response = service.getMobileSummary(BRANCH);

        assertThat(response.recentMovements()).hasSize(1);
        assertThat(response.recentMovements().get(0).sku()).isEqualTo("NO-ITEM");
        assertThat(response.recentMovements().get(0).itemName()).isNull();
    }

    @Test
    @DisplayName("보이는 창고가 없으면 이동 이력을 조회하지 않고 빈 목록을 반환한다")
    void noVisibleWarehouse_emptyResult() {
        Tenancy unknownBranch = new Tenancy("BRANCH", "WH-BR-999");

        MobileSummaryResponse response = service.getMobileSummary(unknownBranch);

        assertThat(response.lowStockSkuCount()).isZero();
        assertThat(response.recentMovements()).isEmpty();
        verifyNoInteractions(stockRepository, movementRepository);
    }

    @Test
    @DisplayName("Sales 호출이 성공하면 입고 대기 건수를 담고 unavailableServices는 비어 있다")
    void sales_success() {
        when(salesClient.countAwaitingReceipt(BR_WH)).thenReturn(3);

        MobileSummaryResponse response = service.getMobileSummary(BRANCH);

        assertThat(response.awaitingReceiptCount()).isEqualTo(3);
        assertThat(response.unavailableServices()).isEmpty();
    }

    @Test
    @DisplayName("Sales 호출이 예외를 던지면 awaitingReceiptCount는 null이고 SALES를 담아 정상 응답한다")
    void sales_failure_degrades() {
        when(salesClient.countAwaitingReceipt(BR_WH)).thenThrow(new IllegalStateException("Sales 장애"));
        givenStocks(stock("A-SKU", BR_WH, 5));

        MobileSummaryResponse response = service.getMobileSummary(BRANCH);

        assertThat(response.awaitingReceiptCount()).isNull();
        assertThat(response.unavailableServices()).containsExactly("SALES");
        // 다른 값은 Sales 장애와 무관하게 채워진다
        assertThat(response.lowStockSkuCount()).isEqualTo(1);
    }
}
