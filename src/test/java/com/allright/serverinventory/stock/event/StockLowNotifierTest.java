package com.allright.serverinventory.stock.event;

import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.notification.client.NotificationClient;
import com.allright.serverinventory.notification.client.NotificationRequest;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockLowNotifierTest {

    static final String SKU = "BAT-12V-60";
    static final String SKU_B = "BRK-PAD-01";
    static final String BR_WH = "WH-BR-001";
    static final String HQ_WH = "WH-HQ-001";

    @Mock
    ItemClient itemClient;
    @Mock
    WarehouseRepository warehouseRepository;
    @Mock
    NotificationClient notificationClient;

    StockLowNotifier notifier;

    @BeforeEach
    void setUp() {
        notifier = new StockLowNotifier(itemClient, warehouseRepository, notificationClient);
        // 부품 기본 안전재고는 8
        lenient().when(itemClient.lookup(any())).thenReturn(Map.of(
                SKU, new ItemInfo(SKU, "배터리 12V 60Ah", "전장", "EA", 8, true),
                SKU_B, new ItemInfo(SKU_B, "브레이크 패드", "제동", "SET", 8, true)));
        lenient().when(warehouseRepository.findByCode(BR_WH)).thenReturn(Optional.of(
                Warehouse.of(BR_WH, "서울 강남지점", WarehouseType.BRANCH, "서울", HQ_WH, true)));
        lenient().when(warehouseRepository.findByCode(HQ_WH)).thenReturn(Optional.of(
                Warehouse.of(HQ_WH, "서울 창고", WarehouseType.HQ, "서울", null, true)));
    }

    private StockDecreasedEvent event(StockDecreasedEvent.Line... lines) {
        return new StockDecreasedEvent("BR001", "trace-1", List.of(lines));
    }

    private StockDecreasedEvent.Line line(String sku, String warehouseCode, int before, int after, Integer override) {
        return new StockDecreasedEvent.Line(sku, warehouseCode, before, after, override, 10235L);
    }

    @Test
    @DisplayName("안전재고 이상에서 미만으로 내려가면 지점 직원에게 STOCK_LOW를 보낸다")
    void becameLow_publishesToBranch() {
        notifier.onStockDecreased(event(line(SKU, BR_WH, 9, 5, null)));

        ArgumentCaptor<NotificationRequest> request = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationClient).publish(request.capture(), eq("BR001"), eq("trace-1"));
        assertThat(request.getValue()).isEqualTo(new NotificationRequest(
                "STOCK_LOW", "HIGH",
                new NotificationRequest.Recipients(List.of("BRANCH_MANAGER", "BRANCH_STAFF"), BR_WH),
                "재고 부족", "배터리 12V 60Ah\n현재 5 EA · 안전재고 8 EA",
                "STOCK", SKU, List.of("INAPP"),
                "inventory:stock-low:WH-BR-001:BAT-12V-60:10235"));
    }

    @Test
    @DisplayName("이미 안전재고 미만이던 재고가 더 줄면 다시 보내지 않는다")
    void alreadyLow_doesNotPublish() {
        notifier.onStockDecreased(event(line(SKU, BR_WH, 7, 5, null)));

        verifyNoInteractions(notificationClient);
    }

    @Test
    @DisplayName("창고별 기준 설정값이 있으면 부품 기본값 대신 그 값으로 판단한다")
    void override_usedAsSafetyStock() {
        // 기본값 8로는 9 -> 5가 미만 진입이지만, 설정값 5로는 아직 미만이 아님
        notifier.onStockDecreased(event(line(SKU, BR_WH, 9, 5, 5), line(SKU_B, BR_WH, 20, 10, 15)));

        ArgumentCaptor<NotificationRequest> request = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationClient).publish(request.capture(), anyString(), anyString());
        assertThat(request.getValue().sourceNo()).isEqualTo(SKU_B);
        assertThat(request.getValue().body()).isEqualTo("브레이크 패드\n현재 10 SET · 안전재고 15 SET");
    }

    @Test
    @DisplayName("본사 창고는 본사 직원에게 보낸다")
    void hqWarehouse_publishesToHq() {
        notifier.onStockDecreased(event(line(SKU, HQ_WH, 8, 0, null)));

        ArgumentCaptor<NotificationRequest> request = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationClient).publish(request.capture(), anyString(), anyString());
        assertThat(request.getValue().recipients())
                .isEqualTo(new NotificationRequest.Recipients(List.of("HQ_MANAGER", "HQ_STAFF"), "HQ"));
    }

    @Test
    @DisplayName("한 라인의 알림이 실패해도 다음 라인은 보내고 예외를 밖으로 던지지 않는다")
    void oneLineFails_continuesOthers() {
        doThrow(new IllegalStateException("Notification 장애"))
                .when(notificationClient).publish(any(), anyString(), anyString());

        assertThatCode(() -> notifier.onStockDecreased(
                event(line(SKU, BR_WH, 9, 5, null), line(SKU_B, BR_WH, 9, 5, null))))
                .doesNotThrowAnyException();

        verify(notificationClient, times(2)).publish(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("부품 정보 조회가 실패하면 알림 없이 끝낸다")
    void itemLookupFails_skips() {
        when(itemClient.lookup(any())).thenThrow(new IllegalStateException("Item 장애"));

        assertThatCode(() -> notifier.onStockDecreased(event(line(SKU, BR_WH, 9, 5, null))))
                .doesNotThrowAnyException();

        verifyNoInteractions(notificationClient);
    }
}
