package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.dto.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.StockAvailabilityResponse;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.stock.service.StockQueryService;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockQueryServiceTest {

    static final String WH = "WH-HQ-001";

    @Mock
    WarehouseRepository warehouseRepository;

    @Mock
    StockRepository stockRepository;

    @InjectMocks
    StockQueryService service;

    private void givenActiveWarehouse() {
        when(warehouseRepository.findByCode(WH)).thenReturn(Optional.of(
                Warehouse.of(WH, "서울 창고", WarehouseType.HQ, "서울", null, true)));
    }

    private StockAvailabilityRequest request(String... skus) {
        return new StockAvailabilityRequest(WH, List.of(skus));
    }

    @Test
    @DisplayName("재고가 있는 SKU는 현재고·예약·가용을 반환한다 (가용 = 현재고 - 예약)")
    void availability_existingStock() {
        givenActiveWarehouse();
        when(stockRepository.findByWarehouseCodeAndSkuIn(eq(WH), any()))
                .thenReturn(List.of(Stock.of("ENG-OIL-5W30-1L", WH, 245, 5, null)));

        StockAvailabilityResponse response = service.getAvailability(request("ENG-OIL-5W30-1L"));

        assertThat(response.warehouseCode()).isEqualTo(WH);
        assertThat(response.stocks()).singleElement().satisfies(item -> {
            assertThat(item.sku()).isEqualTo("ENG-OIL-5W30-1L");
            assertThat(item.currentQuantity()).isEqualTo(245);
            assertThat(item.reservedQuantity()).isEqualTo(5);
            assertThat(item.availableQuantity()).isEqualTo(240);
        });
    }

    @Test
    @DisplayName("재고 행이 없는 SKU는 0으로 응답한다 (404 아님)")
    void availability_missingStockIsZero() {
        givenActiveWarehouse();
        when(stockRepository.findByWarehouseCodeAndSkuIn(eq(WH), any())).thenReturn(List.of());

        StockAvailabilityResponse response = service.getAvailability(request("NEW-SKU"));

        assertThat(response.stocks()).singleElement().satisfies(item -> {
            assertThat(item.sku()).isEqualTo("NEW-SKU");
            assertThat(item.currentQuantity()).isZero();
            assertThat(item.reservedQuantity()).isZero();
            assertThat(item.availableQuantity()).isZero();
        });
    }

    @Test
    @DisplayName("응답은 요청한 SKU 순서를 유지하고, 있는 SKU와 없는 SKU가 섞여도 모두 포함한다")
    void availability_keepsRequestOrder() {
        givenActiveWarehouse();
        // 조회 결과는 요청과 다른 순서로 돌아와도 응답은 요청 순서를 따른다
        when(stockRepository.findByWarehouseCodeAndSkuIn(eq(WH), any()))
                .thenReturn(List.of(
                        Stock.of("C-SKU", WH, 30, 0, null),
                        Stock.of("A-SKU", WH, 10, 0, null)));

        StockAvailabilityResponse response = service.getAvailability(request("A-SKU", "B-SKU", "C-SKU"));

        assertThat(response.stocks()).extracting(StockAvailabilityResponse.Item::sku)
                .containsExactly("A-SKU", "B-SKU", "C-SKU");
        assertThat(response.stocks()).extracting(StockAvailabilityResponse.Item::availableQuantity)
                .containsExactly(10, 0, 30);
    }

    @Test
    @DisplayName("중복 SKU는 한 번만 응답하고 조회에도 한 번만 넘긴다")
    void availability_deduplicatesSkus() {
        givenActiveWarehouse();
        when(stockRepository.findByWarehouseCodeAndSkuIn(eq(WH), any()))
                .thenReturn(List.of(Stock.of("A-SKU", WH, 10, 0, null)));

        StockAvailabilityResponse response = service.getAvailability(request("A-SKU", "A-SKU"));

        assertThat(response.stocks()).hasSize(1);
        verify(stockRepository).findByWarehouseCodeAndSkuIn(eq(WH),
                org.mockito.ArgumentMatchers.<Collection<String>>argThat(
                        skus -> skus.size() == 1 && skus.contains("A-SKU")));
    }

    @Test
    @DisplayName("없는 창고면 WAREHOUSE_NOT_FOUND, 재고는 조회하지 않는다")
    void availability_warehouseNotFound() {
        when(warehouseRepository.findByCode(WH)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAvailability(request("A-SKU")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.WAREHOUSE_NOT_FOUND));

        verify(stockRepository, never()).findByWarehouseCodeAndSkuIn(any(), any());
    }

    @Test
    @DisplayName("비활성 창고면 INACTIVE_WAREHOUSE, 재고는 조회하지 않는다")
    void availability_inactiveWarehouse() {
        when(warehouseRepository.findByCode(WH)).thenReturn(Optional.of(
                Warehouse.of(WH, "서울 창고", WarehouseType.HQ, "서울", null, false)));

        assertThatThrownBy(() -> service.getAvailability(request("A-SKU")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INACTIVE_WAREHOUSE));

        verify(stockRepository, never()).findByWarehouseCodeAndSkuIn(any(), any());
    }
}