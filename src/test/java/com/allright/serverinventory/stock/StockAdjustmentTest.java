package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import com.allright.serverinventory.notification.client.NotificationClient;
import com.allright.serverinventory.notification.client.NotificationRequest;
import com.allright.serverinventory.stock.domain.AdjustmentReason;
import com.allright.serverinventory.stock.domain.AdjustmentType;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.dto.request.StockAdjustmentRequest;
import com.allright.serverinventory.stock.dto.response.StockAdjustmentResponse;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.support.SeedItemClientConfig;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

// 실제 DB가 필요한 통합 테스트. 테스트마다 고유 창고를 만들고 끝나면 지운다
@SpringBootTest
@Import(SeedItemClientConfig.class)
class StockAdjustmentTest {

    // 커밋 뒤 별도 스레드에서 보내는 알림을 실제 서버 없이 확인
    @MockitoBean
    NotificationClient notificationClient;

    static final String SKU = "ENG-OIL-5W30-1L"; // 시드 기본 안전재고 50
    static final String INACTIVE_SKU = "ENG-OIL-15W40-4L"; // 시드에서 active=false
    static final String EMPLOYEE = "HQ001";

    @Autowired
    StockCommandService service;
    @Autowired
    StockRepository stockRepository;
    @Autowired
    WarehouseRepository warehouseRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    List<String> warehouses = new ArrayList<>();
    List<String> commandIds = new CopyOnWriteArrayList<>(); // 동시성 테스트에서 여러 스레드가 추가함
    String wh;

    @BeforeEach
    void setUp() {
        wh = newWarehouse(true);
    }

    @AfterEach
    void cleanUp() {
        for (String commandId : commandIds) {
            jdbcTemplate.update("DELETE FROM stock_commands WHERE command_id = ?", commandId);
        }
        for (String code : warehouses) {
            jdbcTemplate.update("DELETE FROM stock_movements WHERE warehouse_code = ?", code);
            jdbcTemplate.update("DELETE FROM stocks WHERE warehouse_code = ?", code);
            warehouseRepository.findByCode(code).ifPresent(warehouseRepository::delete);
        }
    }

    private String newWarehouse(boolean active) {
        String code = StockTestSupport.newWarehouse(warehouseRepository, active).getCode();
        warehouses.add(code);
        return code;
    }

    private String newKey() {
        String key = UUID.randomUUID().toString();
        commandIds.add("ADJUSTMENT:" + key);
        return key;
    }

    private StockAdjustmentRequest body(AdjustmentType type, int quantity) {
        return body(SKU, type, quantity, null);
    }

    private StockAdjustmentRequest body(String sku, AdjustmentType type, int quantity, Long expectedVersion) {
        return new StockAdjustmentRequest(sku, wh, type, quantity, AdjustmentReason.PHYSICAL_COUNT, "테스트 조정", expectedVersion);
    }

    private StockAdjustmentResponse adjust(AdjustmentType type, int quantity) {
        return service.adjust(newKey(), EMPLOYEE, body(type, quantity));
    }

    private long movementCount() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE warehouse_code = ?", Long.class, wh);
        return count == null ? 0 : count;
    }

    private long sequenceOf(String sourceNo) {
        return Long.parseLong(sourceNo.substring(sourceNo.lastIndexOf('-') + 1));
    }

    private int currentQuantity() {
        return stockRepository.findBySkuAndWarehouseCode(SKU, wh).orElseThrow().getCurrentQuantity();
    }

    private void assertFails(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("조정으로 안전재고 미만이 되면 커밋 뒤 STOCK_LOW 알림을 보낸다")
    void decreaseBelowSafetyStock_publishesStockLow() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 60, 0);

        StockAdjustmentResponse response = adjust(AdjustmentType.DECREASE, 20);

        ArgumentCaptor<NotificationRequest> request = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationClient, timeout(3000)).publish(request.capture(), eq(EMPLOYEE), anyString());
        assertThat(request.getValue().type()).isEqualTo("STOCK_LOW");
        assertThat(request.getValue().sourceNo()).isEqualTo(SKU);
        assertThat(request.getValue().body()).isEqualTo("엔진오일 5W-30 1L\n현재 40 EA · 안전재고 50 EA");
        assertThat(request.getValue().recipients())
                .isEqualTo(new NotificationRequest.Recipients(List.of("HQ_MANAGER", "HQ_STAFF"), "HQ"));
        assertThat(request.getValue().eventId())
                .isEqualTo("inventory:stock-low:%s:%s:%d".formatted(wh, SKU, response.movement().id()));
    }

    @Test
    @DisplayName("실패해서 롤백된 조정은 알림을 보내지 않는다")
    void rolledBackAdjustment_doesNotPublish() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 60, 0);

        assertFails(() -> adjust(AdjustmentType.DECREASE, 61), StockErrorCode.NEGATIVE_STOCK);

        verify(notificationClient, after(500).never()).publish(any(), any(), any());
    }

    @Test
    @DisplayName("증가 조정은 현재고에 더하고 ADJUST 이력을 남긴다")
    void increase_addsQuantityAndRecordsAdjustMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        StockAdjustmentResponse response = adjust(AdjustmentType.INCREASE, 5);

        assertThat(response.stock().currentQuantity()).isEqualTo(15);
        assertThat(currentQuantity()).isEqualTo(15);
        assertThat(response.movement().type()).isEqualTo(MovementType.ADJUST);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT unit_at_movement FROM stock_movements WHERE id = ?", String.class, response.movement().id()))
                .isEqualTo("EA");
        assertThat(response.movement().sourceType()).isEqualTo(SourceType.ADJUSTMENT);
        assertThat(response.movement().sourceNo()).matches("ADJ-\\d{4}-\\d{4,}");
        assertThat(response.movement().quantity()).isEqualTo(5);
        assertThat(response.movement().balanceAfter()).isEqualTo(15);
        assertThat(response.movement().reasonCode()).isEqualTo("PHYSICAL_COUNT");
        assertThat(response.movement().memo()).isEqualTo("테스트 조정");
        assertThat(response.movement().performedBy()).isEqualTo(EMPLOYEE);
    }

    @Test
    @DisplayName("감소 조정은 현재고에서 빼고 이력 수량이 음수다")
    void decrease_subtractsQuantityAndRecordsNegativeMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        StockAdjustmentResponse response = adjust(AdjustmentType.DECREASE, 4);

        assertThat(response.stock().currentQuantity()).isEqualTo(6);
        assertThat(response.movement().quantity()).isEqualTo(-4);
        assertThat(response.movement().balanceAfter()).isEqualTo(6);
    }

    @Test
    @DisplayName("감소 조정으로 현재고가 예약량과 같아질 수 있다")
    void decrease_toReservedQuantity_allowed() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 12, 9);

        StockAdjustmentResponse response = adjust(AdjustmentType.DECREASE, 3);

        assertThat(response.stock().currentQuantity()).isEqualTo(9);
        assertThat(response.stock().reservedQuantity()).isEqualTo(9);
        assertThat(response.stock().availableQuantity()).isZero();
        assertThat(response.movement().quantity()).isEqualTo(-3);
    }

    @Test
    @DisplayName("감소 조정이 예약량을 침범하면 재고와 이력을 변경하지 않는다")
    void decrease_belowReservedQuantity_rejected() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 12, 9);

        assertFails(() -> adjust(AdjustmentType.DECREASE, 4), StockErrorCode.INSUFFICIENT_STOCK);

        var stock = stockRepository.findBySkuAndWarehouseCode(SKU, wh).orElseThrow();
        assertThat(stock.getCurrentQuantity()).isEqualTo(12);
        assertThat(stock.getReservedQuantity()).isEqualTo(9);
        assertThat(movementCount()).isZero();
    }

    @Test
    @DisplayName("실측값이 예약량보다 적어도 현재고만 반영하고 예약을 유지한다")
    void physicalCount_belowReservedQuantity_preservesReservation() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 12, 9);

        StockAdjustmentResponse response = adjust(AdjustmentType.PHYSICAL_COUNT, 8);

        assertThat(response.stock().currentQuantity()).isEqualTo(8);
        assertThat(response.stock().reservedQuantity()).isEqualTo(9);
        assertThat(response.stock().availableQuantity()).isEqualTo(-1);
        assertThat(response.movement().quantity()).isEqualTo(-4);
    }

    @Test
    @DisplayName("실사 조정은 실측 수량과 현재고의 차이만큼 이력에 기록한다")
    void physicalCount_recordsOnlyDifference() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 245, 0);

        StockAdjustmentResponse response = adjust(AdjustmentType.PHYSICAL_COUNT, 240);

        assertThat(response.stock().currentQuantity()).isEqualTo(240);
        assertThat(response.movement().quantity()).isEqualTo(-5);
        assertThat(response.movement().balanceAfter()).isEqualTo(240);
    }

    @Test
    @DisplayName("실사 수량이 0이면 현재고가 0이 되고 예약량은 유지된다")
    void physicalCount_zeroQuantity_makesStockZero() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 7, 2);

        StockAdjustmentResponse response = adjust(AdjustmentType.PHYSICAL_COUNT, 0);

        assertThat(response.stock().currentQuantity()).isZero();
        assertThat(response.stock().reservedQuantity()).isEqualTo(2);
        assertThat(response.stock().availableQuantity()).isEqualTo(-2);
        assertThat(response.movement().quantity()).isEqualTo(-7);
    }

    @Test
    @DisplayName("실사 수량이 현재고와 같으면 NO_STOCK_CHANGE이고 이력이 남지 않는다")
    void physicalCount_sameQuantity_throwsNoStockChange() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        assertFails(() -> adjust(AdjustmentType.PHYSICAL_COUNT, 10), StockErrorCode.NO_STOCK_CHANGE);

        assertThat(movementCount()).isZero();
        assertThat(currentQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("조정 번호는 ADJ-연도-순번 형식이고 조정할 때마다 커진다")
    void sourceNo_isSequentialAndIncreasing() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        String first = adjust(AdjustmentType.INCREASE, 1).movement().sourceNo();
        String second = adjust(AdjustmentType.INCREASE, 1).movement().sourceNo();

        assertThat(first).matches("ADJ-\\d{4}-\\d{4,}");
        assertThat(second).matches("ADJ-\\d{4}-\\d{4,}");
        assertThat(sequenceOf(second)).isGreaterThan(sequenceOf(first));
    }

    @Test
    @DisplayName("재고 행이 없으면 수량 0에서 시작해 증가한다")
    void increase_withoutStockRow_startsFromZero() {
        StockAdjustmentResponse response = adjust(AdjustmentType.INCREASE, 5);

        assertThat(response.stock().currentQuantity()).isEqualTo(5);
        assertThat(response.movement().balanceAfter()).isEqualTo(5);
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, wh)).isPresent();
    }

    @Test
    @DisplayName("감소량이 현재고보다 크면 NEGATIVE_STOCK이고 재고와 이력이 바뀌지 않는다")
    void decrease_overCurrentQuantity_throwsNegativeStockAndRollsBack() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 3, 0);
        String key = newKey();

        assertFails(() -> service.adjust(key, EMPLOYEE, body(AdjustmentType.DECREASE, 5)),
                StockErrorCode.NEGATIVE_STOCK);

        assertThat(currentQuantity()).isEqualTo(3);
        assertThat(movementCount()).isZero();
        Long commands = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM stock_commands WHERE command_id = ?", Long.class, "ADJUSTMENT:" + key);
        assertThat(commands).isZero(); // 롤백되어 같은 키로 다시 시도할 수 있음
    }

    @Test
    @DisplayName("증가, 감소 수량이 0이면 VALIDATION_ERROR")
    void increaseOrDecrease_zeroQuantity_throwsValidationError() {
        assertFails(() -> adjust(AdjustmentType.INCREASE, 0), CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> adjust(AdjustmentType.DECREASE, 0), CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    @DisplayName("Idempotency-Key가 없거나 UUID 형식이 아니면 VALIDATION_ERROR")
    void invalidIdempotencyKey_throwsValidationError() {
        StockAdjustmentRequest request = body(AdjustmentType.INCREASE, 5);

        assertFails(() -> service.adjust(null, EMPLOYEE, request), CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> service.adjust("not-a-uuid", EMPLOYEE, request), CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    @DisplayName("같은 키와 같은 본문으로 재시도하면 재고는 한 번만 바뀌고 처음 이력을 반환한다")
    void sameKeySameBody_appliesOnceAndReturnsFirstMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();

        StockAdjustmentResponse first = service.adjust(key, EMPLOYEE, body(AdjustmentType.INCREASE, 5));
        StockAdjustmentResponse second = service.adjust(key, EMPLOYEE, body(AdjustmentType.INCREASE, 5));

        assertThat(currentQuantity()).isEqualTo(15);
        assertThat(movementCount()).isEqualTo(1);
        assertThat(second.movement().id()).isEqualTo(first.movement().id());
        assertThat(second.movement().sourceNo()).isEqualTo(first.movement().sourceNo());
    }

    @Test
    @DisplayName("같은 키로 본문이 다르면 IDEMPOTENCY_KEY_REUSED")
    void sameKeyDifferentBody_throwsIdempotencyKeyReused() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();
        service.adjust(key, EMPLOYEE, body(AdjustmentType.INCREASE, 5));

        assertFails(() -> service.adjust(key, EMPLOYEE, body(AdjustmentType.INCREASE, 6)),
                StockErrorCode.IDEMPOTENCY_KEY_REUSED);

        assertThat(currentQuantity()).isEqualTo(15);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("expectedVersion이 현재 version과 다르면 CONCURRENT_MODIFICATION")
    void expectedVersionMismatch_throwsConcurrentModification() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0); // version 0

        assertFails(() -> service.adjust(newKey(), EMPLOYEE, body(SKU, AdjustmentType.INCREASE, 5, 5L)),
                CommonErrorCode.CONCURRENT_MODIFICATION);

        assertThat(currentQuantity()).isEqualTo(10);
        assertThat(movementCount()).isZero();
    }

    @Test
    @DisplayName("expectedVersion이 같으면 조정되고 version이 1 증가한다")
    void expectedVersionMatch_adjustsAndIncreasesVersion() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0); // version 0

        StockAdjustmentResponse response =
                service.adjust(newKey(), EMPLOYEE, body(SKU, AdjustmentType.INCREASE, 5, 0L));

        assertThat(response.stock().currentQuantity()).isEqualTo(15);
        assertThat(response.stock().version()).isEqualTo(1);
    }

    @Test
    @DisplayName("없는 창고는 WAREHOUSE_NOT_FOUND, 없는 부품은 ITEM_NOT_FOUND")
    void notFoundWarehouseOrItem_throwsNotFound() {
        StockAdjustmentRequest noWarehouse = new StockAdjustmentRequest(
                SKU, "WH-NONE-999", AdjustmentType.INCREASE, 5, AdjustmentReason.PHYSICAL_COUNT, null, null);

        assertFails(() -> service.adjust(newKey(), EMPLOYEE, noWarehouse), StockErrorCode.WAREHOUSE_NOT_FOUND);
        assertFails(() -> service.adjust(newKey(), EMPLOYEE, body("NO-SUCH-SKU", AdjustmentType.INCREASE, 5, null)),
                StockErrorCode.ITEM_NOT_FOUND);

        assertThat(stockRepository.findBySkuAndWarehouseCode("NO-SUCH-SKU", wh)).isEmpty();
    }

    @Test
    @DisplayName("비활성 창고는 INACTIVE_WAREHOUSE, 비활성 부품은 INACTIVE_ITEM")
    void inactiveWarehouseOrItem_throwsBadRequest() {
        assertFails(() -> service.adjust(newKey(), EMPLOYEE, body(INACTIVE_SKU, AdjustmentType.INCREASE, 5, null)),
                StockErrorCode.INACTIVE_ITEM);

        wh = newWarehouse(false);
        assertFails(() -> adjust(AdjustmentType.INCREASE, 5), StockErrorCode.INACTIVE_WAREHOUSE);
    }

    @Test
    @DisplayName("같은 재고 행에 동시에 조정해도 순서대로 처리되어 합계가 맞는다")
    void concurrentAdjustments_areSerialized() throws Exception {
        StockTestSupport.newStock(stockRepository, SKU, wh, 100, 0);
        int threads = 4;

        runConcurrently(threads, () -> service.adjust(newKey(), EMPLOYEE, body(AdjustmentType.INCREASE, 10)));

        assertThat(currentQuantity()).isEqualTo(100 + threads * 10);
        assertThat(movementCount()).isEqualTo(threads);
    }

    @Test
    @DisplayName("같은 키로 동시에 요청해도 한 번만 반영된다")
    void concurrentSameKey_appliesOnce() throws Exception {
        StockTestSupport.newStock(stockRepository, SKU, wh, 0, 0);
        String key = newKey();

        runConcurrently(2, () -> service.adjust(key, EMPLOYEE, body(AdjustmentType.INCREASE, 10)));

        assertThat(currentQuantity()).isEqualTo(10);
        assertThat(movementCount()).isEqualTo(1);
    }

    // 모든 스레드를 같은 순간에 시작시키고, 하나라도 실패하면 예외를 던짐
    private void runConcurrently(int threads, Runnable task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    await(start);
                    task.run();
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
