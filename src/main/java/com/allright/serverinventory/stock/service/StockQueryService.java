package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.dto.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.StockResponse;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.allright.serverinventory.stock.exception.StockErrorCode.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockQueryService {

    private final WarehouseRepository warehouseRepository;
    private final StockRepository stockRepository;
    private final ItemClient itemClient;

    public StockAvailabilityResponse getAvailability(StockAvailabilityRequest request) {
        String warehouseCode = request.warehouseCode();
        validateWarehouse(warehouseCode);

        // 중복 SKU는 제거하고 요청 순서는 유지
        LinkedHashSet<String> skus = new LinkedHashSet<>(request.skus());

        Map<String, Stock> stockBySku = stockRepository
                .findByWarehouseCodeAndSkuIn(warehouseCode, skus).stream()
                .collect(Collectors.toMap(Stock::getSku, Function.identity()));

        // 재고 행이 없는 SKU는 0으로 채움
        List<StockAvailabilityResponse.Item> items = skus.stream()
                .map(sku -> {
                    Stock stock = stockBySku.get(sku);
                    return stock != null
                            ? StockAvailabilityResponse.Item.from(stock)
                            : StockAvailabilityResponse.Item.empty(sku);
                })
                .toList();

        return new StockAvailabilityResponse(warehouseCode, items);
    }

    private void validateWarehouse(String warehouseCode) {
        if (!findWarehouse(warehouseCode).isActive()) {
            throw new BusinessException(INACTIVE_WAREHOUSE);
        }
    }

    public StockResponse getStock(String sku, String warehouseCode, Tenancy tenancy) {
        // 소속 밖 창고는 존재 여부를 드러내지 않도록 없는 창고와 같이 응답
        if (!tenancy.canAccess(warehouseCode)) {
            throw new BusinessException(WAREHOUSE_NOT_FOUND);
        }
        // 비활성 창고도 기존 재고는 조회할 수 있음
        Warehouse warehouse = findWarehouse(warehouseCode);
        // 지점의 소속 코드가 본사 창고로 잘못 저장돼 있어도 본사 재고는 보이지 않게 함
        if (tenancy.isBranch() && warehouse.getType() != WarehouseType.BRANCH) {
            throw new BusinessException(WAREHOUSE_NOT_FOUND);
        }
        ItemInfo item = itemClient.lookup(List.of(sku)).get(sku);

        Stock stock = stockRepository.findBySkuAndWarehouseCode(sku, warehouseCode)
                .orElseGet(() -> emptyStock(sku, warehouseCode, item));

        return StockResponse.of(stock, warehouse, item, effectiveSafetyStock(stock, item));
    }

    // 창고별 설정이 있으면 그 값, 없으면 부품 기본값
    private Integer effectiveSafetyStock(Stock stock, ItemInfo item) {
        if (stock.getSafetyStockOverride() != null) {
            return stock.getSafetyStockOverride();
        }
        if (item != null) {
            return item.safetyStock();
        }
        return null;
    }

    // 재고 행이 없으면 수량 0의 스냅샷(version 0)을 돌려줌. 없는 부품이면 404
    private Stock emptyStock(String sku, String warehouseCode, ItemInfo item) {
        if (item == null) {
            throw new BusinessException(ITEM_NOT_FOUND);
        }
        return Stock.of(sku, warehouseCode, 0, 0, null);
    }

    private Warehouse findWarehouse(String warehouseCode) {
        return warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
    }
}
