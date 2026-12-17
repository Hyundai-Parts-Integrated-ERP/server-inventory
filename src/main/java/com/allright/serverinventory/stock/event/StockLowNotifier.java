package com.allright.serverinventory.stock.event;

import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.notification.client.NotificationClient;
import com.allright.serverinventory.notification.client.NotificationRequest;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockLowNotifier {

    private final ItemClient itemClient;
    private final WarehouseRepository warehouseRepository;
    private final NotificationClient notificationClient;

    // 커밋된 변경만 알리고, 별도 스레드에서 보내 알림 지연·실패가 재고 처리 응답에 번지지 않게 함
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStockDecreased(StockDecreasedEvent event) {
        Map<String, ItemInfo> items;
        try {
            items = itemClient.lookup(event.lines().stream().map(StockDecreasedEvent.Line::sku).toList());
        } catch (RuntimeException e) {
            log.warn("재고 부족 알림 생략: 부품 정보 조회 실패 traceId={}", event.traceId(), e);
            return;
        }

        // 한 라인의 실패가 다른 라인 알림을 막지 않게 라인마다 따로 처리
        for (StockDecreasedEvent.Line line : event.lines()) {
            try {
                notifyIfBecameLow(line, items.get(line.sku()), event);
            } catch (RuntimeException e) {
                log.warn("재고 부족 알림 실패 sku={} warehouseCode={} movementId={} traceId={}",
                        line.sku(), line.warehouseCode(), line.movementId(), event.traceId(), e);
            }
        }
    }

    private void notifyIfBecameLow(StockDecreasedEvent.Line line, ItemInfo item, StockDecreasedEvent event) {
        if (item == null) {
            return;
        }
        int safetyStock = line.safetyStockOverride() != null ? line.safetyStockOverride() : item.safetyStock();

        // 이미 안전재고 미만이던 재고가 더 줄 때마다 알리면 같은 알림이 반복되므로, 미만으로 넘어가는 순간만 알림
        boolean becameLow = line.beforeQuantity() >= safetyStock && line.afterQuantity() < safetyStock;
        if (!becameLow) {
            return;
        }
        Warehouse warehouse = warehouseRepository.findByCode(line.warehouseCode()).orElse(null);
        if (warehouse == null) {
            return;
        }

        notificationClient.publish(new NotificationRequest(
                "STOCK_LOW",
                "HIGH",
                recipientsOf(warehouse),
                "재고 부족",
                "%s\n현재 %d %s · 안전재고 %d %s".formatted(
                        item.name(), line.afterQuantity(), item.unit(), safetyStock, item.unit()),
                "STOCK",
                line.sku(),
                List.of("INAPP"),
                // 이동 이력 하나에 알림 하나. 재시도해도 Notification이 같은 키를 한 번만 저장함
                "inventory:stock-low:%s:%s:%d".formatted(line.warehouseCode(), line.sku(), line.movementId())
        ), event.performedBy(), event.traceId());
    }

    // 창고를 관리하는 소속에게만 보냄. 본사 창고는 본사, 지점 창고는 그 지점 직원
    private NotificationRequest.Recipients recipientsOf(Warehouse warehouse) {
        if (warehouse.getType() == WarehouseType.HQ) {
            return new NotificationRequest.Recipients(List.of("HQ_MANAGER", "HQ_STAFF"), "HQ");
        }
        return new NotificationRequest.Recipients(
                List.of("BRANCH_MANAGER", "BRANCH_STAFF"), warehouse.getCode());
    }
}
