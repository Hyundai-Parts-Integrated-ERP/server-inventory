package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.response.StockItemDetailResponse;
import com.allright.serverinventory.stock.exception.StockErrorCode;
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
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockItemDetailServiceTest {

    static final String SKU = "ENG-OIL-5W30-1L";
    static final String HQ_WH = "WH-HQ-001";
    static final String BR_WH = "WH-BR-001";
    static final String BR_WH2 = "WH-BR-002";
    static final Set<String> ALL = Set.of(HQ_WH, BR_WH, BR_WH2);
    static final Tenancy HQ = new Tenancy("HQ", "HQ");
    static final Tenancy BRANCH = new Tenancy("BRANCH", BR_WH);

    @Mock
    WarehouseRepository warehouseRepository;
    @Mock
    StockRepository stockRepository;
    @Mock
    StockMovementRepository movementRepository;

    // 부품 하나만 존재하며 기본 안전재고는 50
    final ItemClient itemClient = skus -> skus.contains(SKU)
            ? Map.of(SKU, new ItemInfo(SKU, "엔진오일 5W-30 1L", "엔진/오일", "EA", 50, true))
            : Map.of();

    StockQueryService service;

    @BeforeEach
    void setUp() {
        service = new StockQueryService(warehouseRepository, stockRepository, itemClient,
                movementRepository, branchCode -> 0, Clock.systemUTC());
    }

    private void givenWarehouses() {
        when(warehouseRepository.findAll()).thenReturn(List.of(
                Warehouse.of(HQ_WH, "서울 창고", WarehouseType.HQ, "서울", null, true),
                Warehouse.of(BR_WH, "서울 강남지점", WarehouseType.BRANCH, "서울", HQ_WH, true),
                Warehouse.of(BR_WH2, "서울 서초지점", WarehouseType.BRANCH, "서울", HQ_WH, true)));
    }

    private void givenStocks(Set<String> codes, Stock... stocks) {
        when(stockRepository.findBySkuAndWarehouseCodeInOrderByWarehouseCodeAsc(SKU, codes))
                .thenReturn(List.of(stocks));
    }

    private void givenMovements(Set<String> codes, StockMovement... movements) {
        when(movementRepository.findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(SKU, codes))
                .thenReturn(List.of(movements));
    }

    @Test
    @DisplayName("부품 정보, 창고별 재고, 최근 이동을 함께 반환한다")
    void returnsItemStocksAndMovements() {
        givenWarehouses();
        givenStocks(ALL, Stock.of(SKU, HQ_WH, 245, 5, null));
        OffsetDateTime at = OffsetDateTime.parse("2026-12-04T10:00:00+09:00");
        givenMovements(ALL, StockMovement.ofCommand("c-1", SKU, null, HQ_WH, MovementType.OUTBOUND, -30, 245,
                SourceType.SALES_ORDER, "SO-1", "HQ002", at));

        StockItemDetailResponse response = service.getItemDetail(SKU, null, HQ);

        assertThat(response.itemName()).isEqualTo("엔진오일 5W-30 1L");
        assertThat(response.category()).isEqualTo("엔진/오일");
        assertThat(response.unit()).isEqualTo("EA");
        assertThat(response.warehouses()).singleElement().satisfies(w -> {
            assertThat(w.warehouseName()).isEqualTo("서울 창고");
            assertThat(w.currentQuantity()).isEqualTo(245);
            assertThat(w.availableQuantity()).isEqualTo(240);
            assertThat(w.safetyStock()).isEqualTo(50);
        });
        assertThat(response.recentMovements()).singleElement().satisfies(m -> {
            assertThat(m.type()).isEqualTo(MovementType.OUTBOUND);
            assertThat(m.quantity()).isEqualTo(-30);
            assertThat(m.occurredAt()).isEqualTo(at);
            assertThat(m.performedBy()).isEqualTo("HQ002");
            assertThat(m.performedByName()).isNull();
        });
    }

    @Test
    @DisplayName("창고별 안전재고 설정이 부품 기본값보다 우선한다")
    void safetyStockOverride() {
        givenWarehouses();
        givenStocks(ALL, Stock.of(SKU, HQ_WH, 100, 0, 30));
        givenMovements(ALL);

        assertThat(service.getItemDetail(SKU, null, HQ).warehouses())
                .singleElement().satisfies(w -> assertThat(w.safetyStock()).isEqualTo(30));
    }

    @Test
    @DisplayName("없는 부품이면 ITEM_NOT_FOUND이고 아무것도 조회하지 않는다")
    void itemNotFound() {
        assertThatThrownBy(() -> service.getItemDetail("NO-SUCH", null, HQ))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.ITEM_NOT_FOUND));

        verifyNoInteractions(warehouseRepository, stockRepository, movementRepository);
    }

    @Test
    @DisplayName("지점은 자기 지점의 재고와 이동만 조회한다")
    void branch_ownOnly() {
        givenWarehouses();
        givenStocks(Set.of(BR_WH), Stock.of(SKU, BR_WH, 5, 0, null));
        givenMovements(Set.of(BR_WH));

        assertThat(service.getItemDetail(SKU, null, BRANCH).warehouses())
                .extracting(StockItemDetailResponse.WarehouseStock::warehouseCode).containsExactly(BR_WH);
        verify(movementRepository).findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(SKU, Set.of(BR_WH));
    }

    @Test
    @DisplayName("warehouseCode 필터는 재고와 최근 이동 모두에 적용한다")
    void warehouseFilter() {
        givenWarehouses();
        givenStocks(Set.of(HQ_WH));
        givenMovements(Set.of(HQ_WH));

        service.getItemDetail(SKU, HQ_WH, HQ);

        verify(stockRepository).findBySkuAndWarehouseCodeInOrderByWarehouseCodeAsc(SKU, Set.of(HQ_WH));
        verify(movementRepository).findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(SKU, Set.of(HQ_WH));
    }

    @Test
    @DisplayName("빈 warehouseCode는 필터가 없는 것으로 처리한다")
    void blankWarehouseCode() {
        givenWarehouses();
        givenStocks(ALL);
        givenMovements(ALL);

        service.getItemDetail(SKU, " ", HQ);

        verify(stockRepository).findBySkuAndWarehouseCodeInOrderByWarehouseCodeAsc(SKU, ALL);
    }

    @Test
    @DisplayName("지점이 소속 밖 창고를 요청하면 빈 목록이고 재고와 이력을 조회하지 않는다")
    void branch_requestsOtherWarehouse() {
        givenWarehouses();

        StockItemDetailResponse response = service.getItemDetail(SKU, HQ_WH, BRANCH);

        assertThat(response.itemName()).isEqualTo("엔진오일 5W-30 1L");
        assertThat(response.warehouses()).isEmpty();
        assertThat(response.recentMovements()).isEmpty();
        verifyNoInteractions(stockRepository, movementRepository);
    }

    @Test
    @DisplayName("지점의 소속 코드가 본사 창고여도 본사 재고와 이력은 보이지 않는다")
    void branchWithHqCode() {
        givenWarehouses();

        StockItemDetailResponse response = service.getItemDetail(SKU, null, new Tenancy("BRANCH", HQ_WH));

        assertThat(response.warehouses()).isEmpty();
        assertThat(response.recentMovements()).isEmpty();
        verifyNoInteractions(stockRepository, movementRepository);
    }
}
