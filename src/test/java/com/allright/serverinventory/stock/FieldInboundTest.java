package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import com.allright.serverinventory.stock.domain.InboundReason;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.dto.request.FieldInboundRequest;
import com.allright.serverinventory.stock.dto.response.FieldStockResponse;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 DB가 필요한 통합 테스트. 테스트마다 고유 창고를 만들고 끝나면 지운다
// 권한, 헤더 검사는 컨트롤러 책임이라 FieldStockControllerTest에서 확인한다
@SpringBootTest
@Import(SeedItemClientConfig.class)
class FieldInboundTest {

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

    // 현장 입고는 지점 창고만 허용하므로 BRANCH 타입으로 만듦
    private String newBranchWarehouse(boolean active) {
        String code = "WH-T-" + UUID.randomUUID().toString().substring(0, 8);
        warehouseRepository.save(Warehouse.of(code, "테스트지점 " + code, WarehouseType.BRANCH, "테스트 주소", null, active));
        warehouses.add(code);
        return code;
    }

    private String newKey() {
        String key = UUID.randomUUID().toString();
        commandIds.add("FIELD_INBOUND:" + key);
        return key;
    }

    private FieldInboundRequest body(int quantity) {
        return new FieldInboundRequest(SKU, wh, quantity, InboundReason.FOUND, "현장 발견");
    }

    private long movementCount() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE warehouse_code = ?", Long.class, wh);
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
    @DisplayName("현장 입고하면 재고가 늘고 FIELD_INBOUND 이력이 양수 수량으로 기록된다")
    void fieldInbound_increasesStockAndRecordsMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);

        FieldStockResponse response = service.fieldInbound(newKey(), EMPLOYEE, tenancy, body(5));

        // 재고
        assertThat(response.stock().currentQuantity()).isEqualTo(15);
        assertThat(currentQuantity()).isEqualTo(15);

        // 이력
        assertThat(response.movement().type()).isEqualTo(MovementType.INBOUND);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT unit_at_movement FROM stock_movements WHERE id = ?", String.class, response.movement().id()))
                .isEqualTo("EA");
        assertThat(response.movement().sourceType()).isEqualTo(SourceType.FIELD_INBOUND);
        assertThat(response.movement().sourceNo()).matches("FI-\\d{4}-\\d{4,}");
        assertThat(response.movement().quantity()).isEqualTo(5);
        assertThat(response.movement().balanceAfter()).isEqualTo(15);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("재고 행이 없으면 만들고 수량 0에서 시작해 입고한다")
    void fieldInbound_noStockRow_createsRow() {
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, wh)).isEmpty();

        FieldStockResponse response = service.fieldInbound(newKey(), EMPLOYEE, tenancy, body(4));

        assertThat(response.stock().currentQuantity()).isEqualTo(4);
        assertThat(currentQuantity()).isEqualTo(4);
        assertThat(response.movement().balanceAfter()).isEqualTo(4);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이력의 sourceNo는 FI-연도-4자리 순번 형식이고 입고마다 증가한다")
    void fieldInbound_generatesSequentialSourceNo() {
        FieldStockResponse first = service.fieldInbound(newKey(), EMPLOYEE, tenancy, body(1));
        FieldStockResponse second = service.fieldInbound(newKey(), EMPLOYEE, tenancy, body(1));

        String firstNo = first.movement().sourceNo();
        String secondNo = second.movement().sourceNo();

        // 형식: FI-{연도}-{4자리 이상 순번}
        assertThat(firstNo).matches("FI-" + Year.now().getValue() + "-\\d{4,}");
        assertThat(secondNo).matches("FI-" + Year.now().getValue() + "-\\d{4,}");

        // 순번은 시퀀스라 건너뛸 수 있으므로 정확히 +1이 아니라 증가만 확인
        assertThat(sequenceOf(secondNo)).isGreaterThan(sequenceOf(firstNo));
        assertThat(secondNo).isNotEqualTo(firstNo);
    }

    @Test
    @DisplayName("입고 사유 코드와 메모, 처리자 사번이 이력에 기록된다")
    void fieldInbound_recordsReasonMemoAndEmployee() {
        FieldInboundRequest request = new FieldInboundRequest(
                SKU, wh, 2, InboundReason.RETURN_FROM_CUSTOMER, "고객 반품 입고");

        FieldStockResponse response = service.fieldInbound(newKey(), EMPLOYEE, tenancy, request);

        assertThat(response.movement().reasonCode()).isEqualTo("RETURN_FROM_CUSTOMER");
        assertThat(response.movement().memo()).isEqualTo("고객 반품 입고");
        assertThat(response.movement().performedBy()).isEqualTo(EMPLOYEE);
    }

    @Test
    @DisplayName("사유가 OTHER여도 메모 없이 입고할 수 있다")
    void fieldInbound_otherReasonWithoutMemo_allowed() {
        FieldInboundRequest request = new FieldInboundRequest(SKU, wh, 2, InboundReason.OTHER, null);

        FieldStockResponse response = service.fieldInbound(newKey(), EMPLOYEE, tenancy, request);

        assertThat(response.movement().reasonCode()).isEqualTo("OTHER");
        assertThat(response.movement().memo()).isNull();
        assertThat(currentQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("Idempotency-Key가 UUID 형식이 아니면 VALIDATION_ERROR이다")
    void fieldInbound_invalidIdempotencyKey_validationError() {
        assertFails(() -> service.fieldInbound("not-a-uuid", EMPLOYEE, tenancy, body(1)),
                CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> service.fieldInbound(null, EMPLOYEE, tenancy, body(1)),
                CommonErrorCode.VALIDATION_ERROR);

        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, wh)).isEmpty();
        assertThat(movementCount()).isZero();
    }

    @Test
    @DisplayName("소속 밖 창고와 없는 창고는 모두 WAREHOUSE_NOT_FOUND이다")
    void fieldInbound_warehouseOutsideTenancy_notFound() {
        String otherBranch = newBranchWarehouse(true);
        StockTestSupport.newStock(stockRepository, SKU, otherBranch, 10, 0);
        String hq = StockTestSupport.newWarehouse(warehouseRepository, true).getCode();
        warehouses.add(hq);
        StockTestSupport.newStock(stockRepository, SKU, hq, 10, 0);

        // 다른 지점 창고
        assertFails(() -> service.fieldInbound(newKey(), EMPLOYEE, tenancy,
                        new FieldInboundRequest(SKU, otherBranch, 1, InboundReason.FOUND, null)),
                StockErrorCode.WAREHOUSE_NOT_FOUND);
        // 본사 창고 (코드가 소속과 같아도 지점은 BRANCH 창고만 볼 수 있음)
        assertFails(() -> service.fieldInbound(newKey(), EMPLOYEE, new Tenancy("BRANCH", hq),
                        new FieldInboundRequest(SKU, hq, 1, InboundReason.FOUND, null)),
                StockErrorCode.WAREHOUSE_NOT_FOUND);
        // 없는 창고
        assertFails(() -> service.fieldInbound(newKey(), EMPLOYEE, tenancy,
                        new FieldInboundRequest(SKU, "WH-NONE-999", 1, InboundReason.FOUND, null)),
                StockErrorCode.WAREHOUSE_NOT_FOUND);

        // 다른 창고의 재고는 그대로
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, otherBranch).orElseThrow().getCurrentQuantity())
                .isEqualTo(10);
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, hq).orElseThrow().getCurrentQuantity())
                .isEqualTo(10);
    }

    @Test
    @DisplayName("없는 부품은 ITEM_NOT_FOUND, 비활성 부품은 INACTIVE_ITEM, 비활성 창고는 INACTIVE_WAREHOUSE이다")
    void fieldInbound_itemOrWarehouseNotUsable_rejected() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String inactiveWh = newBranchWarehouse(false);

        assertFails(() -> service.fieldInbound(newKey(), EMPLOYEE, tenancy,
                        new FieldInboundRequest("NO-SUCH-SKU", wh, 1, InboundReason.FOUND, null)),
                StockErrorCode.ITEM_NOT_FOUND);
        assertFails(() -> service.fieldInbound(newKey(), EMPLOYEE, tenancy,
                        new FieldInboundRequest(INACTIVE_SKU, wh, 1, InboundReason.FOUND, null)),
                StockErrorCode.INACTIVE_ITEM);
        assertFails(() -> service.fieldInbound(newKey(), EMPLOYEE, new Tenancy("BRANCH", inactiveWh),
                        new FieldInboundRequest(SKU, inactiveWh, 1, InboundReason.FOUND, null)),
                StockErrorCode.INACTIVE_WAREHOUSE);

        assertThat(currentQuantity()).isEqualTo(10);
        assertThat(movementCount()).isZero();
        // 비활성 창고에는 재고 행도 만들어지지 않음
        assertThat(stockRepository.findBySkuAndWarehouseCode(SKU, inactiveWh)).isEmpty();
    }

    @Test
    @DisplayName("같은 키와 같은 본문으로 재시도하면 재고를 다시 늘리지 않고 처음 이력과 현재 재고를 반환한다")
    void fieldInbound_sameKeySameBody_returnsFirstMovement() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();

        FieldStockResponse first = service.fieldInbound(key, EMPLOYEE, tenancy, body(3));
        // 다른 입고가 끼어들어 재고가 15가 됨
        service.fieldInbound(newKey(), EMPLOYEE, tenancy, body(2));

        FieldStockResponse retry = service.fieldInbound(key, EMPLOYEE, tenancy, body(3));

        // 이력은 처음 것, 재고는 현재 값
        assertThat(retry.movement().id()).isEqualTo(first.movement().id());
        assertThat(retry.movement().sourceNo()).isEqualTo(first.movement().sourceNo());
        assertThat(retry.movement().quantity()).isEqualTo(3);
        assertThat(retry.stock().currentQuantity()).isEqualTo(15);

        // 다시 늘리지 않음
        assertThat(currentQuantity()).isEqualTo(15);
        assertThat(movementCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("같은 키에 본문이 다르면 IDEMPOTENCY_KEY_REUSED이다")
    void fieldInbound_sameKeyDifferentBody_keyReused() {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();
        service.fieldInbound(key, EMPLOYEE, tenancy, body(3));

        assertFails(() -> service.fieldInbound(key, EMPLOYEE, tenancy, body(4)),
                StockErrorCode.IDEMPOTENCY_KEY_REUSED);

        assertThat(currentQuantity()).isEqualTo(13);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키로 동시에 요청해도 재고는 한 번만 늘어난다")
    void fieldInbound_concurrentSameKey_increasesOnce() throws Exception {
        StockTestSupport.newStock(stockRepository, SKU, wh, 10, 0);
        String key = newKey();

        runConcurrently(2, () -> service.fieldInbound(key, EMPLOYEE, tenancy, body(3)));

        assertThat(currentQuantity()).isEqualTo(13);
        assertThat(movementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 키로 동시에 입고해도 모든 수량이 합산된다")
    void fieldInbound_concurrentDifferentKeys_sumsAll() throws Exception {
        // 재고 행이 없는 상태에서 동시에 시작해 행 생성 경쟁도 함께 확인함
        int threads = 6;

        runConcurrently(threads, () -> service.fieldInbound(newKey(), EMPLOYEE, tenancy, body(2)));

        assertThat(currentQuantity()).isEqualTo(threads * 2);
        assertThat(movementCount()).isEqualTo(threads);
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
