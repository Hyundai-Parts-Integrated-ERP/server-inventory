package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.UsageReason;
import com.allright.serverinventory.stock.dto.request.FieldOutboundRequest;
import com.allright.serverinventory.stock.dto.response.FieldStockResponse;
import com.allright.serverinventory.stock.event.StockDecreasedEvent;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.support.SeedItemClientConfig;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 DB가 필요한 통합 테스트. 테스트마다 고유 창고를 만들고 끝나면 지운다
// 권한, 헤더 검사는 컨트롤러 책임이라 FieldStockControllerTest에서 확인한다
@SpringBootTest
@Import(SeedItemClientConfig.class)
@RecordApplicationEvents
class FieldOutboundTest {

    @Autowired
    ApplicationEvents events;

    static final String SKU = "ENG-OIL-5W30-1L"; // 시드 기본 안전재고 50
    static final String INACTIVE_SKU = "ENG-OIL-15W40-4L"; // 시드에서 active=false
    static final String EMPLOYEE = "BR001";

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
    Tenancy tenancy;

    @BeforeEach
    void setUp() {
        wh = newBranchWarehouse(true);
        tenancy = new Tenancy("BRANCH", wh);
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

    // 현장 출고는 지점 창고만 허용하므로 BRANCH 타입으로 만듦
    private String newBranchWarehouse(boolean active) {
        String code = "WH-T-" + UUID.randomUUID().toString().substring(0, 8);
        warehouseRepository.save(Warehouse.of(code, "테스트지점 " + code, WarehouseType.BRANCH, "테스트 주소", null, active));
        warehouses.add(code);
        return code;
    }

    private String newKey() {
        String key = UUID.randomUUID().toString();
        commandIds.add("FIELD_OUTBOUND:" + key);
        return key;
    }

    private FieldOutboundRequest body(int quantity) {
        return new FieldOutboundRequest(SKU, wh, quantity, UsageReason.REPAIR, "WO-2026-0123", "엔진오일 교환");
    }

    private long movementCount() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE warehouse_code = ?", Long.class, wh);
        return count == null ? 0 : count;
    }

    private long commandCount(String key) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM stock_commands WHERE command_id = ?", Long.class, "FIELD_OUTBOUND:" + key);
        return count == null ? 0 : count;
    }

    private int currentQuantity() {
        return stockRepository.findBySkuAndWarehouseCode(SKU, wh).orElseThrow().getCurrentQuantity();
    }

    private long sequenceOf(String sourceNo) {
        return Long.parseLong(sourceNo.substring(sourceNo.lastIndexOf('-') + 1));
    }

    private void assertFails(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("현장 출고하면 줄기 전후 현재고를 재고 감소 이벤트로 발행한다")
    void fieldOutbound_publishesDecreasedEvent() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        FieldStockResponse response = service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(3));

        assertThat(events.stream(StockDecreasedEvent.class)).singleElement().satisfies(event -> {
            assertThat(event.performedBy()).isEqualTo(EMPLOYEE);
            assertThat(event.lines()).containsExactly(
                    new StockDecreasedEvent.Line(SKU, wh, 10, 7, null, response.movement().id()));
        });
    }

    @Test
    @DisplayName("현장 출고하면 재고가 줄고 FIELD_OUTBOUND 이력이 음수 수량으로 기록된다")
    void fieldOutbound_decreasesStockAndRecordsMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        FieldStockResponse response = service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(3));

        // 재고
        assertThat(response.stock().currentQuantity()).isEqualTo(7);
        assertThat(currentQuantity()).isEqualTo(7);

        // 이력
        assertThat(response.movement().type()).isEqualTo(MovementType.OUTBOUND);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT unit_at_movement FROM stock_movements WHERE id = ?", String.class, response.movement().id()))
                .isEqualTo("EA");
        assertThat(response.movement().sourceType()).isEqualTo(SourceType.FIELD_OUTBOUND);
        assertThat(response.movement().sourceNo()).matches("FO-\\d{4}-\\d{4,}");
        assertThat(response.movement().quantity()).isEqualTo(-3);
        assertThat(response.movement().balanceAfter()).isEqualTo(7);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이력의 sourceNo는 FO-연도-4자리 순번 형식이고 출고마다 증가한다")
    void fieldOutbound_generatesSequentialSourceNo() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        FieldStockResponse first = service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(1));
        FieldStockResponse second = service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(1));

        String firstNo = first.movement().sourceNo();
        String secondNo = second.movement().sourceNo();

        // 형식: FO-{연도}-{4자리 이상 순번}
        assertThat(firstNo).matches("FO-" + Year.now().getValue() + "-\\d{4,}");
        assertThat(secondNo).matches("FO-" + Year.now().getValue() + "-\\d{4,}");

        // 순번은 시퀀스라 건너뛸 수 있으므로 정확히 +1이 아니라 증가만 확인
        assertThat(sequenceOf(secondNo)).isGreaterThan(sequenceOf(firstNo));
        assertThat(secondNo).isNotEqualTo(firstNo);
    }

    @Test
    @DisplayName("사용 사유 코드와 메모, 처리자 사번이 이력에 기록된다")
    void fieldOutbound_recordsReasonMemoAndEmployee() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        FieldOutboundRequest request = new FieldOutboundRequest(
                SKU, wh, 2, UsageReason.INSPECTION, "WO-2026-0456", "정기 점검 사용");

        FieldStockResponse response = service.fieldOutbound(newKey(), EMPLOYEE, tenancy, request);

        assertThat(response.movement().reasonCode()).isEqualTo("INSPECTION");
        assertThat(response.movement().memo()).isEqualTo("정기 점검 사용");
        assertThat(response.movement().performedBy()).isEqualTo(EMPLOYEE);
        // workOrderNo는 이력에 저장하지 않으므로 메모에 섞이지 않아야 함
        assertThat(response.movement().memo()).doesNotContain("WO-2026-0456");
    }

    @Test
    @DisplayName("가용 재고(현재고 - 예약)보다 많이 출고하면 INSUFFICIENT_STOCK이고 재고와 이력이 남지 않는다")
    void fieldOutbound_insufficientAvailableStock_rollsBack() {
        // 현재고 5, 예약 2 -> 가용 3
        StockTestSupport.newStock(stockRepository, SKU, wh, 5, 2);
        String key = newKey();

        assertFails(() -> service.fieldOutbound(key, EMPLOYEE, tenancy, body(4)),
                StockErrorCode.INSUFFICIENT_STOCK);

        // 롤백: 재고, 이력, 명령 기록이 모두 남지 않음
        assertThat(currentQuantity()).isEqualTo(5);
        assertThat(movementCount()).isZero();
        assertThat(commandCount(key)).isZero();

        // 가용 수량(3)만큼은 출고할 수 있음
        FieldStockResponse response = service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(3));
        assertThat(response.stock().currentQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("재고 행이 없으면 INSUFFICIENT_STOCK이고 재고 행이 만들어지지 않는다")
    void fieldOutbound_noStockRow_insufficientStock() {
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(1)),
                StockErrorCode.INSUFFICIENT_STOCK);

        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, wh)).isEmpty();
        assertThat(movementCount()).isZero();
    }

    @Test
    @DisplayName("사용 사유가 OTHER인데 메모가 없으면 VALIDATION_ERROR이다")
    void fieldOutbound_otherReasonWithoutMemo_validationError() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        FieldOutboundRequest noMemo = new FieldOutboundRequest(SKU, wh, 1, UsageReason.OTHER, null, null);
        FieldOutboundRequest blankMemo = new FieldOutboundRequest(SKU, wh, 1, UsageReason.OTHER, null, "   ");

        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy, noMemo),
                CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy, blankMemo),
                CommonErrorCode.VALIDATION_ERROR);

        assertThat(currentQuantity()).isEqualTo(10);
        assertThat(movementCount()).isZero();

        // 메모가 있으면 OTHER도 출고됨
        FieldOutboundRequest withMemo = new FieldOutboundRequest(SKU, wh, 1, UsageReason.OTHER, null, "폐기 처리");
        assertThat(service.fieldOutbound(newKey(), EMPLOYEE, tenancy, withMemo).movement().reasonCode())
                .isEqualTo("OTHER");
    }

    @Test
    @DisplayName("Idempotency-Key가 UUID 형식이 아니면 VALIDATION_ERROR이다")
    void fieldOutbound_invalidIdempotencyKey_validationError() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        assertFails(() -> service.fieldOutbound("not-a-uuid", EMPLOYEE, tenancy, body(1)),
                CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> service.fieldOutbound(null, EMPLOYEE, tenancy, body(1)),
                CommonErrorCode.VALIDATION_ERROR);

        assertThat(currentQuantity()).isEqualTo(10);
        assertThat(movementCount()).isZero();
    }

    @Test
    @DisplayName("소속 밖 창고와 없는 창고는 모두 WAREHOUSE_NOT_FOUND이다")
    void fieldOutbound_warehouseOutsideTenancy_notFound() {
        String otherBranch = newBranchWarehouse(true);
        StockTestSupport.newStock(stockRepository, SKU, otherBranch, 10, 0);
        String hq = StockTestSupport.newWarehouse(warehouseRepository, true).getCode();
        warehouses.add(hq);
        StockTestSupport.newStock(stockRepository, SKU, hq, 10, 0);

        // 다른 지점 창고
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy,
                        new FieldOutboundRequest(SKU, otherBranch, 1, UsageReason.REPAIR, null, null)),
                StockErrorCode.WAREHOUSE_NOT_FOUND);
        // 본사 창고 (코드가 소속과 같아도 지점은 BRANCH 창고만 볼 수 있음)
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, new Tenancy("BRANCH", hq),
                        new FieldOutboundRequest(SKU, hq, 1, UsageReason.REPAIR, null, null)),
                StockErrorCode.WAREHOUSE_NOT_FOUND);
        // 없는 창고
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy,
                        new FieldOutboundRequest(SKU, "WH-NONE-999", 1, UsageReason.REPAIR, null, null)),
                StockErrorCode.WAREHOUSE_NOT_FOUND);

        // 다른 창고의 재고는 그대로
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, otherBranch).orElseThrow().getCurrentQuantity())
                .isEqualTo(10);
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, hq).orElseThrow().getCurrentQuantity())
                .isEqualTo(10);
    }

    @Test
    @DisplayName("없는 부품은 ITEM_NOT_FOUND, 비활성 부품은 INACTIVE_ITEM, 비활성 창고는 INACTIVE_WAREHOUSE이다")
    void fieldOutbound_itemOrWarehouseNotUsable_rejected() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String inactiveWh = newBranchWarehouse(false);
        StockTestSupport.newStock(stockRepository, SKU, inactiveWh, 10, 0);

        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy,
                        new FieldOutboundRequest("NO-SUCH-SKU", wh, 1, UsageReason.REPAIR, null, null)),
                StockErrorCode.ITEM_NOT_FOUND);
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, tenancy,
                        new FieldOutboundRequest(INACTIVE_SKU, wh, 1, UsageReason.REPAIR, null, null)),
                StockErrorCode.INACTIVE_ITEM);
        assertFails(() -> service.fieldOutbound(newKey(), EMPLOYEE, new Tenancy("BRANCH", inactiveWh),
                        new FieldOutboundRequest(SKU, inactiveWh, 1, UsageReason.REPAIR, null, null)),
                StockErrorCode.INACTIVE_WAREHOUSE);

        assertThat(currentQuantity()).isEqualTo(10);
        assertThat(movementCount()).isZero();
    }

    @Test
    @DisplayName("같은 키와 같은 본문으로 재시도하면 재고를 다시 줄이지 않고 처음 이력과 현재 재고를 반환한다")
    void fieldOutbound_sameKeySameBody_returnsFirstMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();

        FieldStockResponse first = service.fieldOutbound(key, EMPLOYEE, tenancy, body(3));
        // 다른 출고가 끼어들어 재고가 5가 됨
        service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(2));

        FieldStockResponse retry = service.fieldOutbound(key, EMPLOYEE, tenancy, body(3));

        // 이력은 처음 것, 재고는 현재 값
        assertThat(retry.movement().id()).isEqualTo(first.movement().id());
        assertThat(retry.movement().sourceNo()).isEqualTo(first.movement().sourceNo());
        assertThat(retry.movement().quantity()).isEqualTo(-3);
        assertThat(retry.stock().currentQuantity()).isEqualTo(5);

        // 다시 줄이지 않음
        assertThat(currentQuantity()).isEqualTo(5);
        assertThat(movementCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("같은 키에 본문이 다르면 IDEMPOTENCY_KEY_REUSED이다")
    void fieldOutbound_sameKeyDifferentBody_keyReused() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();
        service.fieldOutbound(key, EMPLOYEE, tenancy, body(3));

        assertFails(() -> service.fieldOutbound(key, EMPLOYEE, tenancy, body(4)),
                StockErrorCode.IDEMPOTENCY_KEY_REUSED);

        assertThat(currentQuantity()).isEqualTo(7);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키로 동시에 요청해도 재고는 한 번만 줄어든다")
    void fieldOutbound_concurrentSameKey_decreasesOnce() throws Exception {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();

        runConcurrently(2, () -> service.fieldOutbound(key, EMPLOYEE, tenancy, body(3)));

        assertThat(currentQuantity()).isEqualTo(7);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 키로 동시에 출고해도 재고가 음수가 되지 않고 가능한 수량만 성공한다")
    void fieldOutbound_concurrentDifferentKeys_neverNegative() throws Exception {
        StockTestSupport.newStock(stockRepository, SKU, wh, 4, 0);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();

        // 재고 4개에 6명이 1개씩 동시에 출고
        runConcurrently(6, () -> {
            try {
                service.fieldOutbound(newKey(), EMPLOYEE, tenancy, body(1));
                success.incrementAndGet();
            } catch (BusinessException e) {
                if (e.getErrorCode() != StockErrorCode.INSUFFICIENT_STOCK) {
                    throw e;
                }
                insufficient.incrementAndGet();
            }
        });

        assertThat(success.get()).isEqualTo(4);
        assertThat(insufficient.get()).isEqualTo(2);
        assertThat(currentQuantity()).isZero();
        assertThat(movementCount()).isEqualTo(4);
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
