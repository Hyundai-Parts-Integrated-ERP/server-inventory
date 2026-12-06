package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.dto.StockResponse;
import com.allright.serverinventory.stock.dto.StockThresholdRequest;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 DB가 필요한 통합 테스트. 테스트마다 고유 창고를 만들고 끝나면 지운다
@SpringBootTest
class StockThresholdTest {

    static final String SKU = "ENG-OIL-5W30-1L"; // 시드 기본 안전재고 50

    @Autowired
    StockCommandService service;
    @Autowired
    StockRepository stockRepository;
    @Autowired
    WarehouseRepository warehouseRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    JsonMapper mapper = JsonMapper.builder().build();
    List<String> warehouses = new ArrayList<>();
    String wh;

    @BeforeEach
    void setUp() {
        wh = newWarehouse(true);
    }

    @AfterEach
    void cleanUp() {
        for (String code : warehouses) {
            jdbcTemplate.update("DELETE FROM stocks WHERE warehouse_code = ?", code);
            warehouseRepository.findByCode(code).ifPresent(warehouseRepository::delete);
        }
    }

    private String newWarehouse(boolean active) {
        String code = StockTestSupport.newWarehouse(warehouseRepository, active).getCode();
        warehouses.add(code);
        return code;
    }

    private StockThresholdRequest body(String json) {
        return mapper.readValue(json, StockThresholdRequest.class);
    }

    private StockResponse update(String json) {
        return service.updateThresholds(SKU, wh, body(json));
    }

    private void assertFails(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("두 필드를 모두 생략하면 400 VALIDATION_ERROR")
    void rejectsEmptyBody() {
        assertFails(() -> update("{}"), CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    @DisplayName("안전재고만 보내면 안전재고만 바뀌고 과잉 기준은 유지됨")
    void updatesOnlyProvidedField() {
        update("{\"safetyStockOverride\":80,\"excessThreshold\":300}");

        StockResponse response = update("{\"safetyStockOverride\":90}");

        assertThat(response.safetyStockOverride()).isEqualTo(90);
        assertThat(response.excessThreshold()).isEqualTo(300);
    }

    @Test
    @DisplayName("null을 보낸 필드는 설정이 해제됨")
    void nullClearsThreshold() {
        update("{\"safetyStockOverride\":80,\"excessThreshold\":300}");

        StockResponse response = update("{\"safetyStockOverride\":null}");

        assertThat(response.safetyStockOverride()).isNull();
        assertThat(response.safetyStock()).isEqualTo(50); // 부품 기본값으로 돌아감
        assertThat(response.excessThreshold()).isEqualTo(300);
    }

    @Test
    @DisplayName("과잉 기준이 유효 안전재고(override)보다 작으면 400")
    void rejectsExcessBelowOverride() {
        assertThatThrownBy(() -> update("{\"safetyStockOverride\":80,\"excessThreshold\":70}"))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
                    assertThat(e.getErrors().get(0).field()).isEqualTo("excessThreshold");
                });
    }

    @Test
    @DisplayName("override가 없으면 부품 기본 안전재고와 비교함")
    void comparesWithItemDefaultSafetyStock() {
        assertFails(() -> update("{\"excessThreshold\":40}"), CommonErrorCode.VALIDATION_ERROR);

        assertThat(update("{\"excessThreshold\":50}").excessThreshold()).isEqualTo(50); // 같으면 허용
    }

    @Test
    @DisplayName("안전재고만 올려 기존 과잉 기준보다 커지면 400")
    void rejectsOverrideAboveExistingExcess() {
        update("{\"excessThreshold\":100}");

        assertFails(() -> update("{\"safetyStockOverride\":150}"), CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    @DisplayName("재고 행이 없으면 수량 0 행을 만들어 기준을 저장함")
    void createsEmptyRowWhenAbsent() {
        StockResponse response = update("{\"safetyStockOverride\":80}");

        assertThat(response.currentQuantity()).isZero();
        assertThat(response.reservedQuantity()).isZero();
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, wh))
                .get().satisfies(s -> assertThat(s.getSafetyStockOverride()).isEqualTo(80));
    }

    @Test
    @DisplayName("검증에 실패하면 새로 만든 재고 행도 남지 않음")
    void rollsBackCreatedRowOnFailure() {
        assertFails(() -> update("{\"excessThreshold\":10}"), CommonErrorCode.VALIDATION_ERROR);

        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, wh)).isEmpty();
    }

    @Test
    @DisplayName("값이 바뀌면 응답의 version이 1 증가함")
    void increasesVersionOnChange() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0); // version 0

        StockResponse first = update("{\"safetyStockOverride\":80}");
        StockResponse second = update("{\"safetyStockOverride\":90}");

        assertThat(first.version()).isEqualTo(1);
        assertThat(second.version()).isEqualTo(2);
    }

    @Test
    @DisplayName("비활성 창고도 기준을 설정할 수 있음")
    void allowsInactiveWarehouse() {
        wh = newWarehouse(false);

        assertThat(update("{\"safetyStockOverride\":80}").safetyStockOverride()).isEqualTo(80);
    }

    @Test
    @DisplayName("없는 창고는 404 WAREHOUSE_NOT_FOUND")
    void warehouseNotFound() {
        assertFails(() -> service.updateThresholds(SKU, "WH-NONE-999", body("{\"safetyStockOverride\":80}")),
                StockErrorCode.WAREHOUSE_NOT_FOUND);
    }

    @Test
    @DisplayName("없는 부품은 404 ITEM_NOT_FOUND이고 재고 행을 만들지 않음")
    void itemNotFound() {
        assertFails(() -> service.updateThresholds("NO-SUCH-SKU", wh, body("{\"safetyStockOverride\":80}")),
                StockErrorCode.ITEM_NOT_FOUND);

        assertThat(stockRepository.findBySkuAndWarehouseCode("NO-SUCH-SKU", wh)).isEmpty();
    }

    @Test
    @DisplayName("같은 재고 행을 동시에 수정해도 마지막 값이 일관되게 저장됨")
    void concurrentUpdatesAreSerialized() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            // 행이 없는 상태에서 서로 다른 필드를 동시에 저장함. 잠금이 없으면 한쪽 값이 덮어써짐
            Future<?> a = executor.submit(() -> {
                await(start);
                update("{\"safetyStockOverride\":80}");
            });
            Future<?> b = executor.submit(() -> {
                await(start);
                update("{\"excessThreshold\":300}");
            });
            start.countDown();
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        Stock stock = stockRepository.findBySkuAndWarehouseCode(SKU, wh).orElseThrow();
        assertThat(stock.getSafetyStockOverride()).isEqualTo(80);
        assertThat(stock.getExcessThreshold()).isEqualTo(300);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
