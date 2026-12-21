package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockCommand;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.event.StockDecreasedEvent;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.dto.response.StockCommandResponse;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockCommandRepository;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static com.allright.serverinventory.stock.StockTestSupport.line;
import static com.allright.serverinventory.stock.StockTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** DB 없이 협력 객체를 Mockito로 대체해 서비스 로직만 검증하는 단위 테스트 */
@ExtendWith(MockitoExtension.class)
class StockCommandServiceTest {

    private static final String WH = "WH-HQ-001";
    private static final String SKU = "SKU-A";
    private static final String SKU_B = "SKU-B";

    @Mock WarehouseRepository warehouseRepository;
    @Mock StockRepository stockRepository;
    @Mock StockMovementRepository movementRepository;
    @Mock StockCommandRepository commandRepository;
    @Mock ItemClient itemClient;
    @Mock ApplicationEventPublisher eventPublisher;

    @Captor ArgumentCaptor<List<StockMovement>> movementsCaptor;
    @Captor ArgumentCaptor<String> hashCaptor;

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T00:00:00Z"), ZoneId.of("Asia/Seoul"));
    private StockCommandService service;

    @BeforeEach
    void setUp() {
        service = new StockCommandService(
                warehouseRepository, stockRepository, movementRepository, commandRepository, clock, itemClient,
                eventPublisher);
    }

    // ---------- 준비 도우미 ----------

    private void givenNewCommand() {
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(1);
    }

    private void givenWarehouse(String code, boolean active) {
        when(warehouseRepository.findByCode(code))
                .thenReturn(Optional.of(Warehouse.of(code, "창고", WarehouseType.HQ, "주소", null, active)));
    }

    private void givenLockedStock(String sku, String warehouseCode, int current, int reserved) {
        when(stockRepository.findForUpdate(sku, warehouseCode))
                .thenReturn(Optional.of(Stock.of(sku, warehouseCode, current, reserved, null)));
    }

    private void givenSaveAssignsIds() {
        AtomicLong ids = new AtomicLong(100);
        when(movementRepository.saveAll(anyList())).thenAnswer(invocation -> {
            List<StockMovement> saved = invocation.getArgument(0);
            saved.forEach(m -> ReflectionTestUtils.setField(m, "id", ids.incrementAndGet()));
            return saved;
        });
    }

    private List<StockMovement> savedMovements() {
        verify(movementRepository).saveAll(movementsCaptor.capture());
        return movementsCaptor.getValue();
    }

    // ---------- 증가 ----------

    @Test
    @DisplayName("증가: 재고 행을 보장하고 잠가서 늘린 뒤 INBOUND 이력을 저장한다")
    void increase_updatesStockAndSavesInboundMovement() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 100, 0);
        givenSaveAssignsIds();

        StockCommandResponse response = service.increase(
                request("PO_RECEIPT:1", SourceType.PURCHASE_ORDER, line(SKU, WH, 10)));

        InOrder order = inOrder(stockRepository);
        order.verify(stockRepository).insertIfAbsent(SKU, WH);   // 없으면 0으로 생성
        order.verify(stockRepository).findForUpdate(SKU, WH);    // 그 다음 잠금

        assertThat(savedMovements()).singleElement().satisfies(m -> {
            assertThat(m.getType()).isEqualTo(MovementType.INBOUND);
            assertThat(m.getQuantity()).isEqualTo(10);
            assertThat(m.getBalanceAfter()).isEqualTo(110);
            assertThat(m.getCommandId()).isEqualTo("PO_RECEIPT:1");
            assertThat(m.getSourceType()).isEqualTo(SourceType.PURCHASE_ORDER);
            assertThat(m.getPerformedBy()).isEqualTo("HQ002");
            assertThat(m.getOccurredAt().toInstant()).isEqualTo(Instant.parse("2026-11-30T00:00:00Z"));
        });
        assertThat(response.stocks()).singleElement().satisfies(s -> {
            assertThat(s.sku()).isEqualTo(SKU);
            assertThat(s.warehouseCode()).isEqualTo(WH);
            assertThat(s.currentQuantity()).isEqualTo(110);
        });
        assertThat(response.movementIds()).containsExactly(101L);
    }

    @Test
    @DisplayName("증가: 같은 SKU·창고 라인은 수량을 합쳐 이력 1건으로 만든다")
    void increase_mergesDuplicateLines() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 0, 0);
        givenSaveAssignsIds();

        when(itemClient.lookup(List.of(SKU))).thenReturn(Map.of(
                SKU, new ItemInfo(SKU, "부품 A", "분류", "BOX", 10, true)));

        service.increase(request("PO_RECEIPT:2", SourceType.PURCHASE_ORDER,
                line(SKU, WH, 3), line(SKU, WH, 4)));

        assertThat(savedMovements()).singleElement().satisfies(m -> {
            assertThat(m.getUnitAtMovement()).isEqualTo("BOX");
            assertThat(m.getQuantity()).isEqualTo(7);
            assertThat(m.getBalanceAfter()).isEqualTo(7);
        });

        verify(itemClient).lookup(List.of(SKU));
    }

    // ---------- 차감 ----------

    @Test
    @DisplayName("차감: 재고 행을 새로 만들지 않고, 음수 부호의 OUTBOUND 이력을 저장한다")
    void decrease_savesNegativeOutboundMovement() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 50, 0);
        givenSaveAssignsIds();

        service.decrease(request("SO_SHIPMENT:1", SourceType.SALES_ORDER, line(SKU, WH, 20)));

        verify(stockRepository, never()).insertIfAbsent(anyString(), anyString());
        assertThat(savedMovements()).singleElement().satisfies(m -> {
            assertThat(m.getType()).isEqualTo(MovementType.OUTBOUND);
            assertThat(m.getQuantity()).isEqualTo(-20);
            assertThat(m.getBalanceAfter()).isEqualTo(30);
        });
    }

    @Test
    @DisplayName("차감: Item 서비스에서 단위를 조회하지 못해도 재고와 이력을 반영한다")
    void decrease_whenItemServiceUnavailable_savesMovementWithoutUnit() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 50, 0);
        givenSaveAssignsIds();
        when(itemClient.lookup(List.of(SKU)))
                .thenThrow(new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE));

        service.decrease(request("SO_SHIPMENT:1", SourceType.SALES_ORDER, line(SKU, WH, 20)));

        assertThat(savedMovements()).singleElement().satisfies(m -> {
            assertThat(m.getUnitAtMovement()).isNull();
            assertThat(m.getBalanceAfter()).isEqualTo(30);
        });
    }

    @Test
    @DisplayName("차감: 줄기 전후 현재고, 기준 설정값, 이력 ID를 재고 감소 이벤트로 발행한다")
    void decrease_publishesDecreasedEvent() {
        givenNewCommand();
        givenWarehouse(WH, true);
        when(stockRepository.findForUpdate(SKU, WH)).thenReturn(Optional.of(Stock.of(SKU, WH, 50, 0, 40)));
        givenSaveAssignsIds();

        service.decrease(new StockCommandRequest("SO_SHIPMENT:9", SourceType.SALES_ORDER, "SO-9", "HQ001",
                List.of(line(SKU, WH, 20))));

        ArgumentCaptor<StockDecreasedEvent> event = ArgumentCaptor.forClass(StockDecreasedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().performedBy()).isEqualTo("HQ001");
        assertThat(event.getValue().traceId()).isNotBlank();
        assertThat(event.getValue().lines()).containsExactly(
                new StockDecreasedEvent.Line(SKU, WH, 50, 30, 40, 101L));
    }

    @Test
    @DisplayName("증가: 재고 감소 이벤트를 발행하지 않는다")
    void increase_doesNotPublishEvent() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 50, 0);
        givenSaveAssignsIds();

        service.increase(request("PO_RECEIPT:9", SourceType.PURCHASE_ORDER, line(SKU, WH, 20)));

        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("차감: 예약분을 뺀 가용량을 넘으면 INSUFFICIENT_STOCK과 SKU별 가용량을 던지고 이력은 저장하지 않는다")
    void decrease_insufficient_throwsWithAvailable_andSavesNothing() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 18, 8);   // 가용 10

        assertThatThrownBy(() -> service.decrease(
                request("SO_SHIPMENT:2", SourceType.SALES_ORDER, line(SKU, WH, 11))))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INSUFFICIENT_STOCK);
                    assertThat(e.getErrors()).singleElement().satisfies(v -> {
                        assertThat(v.field()).isEqualTo(SKU + "@" + WH);
                        assertThat(v.reason()).isEqualTo("가용 10, 요청 11");
                    });
                });

        verifyNoInteractions(movementRepository);
    }

    @Test
    @DisplayName("차감: 재고 행이 없으면 가용 0으로 취급한다")
    void decrease_missingStockRow_isAvailableZero() {
        givenNewCommand();
        givenWarehouse(WH, true);
        when(stockRepository.findForUpdate(SKU, WH)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.decrease(
                request("SO_SHIPMENT:3", SourceType.SALES_ORDER, line(SKU, WH, 1))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrors().get(0).reason()).isEqualTo("가용 0, 요청 1"));
    }

    @Test
    @DisplayName("차감: 여러 라인 중 부족한 라인만 errors에 담고, 아무것도 반영하지 않는다")
    void decrease_partialShortage_reportsOnlyShortLines_andAppliesNothing() {
        givenNewCommand();
        givenWarehouse(WH, true);
        Stock ok = Stock.of(SKU, WH, 10, 0, null);
        when(stockRepository.findForUpdate(SKU, WH)).thenReturn(Optional.of(ok));
        givenLockedStock(SKU_B, WH, 3, 0);

        assertThatThrownBy(() -> service.decrease(request("SO_SHIPMENT:4", SourceType.SALES_ORDER,
                line(SKU, WH, 1), line(SKU_B, WH, 99))))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrors()).singleElement()
                                .satisfies(v -> assertThat(v.field()).isEqualTo(SKU_B + "@" + WH)));

        assertThat(ok.getCurrentQuantity()).isEqualTo(10);   // 부족 검사가 끝나기 전에는 차감하지 않음
        verifyNoInteractions(movementRepository);
    }

    // ---------- 잠금 순서 ----------

    @Test
    @DisplayName("요청 라인의 순서와 무관하게 SKU·창고 순으로 정렬해서 잠근다 (데드락 방지)")
    void locksStocksInSortedOrder() {
        givenNewCommand();
        givenWarehouse(WH, true);
        givenWarehouse("WH-HQ-002", true);
        givenLockedStock("SKU-B", WH, 10, 0);
        givenLockedStock("SKU-A", "WH-HQ-002", 10, 0);
        givenLockedStock("SKU-A", WH, 10, 0);
        givenSaveAssignsIds();

        service.decrease(request("SO_SHIPMENT:5", SourceType.SALES_ORDER,
                line("SKU-B", WH, 1), line("SKU-A", "WH-HQ-002", 1), line("SKU-A", WH, 1)));

        InOrder order = inOrder(stockRepository);
        order.verify(stockRepository).findForUpdate("SKU-A", WH);
        order.verify(stockRepository).findForUpdate("SKU-A", "WH-HQ-002");
        order.verify(stockRepository).findForUpdate("SKU-B", WH);
    }

    // ---------- 멱등성 ----------

    @Test
    @DisplayName("요청 해시는 라인 순서가 달라도 같다")
    void requestHash_isIndependentOfLineOrder() {
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(1);
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 100, 0);
        givenLockedStock(SKU_B, WH, 100, 0);
        givenSaveAssignsIds();

        service.increase(request("PO_RECEIPT:6", SourceType.PURCHASE_ORDER, line(SKU, WH, 1), line(SKU_B, WH, 2)));
        service.increase(request("PO_RECEIPT:6", SourceType.PURCHASE_ORDER, line(SKU_B, WH, 2), line(SKU, WH, 1)));

        verify(commandRepository, org.mockito.Mockito.times(2))
                .insertIfAbsent(eq("PO_RECEIPT:6"), hashCaptor.capture(), any());
        assertThat(hashCaptor.getAllValues().get(0)).isEqualTo(hashCaptor.getAllValues().get(1));
    }

    @Test
    @DisplayName("이미 처리된 명령(같은 본문): 재고를 건드리지 않고 저장된 이력으로 이전 응답을 돌려준다")
    void replay_returnsPreviousResponse_withoutTouchingStock() {
        // 1) 최초 요청의 해시를 얻는다
        givenNewCommand();
        givenWarehouse(WH, true);
        givenLockedStock(SKU, WH, 100, 0);
        givenSaveAssignsIds();
        StockCommandRequest request = request("PO_RECEIPT:7", SourceType.PURCHASE_ORDER, line(SKU, WH, 10));
        StockCommandResponse first = service.increase(request);
        verify(commandRepository).insertIfAbsent(eq("PO_RECEIPT:7"), hashCaptor.capture(), any());

        // 2) 같은 명령이 이미 있는 상황으로 바꿔서 다시 호출한다
        org.mockito.Mockito.clearInvocations(stockRepository, movementRepository);
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("PO_RECEIPT:7"))
                .thenReturn(Optional.of(storedCommand("PO_RECEIPT:7", hashCaptor.getValue())));
        StockMovement stored = savedMovementsOf(first);
        when(movementRepository.findByCommandIdOrderByIdAsc("PO_RECEIPT:7")).thenReturn(List.of(stored));

        StockCommandResponse replay = service.increase(request);

        assertThat(replay).isEqualTo(first);
        verifyNoInteractions(stockRepository);
        verify(itemClient).lookup(List.of(SKU));
        verify(movementRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("이미 처리된 명령(다른 본문): IDEMPOTENCY_KEY_REUSED")
    void replay_withDifferentBody_isRejected() {
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("PO_RECEIPT:8"))
                .thenReturn(Optional.of(storedCommand("PO_RECEIPT:8", "다른-해시")));

        assertThatThrownBy(() -> service.increase(
                request("PO_RECEIPT:8", SourceType.PURCHASE_ORDER, line(SKU, WH, 10))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.IDEMPOTENCY_KEY_REUSED));

        verifyNoInteractions(stockRepository, movementRepository);
    }

    @Test
    @DisplayName("삽입은 충돌했는데 명령을 못 찾으면(처리 중 롤백 등) CONCURRENT_MODIFICATION")
    void conflictButCommandMissing_isConcurrentModification() {
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("PO_RECEIPT:9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.increase(
                request("PO_RECEIPT:9", SourceType.PURCHASE_ORDER, line(SKU, WH, 1))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.CONCURRENT_MODIFICATION));
    }

    // ---------- 창고 검증 ----------

    @Test
    @DisplayName("없는 창고: WAREHOUSE_NOT_FOUND, 재고는 잠그지 않는다")
    void unknownWarehouse() {
        givenNewCommand();
        when(warehouseRepository.findByCode("WH-NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.increase(
                request("PO_RECEIPT:10", SourceType.PURCHASE_ORDER, line(SKU, "WH-NOPE", 1))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.WAREHOUSE_NOT_FOUND));

        verifyNoInteractions(stockRepository, movementRepository);
    }

    @Test
    @DisplayName("비활성 창고: INACTIVE_WAREHOUSE, 재고는 잠그지 않는다")
    void inactiveWarehouse() {
        givenNewCommand();
        givenWarehouse("WH-BR-016", false);

        assertThatThrownBy(() -> service.increase(
                request("PO_RECEIPT:11", SourceType.PURCHASE_ORDER, line(SKU, "WH-BR-016", 1))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INACTIVE_WAREHOUSE));

        verifyNoInteractions(stockRepository, movementRepository);
    }

    // ---------- 명령 조회 ----------

    @Test
    @DisplayName("명령 조회: 없으면 STOCK_COMMAND_NOT_COMMITTED")
    void getCommand_notCommitted() {
        when(commandRepository.existsById("NOPE:1")).thenReturn(false);

        assertThatThrownBy(() -> service.getCommand("NOPE:1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.STOCK_COMMAND_NOT_COMMITTED));
    }

    @Test
    @DisplayName("명령 조회: 있으면 저장된 이력으로 응답을 만든다")
    void getCommand_committed() {
        StockMovement movement = StockMovement.ofCommand("SO_SHIPMENT:9", SKU, null, WH, MovementType.OUTBOUND,
                -5, 45, SourceType.SALES_ORDER, "SO-9", "HQ002", OffsetDateTime.now(clock));
        ReflectionTestUtils.setField(movement, "id", 7L);
        when(commandRepository.existsById("SO_SHIPMENT:9")).thenReturn(true);
        when(movementRepository.findByCommandIdOrderByIdAsc("SO_SHIPMENT:9")).thenReturn(List.of(movement));

        StockCommandResponse response = service.getCommand("SO_SHIPMENT:9");

        assertThat(response.movementIds()).containsExactly(7L);
        assertThat(response.stocks()).singleElement()
                .satisfies(s -> assertThat(s.currentQuantity()).isEqualTo(45));
    }

    // ---------- 보조 ----------

    private StockCommand storedCommand(String commandId, String hash) {
        StockCommand command = org.springframework.beans.BeanUtils.instantiateClass(StockCommand.class);
        ReflectionTestUtils.setField(command, "commandId", commandId);
        ReflectionTestUtils.setField(command, "requestHash", hash);
        ReflectionTestUtils.setField(command, "createdAt", OffsetDateTime.now(clock));
        return command;
    }

    /** 최초 응답에 해당하는 이력 엔티티를 다시 만든다 (replay 시 저장소가 돌려줄 값) */
    private StockMovement savedMovementsOf(StockCommandResponse first) {
        StockMovement m = StockMovement.ofCommand("PO_RECEIPT:7", SKU, null, WH, MovementType.INBOUND, 10,
                first.stocks().get(0).currentQuantity(), SourceType.PURCHASE_ORDER, "SRC-PO_RECEIPT:7",
                "HQ002", OffsetDateTime.now(clock));
        ReflectionTestUtils.setField(m, "id", first.movementIds().get(0));
        return m;
    }
}
