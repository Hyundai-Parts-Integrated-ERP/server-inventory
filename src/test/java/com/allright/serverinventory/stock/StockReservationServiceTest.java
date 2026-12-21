package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.*;
import com.allright.serverinventory.stock.event.StockDecreasedEvent;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.dto.response.StockCommandResponse;
import com.allright.serverinventory.stock.dto.response.StockReservationResponse;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static com.allright.serverinventory.stock.StockTestSupport.line;
import static com.allright.serverinventory.stock.StockTestSupport.request;
import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockReservationServiceTest {

    private static final String WH = "WH-HQ-001";
    private static final String SKU = "SKU-A";
    private static final String SKU_B = "SKU-B";

    @Mock
    WarehouseRepository warehouseRepository;

    @Mock
    StockRepository stockRepository;

    @Mock
    StockMovementRepository movementRepository;

    @Mock
    StockCommandRepository commandRepository;

    @Mock
    ItemClient itemClient;

    @Mock
    ApplicationEventPublisher eventPublisher;

    @Captor
    ArgumentCaptor<List<StockMovement>> movementsCaptor;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"),
            ZoneId.of("Asia/Seoul"));
    private StockCommandService service;

    @BeforeEach
    void setUp() {
        service = new StockCommandService(
                warehouseRepository, stockRepository, movementRepository, commandRepository,
                clock, itemClient, eventPublisher);
    }

    private void givenNewCommand() {
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(1);
    }

    private void givenActiveWarehouse() {
        when(warehouseRepository.findByCode(WH))
                .thenReturn(Optional.of(Warehouse.of(WH,
                        "창고",
                        WarehouseType.HQ,
                        "주소",
                        null,
                        true)));
    }

    private Stock givenLockedStock(String sku, int current, int reserved) {
        Stock stock = Stock.of(sku, WH, current, reserved, null);
        when(stockRepository.findForUpdate(sku, WH)).thenReturn(Optional.of(stock));
        return stock;
    }

    private void givenSaveAssignsIds() {
        AtomicLong ids = new AtomicLong(100);
        when(movementRepository.saveAll(anyList())).thenAnswer(invocation -> {
            List<StockMovement> saved = invocation.getArgument(0);
            saved.forEach(m -> ReflectionTestUtils.setField(m, "id", ids.incrementAndGet()));
            return saved;
        });
    }

    @Test
    @DisplayName("예약: 현재고는 그대로 두고 예약 수량을 늘린다")
    void reserve_increasesReservedQuantity() {
        givenNewCommand();
        givenActiveWarehouse();
        Stock stock = givenLockedStock(SKU, 100, 10);

        StockReservationResponse response = service.reserve(
                request("SO_RESERVE:SO-1", SourceType.SALES_ORDER, line(SKU, WH, 20)));

        assertThat(stock.getCurrentQuantity()).isEqualTo(100);
        assertThat(stock.getReservedQuantity()).isEqualTo(30);
        assertThat(response.stocks()).containsExactly(
                new StockReservationResponse.StockView(SKU, WH, 100, 30, 70));
    }

    @Test
    @DisplayName("예약: 가용 재고가 부족한 라인이 있으면 전부 거부한다")
    void reserve_insufficient_rejectsAll() {
        givenNewCommand();
        givenActiveWarehouse();
        Stock enough = givenLockedStock(SKU, 10, 0);
        givenLockedStock(SKU_B, 18, 8); // 가용 10

        assertThatThrownBy(() -> service.reserve(request("SO_RESERVE:SO-2", SourceType.SALES_ORDER,
                line(SKU, WH, 1), line(SKU_B, WH, 11))))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INSUFFICIENT_STOCK);
                    assertThat(e.getErrors()).singleElement().satisfies(v -> {
                        assertThat(v.field()).isEqualTo(SKU_B + "@" + WH);
                        assertThat(v.reason()).isEqualTo("가용 10, 요청 11");
                    });
                });

        assertThat(enough.getReservedQuantity()).isZero();
    }

    @Test
    @DisplayName("예약: 같은 commandId로 다시 요청하면 예약을 더하지 않는다")
    void reserve_replay_doesNotReserveTwice() {
        givenNewCommand();
        givenActiveWarehouse();
        Stock stock = givenLockedStock(SKU, 100, 10);
        StockCommandRequest request = request("SO_RESERVE:SO-3", SourceType.SALES_ORDER, line(SKU, WH, 20));
        service.reserve(request);

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(commandRepository).insertIfAbsent(eq("SO_RESERVE:SO-3"), hash.capture(), any());
        StockCommand stored = mock(StockCommand.class);
        when(stored.getRequestHash()).thenReturn(hash.getValue());
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("SO_RESERVE:SO-3")).thenReturn(Optional.of(stored));
        when(stockRepository.findBySkuAndWarehouseCode(SKU, WH)).thenReturn(Optional.of(stock));

        StockReservationResponse replay = service.reserve(request);

        assertThat(stock.getReservedQuantity()).isEqualTo(30);
        assertThat(replay.stocks()).containsExactly(
                new StockReservationResponse.StockView(SKU, WH, 100, 30, 70));
    }

    @Test
    @DisplayName("예약: 같은 commandId에 다른 본문이면 거부한다")
    void reserve_replayWithDifferentBody_isRejected() {
        StockCommand stored = mock(StockCommand.class);
        when(stored.getRequestHash()).thenReturn("다른-해시");
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("SO_RESERVE:SO-4")).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.reserve(
                request("SO_RESERVE:SO-4", SourceType.SALES_ORDER, line(SKU, WH, 1))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.IDEMPOTENCY_KEY_REUSED));

        verifyNoInteractions(stockRepository);
    }

    @Test
    @DisplayName("해제: 현재고는 그대로 두고 예약 수량을 줄인다")
    void release_decreasesReservedQuantity() {
        givenNewCommand();
        Stock stock = givenLockedStock(SKU, 100, 30);

        service.release(request("SO_RELEASE:SO-1", SourceType.SALES_ORDER, line(SKU, WH, 20)));

        assertThat(stock.getCurrentQuantity()).isEqualTo(100);
        assertThat(stock.getReservedQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("해제: 예약 수량보다 많이 해제하는 라인이 있으면 전부 거부한다")
    void release_exceedingReserved_rejectsAll() {
        givenNewCommand();
        Stock enough = givenLockedStock(SKU, 10, 5);
        givenLockedStock(SKU_B, 10, 3);

        assertThatThrownBy(() -> service.release(request("SO_RELEASE:SO-2", SourceType.SALES_ORDER,
                line(SKU, WH, 1), line(SKU_B, WH, 4))))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INSUFFICIENT_RESERVED_STOCK);
                    assertThat(e.getErrors()).singleElement()
                            .satisfies(v -> assertThat(v.reason()).isEqualTo("예약 3, 요청 4"));
                });
        assertThat(enough.getReservedQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("해제: 같은 commandId로 다시 요청하면 더 줄이지 않는다")
    void release_replay_doesNotReleaseTwice() {
        givenNewCommand();
        Stock stock = givenLockedStock(SKU, 100, 30);
        StockCommandRequest request = request("SO_RELEASE:SO-3", SourceType.SALES_ORDER, line(SKU, WH, 20));
        service.release(request);

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(commandRepository).insertIfAbsent(eq("SO_RELEASE:SO-3"), hash.capture(), any());
        StockCommand stored = mock(StockCommand.class);
        when(stored.getRequestHash()).thenReturn(hash.getValue());
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("SO_RELEASE:SO-3")).thenReturn(Optional.of(stored));
        when(stockRepository.findBySkuAndWarehouseCode(SKU, WH)).thenReturn(Optional.of(stock));

        service.release(request);

        assertThat(stock.getReservedQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("예약분 출고: 현재고와 예약 수량을 함께 줄이고 OUTBOUND 이력을 남긴다")
    void shipReserved_decreasesCurrentAndReserved() {
        givenNewCommand();
        givenActiveWarehouse();
        Stock stock = givenLockedStock(SKU, 100, 30);
        givenSaveAssignsIds();

        when(itemClient.lookup(List.of(SKU))).thenReturn(Map.of(
                SKU, new ItemInfo(SKU, "부품 A", "분류", "BOX", 10, true)));

        StockCommandResponse response = service.shipReserved(
                request("SO_SHIPMENT:SO-1", SourceType.SALES_ORDER, line(SKU, WH, 20)));

        assertThat(stock.getCurrentQuantity()).isEqualTo(80);
        assertThat(stock.getReservedQuantity()).isEqualTo(10);
        assertThat(response.movementIds()).containsExactly(101L);
        verify(movementRepository).saveAll(movementsCaptor.capture());
        assertThat(movementsCaptor.getValue()).singleElement().satisfies(m -> {
            assertThat(m.getType()).isEqualTo(MovementType.OUTBOUND);
            assertThat(m.getQuantity()).isEqualTo(-20);
            assertThat(m.getBalanceAfter()).isEqualTo(80);
            assertThat(m.getUnitAtMovement()).isEqualTo("BOX");
        });
    }

    @Test
    @DisplayName("예약분 출고: 줄어든 현재고를 재고 감소 이벤트로 발행한다")
    void shipReserved_publishesDecreasedEvent() {
        givenNewCommand();
        givenActiveWarehouse();
        givenLockedStock(SKU, 100, 30);
        givenSaveAssignsIds();

        service.shipReserved(request("SO_SHIPMENT:SO-4", SourceType.SALES_ORDER, line(SKU, WH, 20)));

        ArgumentCaptor<StockDecreasedEvent> event = ArgumentCaptor.forClass(StockDecreasedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().lines()).containsExactly(
                new StockDecreasedEvent.Line(SKU, WH, 100, 80, null, 101L));
    }

    @Test
    @DisplayName("예약분 출고: 예약이나 현재고가 부족한 라인이 있으면 전부 거부한다")
    void shipReserved_insufficient_rejectsAll() {
        givenNewCommand();
        givenActiveWarehouse();
        Stock enough = givenLockedStock(SKU, 100, 30);
        givenLockedStock(SKU_B, 100, 3); // 예약 부족
        givenLockedStock("SKU-C", 5, 10); // 현재고 부족

        assertThatThrownBy(() -> service.shipReserved(request("SO_SHIPMENT:SO-2", SourceType.SALES_ORDER,
                line(SKU, WH, 10), line(SKU_B, WH, 4), line("SKU-C", WH, 8))))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.INSUFFICIENT_RESERVED_STOCK);
                    assertThat(e.getErrors()).extracting(v -> v.reason())
                            .containsExactly("예약 3, 현재고 100, 요청 4", "예약 10, 현재고 5, 요청 8");
                });

        assertThat(enough.getCurrentQuantity()).isEqualTo(100);
        assertThat(enough.getReservedQuantity()).isEqualTo(30);
        verifyNoInteractions(movementRepository);
    }

    @Test
    @DisplayName("예약분 출고: 같은 commandId로 다시 요청하면 더 줄이지 않는다")
    void shipReserved_replay_doesNotShipTwice() {
        givenNewCommand();
        givenActiveWarehouse();
        Stock stock = givenLockedStock(SKU, 100, 30);
        givenSaveAssignsIds();
        StockCommandRequest request = request("SO_SHIPMENT:SO-3", SourceType.SALES_ORDER, line(SKU, WH, 10));
        StockCommandResponse first = service.shipReserved(request);

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(commandRepository).insertIfAbsent(eq("SO_SHIPMENT:SO-3"), hash.capture(), any());
        verify(movementRepository).saveAll(movementsCaptor.capture());
        StockCommand stored = mock(StockCommand.class);
        when(stored.getRequestHash()).thenReturn(hash.getValue());
        when(commandRepository.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);
        when(commandRepository.findById("SO_SHIPMENT:SO-3")).thenReturn(Optional.of(stored));
        when(movementRepository.findByCommandIdOrderByIdAsc("SO_SHIPMENT:SO-3"))
                .thenReturn(movementsCaptor.getValue());

        StockCommandResponse replay = service.shipReserved(request);

        assertThat(stock.getCurrentQuantity()).isEqualTo(90);
        assertThat(stock.getReservedQuantity()).isEqualTo(20);
        assertThat(replay).isEqualTo(first);
    }
}
