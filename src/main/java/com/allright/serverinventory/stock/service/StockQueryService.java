package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.dto.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.StockAvailabilityResponse;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.warehouse.domain.Warehouse;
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
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
        if (!warehouse.isActive()) {
            throw new BusinessException(INACTIVE_WAREHOUSE);
        }
    }
}
