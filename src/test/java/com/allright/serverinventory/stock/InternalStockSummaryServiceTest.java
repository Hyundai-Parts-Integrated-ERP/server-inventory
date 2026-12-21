package com.allright.serverinventory.stock;

import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.Stock;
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
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// StockQueryService.getInternalSummary 확인 (DB 불필요, 저장소와 클라이언트는 mock)
@ExtendWith(MockitoExtension.class)
class InternalStockSummaryServiceTest {

    static final String HQ_WH = "WH-HQ-001";
    static final String BR_WH = "WH-BR-001";
    static final String BR_WH2 = "WH-BR-002";

    @Mock
    WarehouseRepository warehouseRepository;
    @Mock
    StockRepository stockRepository;
    @Mock
    StockMovementRepository movementRepository;

    // 모든 부품의 기본 안전재고는 10
    final ItemClient itemClient = skus -> skus.stream()
            .map(sku -> new ItemInfo(sku, sku + " 이름", "분류", "EA", 10, true))
            .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));

    StockQueryService service;

    @BeforeEach
    void setUp() {
        service = new StockQueryService(warehouseRepository, stockRepository, itemClient,
                movementRepository, branchCode -> 0, Clock.systemUTC());
        when(warehouseRepository.findAll()).thenReturn(List.of(
                Warehouse.of(HQ_WH, "서울 창고", WarehouseType.HQ, "서울", null, true),
                Warehouse.of(BR_WH, "서울 강남지점", WarehouseType.BRANCH, "서울", HQ_WH, true),
                Warehouse.of(BR_WH2, "서울 서초지점", WarehouseType.BRANCH, "서울", HQ_WH, true)));
    }

    // 창고 3곳에 상태가 다른 재고를 넣고, 요청한 창고의 재고만 돌려줌 (안전재고 10 기준)
    private void givenStocks() {
        List<Stock> stocks = List.of(
                Stock.of("A-SKU", HQ_WH, 5, 0, null),    // 부족(LOW)
                Stock.of("B-SKU", BR_WH, 0, 0, null),    // 없음(OUT)
                Stock.of("C-SKU", BR_WH, 50, 0, null),   // 정상
                Stock.of("D-SKU", BR_WH2, 5, 0, null));  // 부족(LOW)
        when(stockRepository.findByWarehouseCodeIn(any())).thenAnswer(invocation -> {
            Collection<String> codes = invocation.getArgument(0);
            return stocks.stream().filter(s -> codes.contains(s.getWarehouseCode())).toList();
        });
    }

    // 넘어온 창고 목록이 정확히 codes일 때만 조정 건수를 돌려줌
    private void givenAdjustments(Set<String> codes, long count) {
        when(movementRepository.countByTypeAndWarehouseCodeInAndOccurredAtGreaterThanEqual(
                eq(MovementType.ADJUST), eq(codes), any())).thenReturn(count);
    }

    @Test
    @DisplayName("branchCode가 없으면 전체 창고를 집계한다")
    void summarizesAllWarehousesWhenBranchCodeIsNull() {
        givenStocks();
        givenAdjustments(Set.of(HQ_WH, BR_WH, BR_WH2), 3);

        StockSummaryResponse response = service.getInternalSummary(null);

        assertThat(response).isEqualTo(new StockSummaryResponse(4, 2, 1, 3));
    }

    @Test
    @DisplayName("branchCode를 보내면 해당 지점 창고만 집계한다")
    void summarizesOnlyGivenBranchWarehouse() {
        givenStocks();
        givenAdjustments(Set.of(BR_WH), 1);

        StockSummaryResponse response = service.getInternalSummary(BR_WH);

        assertThat(response).isEqualTo(new StockSummaryResponse(2, 0, 1, 1));
    }

    @Test
    @DisplayName("본사 창고 코드를 보내면 모든 값이 0이다")
    void returnsZeroForHqWarehouseCode() {
        StockSummaryResponse response = service.getInternalSummary(HQ_WH);

        assertThat(response).isEqualTo(new StockSummaryResponse(0, 0, 0, 0));
        verifyNoInteractions(stockRepository, movementRepository);
    }

    @Test
    @DisplayName("없는 창고 코드를 보내면 모든 값이 0이다")
    void returnsZeroForUnknownCode() {
        StockSummaryResponse response = service.getInternalSummary("WH-BR-999");

        assertThat(response).isEqualTo(new StockSummaryResponse(0, 0, 0, 0));
        verifyNoInteractions(stockRepository, movementRepository);
    }
}
