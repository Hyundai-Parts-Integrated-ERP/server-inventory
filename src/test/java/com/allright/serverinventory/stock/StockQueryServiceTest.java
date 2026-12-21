package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.dto.request.StockAvailabilityRequest;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.response.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.response.StockResponse;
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
import java.util.Map;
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

    @Mock
    ItemClient itemClient;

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

    // ---------- 단건 조회 ----------

    static final String SKU = "ENG-OIL-5W30-1L";
    static final Tenancy HQ = Tenancy.of("HQ", "HQ");

    private void givenItem(int safetyStock) {
        when(itemClient.lookup(List.of(SKU))).thenReturn(Map.of(SKU,
                new ItemInfo(SKU, "엔진오일 5W-30 1L", "엔진/오일", "EA", safetyStock, true)));
    }

    private void givenStock(Stock stock) {
        when(stockRepository.findBySkuAndWarehouseCode(SKU, WH)).thenReturn(Optional.ofNullable(stock));
    }

    @Test
    @DisplayName("단건: 부품·창고 정보와 수량, 상태를 함께 반환한다")
    void getStock_success() {
        givenActiveWarehouse();
        givenItem(50);
        givenStock(Stock.of(SKU, WH, 245, 5, null));

        StockResponse response = service.getStock(SKU, WH, HQ);

        assertThat(response.itemName()).isEqualTo("엔진오일 5W-30 1L");
        assertThat(response.unit()).isEqualTo("EA");
        assertThat(response.warehouseName()).isEqualTo("서울 창고");
        assertThat(response.currentQuantity()).isEqualTo(245);
        assertThat(response.availableQuantity()).isEqualTo(240);
        assertThat(response.safetyStock()).isEqualTo(50);
        assertThat(response.safetyStockOverride()).isNull();
        assertThat(response.status()).isEqualTo(StockStatus.NORMAL);
    }

    @Test
    @DisplayName("단건: 창고별 안전재고 설정이 부품 기본값보다 우선한다")
    void getStock_overrideSafetyStockFirst() {
        givenActiveWarehouse();
        givenItem(10);
        givenStock(Stock.of(SKU, WH, 20, 0, 30));

        StockResponse response = service.getStock(SKU, WH, HQ);

        assertThat(response.safetyStock()).isEqualTo(30);
        assertThat(response.status()).isEqualTo(StockStatus.LOW);
    }

    @Test
    @DisplayName("단건: 재고 행이 없으면 수량 0, version 0, OUT으로 반환한다")
    void getStock_noStockRow() {
        givenActiveWarehouse();
        givenItem(50);
        givenStock(null);

        StockResponse response = service.getStock(SKU, WH, HQ);

        assertThat(response.currentQuantity()).isZero();
        assertThat(response.availableQuantity()).isZero();
        assertThat(response.version()).isZero();
        assertThat(response.lastMovedAt()).isNull();
        assertThat(response.status()).isEqualTo(StockStatus.OUT);
    }

    @Test
    @DisplayName("단건: 재고 행도 부품도 없으면 ITEM_NOT_FOUND이다")
    void getStock_itemNotFound() {
        givenActiveWarehouse();
        when(itemClient.lookup(List.of(SKU))).thenReturn(Map.of());
        givenStock(null);

        assertThatThrownBy(() -> service.getStock(SKU, WH, HQ))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.ITEM_NOT_FOUND));
    }

    @Test
    @DisplayName("단건: 재고 행이 있으면 부품 정보가 없어도 재고를 반환한다")
    void getStock_withoutItemInfo() {
        givenActiveWarehouse();
        when(itemClient.lookup(List.of(SKU))).thenReturn(Map.of());
        givenStock(Stock.of(SKU, WH, 7, 0, null));

        StockResponse response = service.getStock(SKU, WH, HQ);

        assertThat(response.itemName()).isNull();
        assertThat(response.itemActive()).isNull();
        assertThat(response.safetyStock()).isNull();
        assertThat(response.status()).isEqualTo(StockStatus.NORMAL);
    }

    @Test
    @DisplayName("단건: 비활성 창고의 재고도 조회할 수 있다")
    void getStock_inactiveWarehouse() {
        when(warehouseRepository.findByCode(WH)).thenReturn(Optional.of(
                Warehouse.of(WH, "서울 창고", WarehouseType.HQ, "서울", null, false)));
        givenItem(50);
        givenStock(Stock.of(SKU, WH, 100, 0, null));

        assertThat(service.getStock(SKU, WH, HQ).currentQuantity()).isEqualTo(100);
    }

    @Test
    @DisplayName("단건: 지점 사용자는 자기 지점 창고를 조회할 수 있다")
    void getStock_ownBranch() {
        String branch = "WH-BR-001";
        when(warehouseRepository.findByCode(branch)).thenReturn(Optional.of(
                Warehouse.of(branch, "서울 강남지점", WarehouseType.BRANCH, "서울", WH, true)));
        givenItem(50);
        when(stockRepository.findBySkuAndWarehouseCode(SKU, branch))
                .thenReturn(Optional.of(Stock.of(SKU, branch, 100, 0, null)));

        StockResponse response = service.getStock(SKU, branch, Tenancy.of("BRANCH", branch));

        assertThat(response.warehouseCode()).isEqualTo(branch);
        assertThat(response.currentQuantity()).isEqualTo(100);
    }

    @Test
    @DisplayName("단건: 지점 사용자는 소속 코드가 일치해도 본사 창고면 WAREHOUSE_NOT_FOUND이다")
    void getStock_branchWithHqWarehouseCode() {
        givenActiveWarehouse();

        assertThatThrownBy(() -> service.getStock(SKU, WH, Tenancy.of("BRANCH", WH)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.WAREHOUSE_NOT_FOUND));

        verifyNoInteractions(stockRepository, itemClient);
    }

    @Test
    @DisplayName("단건: 지점 사용자가 다른 창고를 조회하면 WAREHOUSE_NOT_FOUND이고 아무것도 조회하지 않는다")
    void getStock_otherBranch() {
        assertThatThrownBy(() -> service.getStock(SKU, WH, Tenancy.of("BRANCH", "WH-BR-001")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.WAREHOUSE_NOT_FOUND));

        verifyNoInteractions(warehouseRepository, stockRepository, itemClient);
    }
}
