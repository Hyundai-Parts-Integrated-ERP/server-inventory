package com.allright.serverinventory.stock;

import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;

import java.util.List;
import java.util.UUID;

/** 테스트마다 고유한 창고·명령 ID를 만들어 서로 간섭하지 않게 하는 도우미 */
public final class StockTestSupport {

    public static final String SKU = "TEST-SKU-001";
    public static final String SKU_B = "TEST-SKU-002";

    private StockTestSupport() {
    }

    public static String uniqueId(String prefix) {
        return prefix + ":" + UUID.randomUUID().toString().substring(0, 8);
    }

    public static Warehouse newWarehouse(WarehouseRepository repository, boolean active) {
        String code = "WH-T-" + UUID.randomUUID().toString().substring(0, 8);
        return repository.save(Warehouse.of(code, "테스트창고 " + code, WarehouseType.HQ, "테스트 주소", null, active));
    }

    public static Stock newStock(StockRepository repository, String sku, String warehouseCode,
                                 int current, int reserved) {
        return repository.save(Stock.of(sku, warehouseCode, current, reserved, null));
    }

    public static StockCommandRequest.Line line(String sku, String warehouseCode, int quantity) {
        return new StockCommandRequest.Line(sku, warehouseCode, quantity);
    }

    public static StockCommandRequest request(String commandId, SourceType sourceType,
                                              StockCommandRequest.Line... lines) {
        return new StockCommandRequest(commandId, sourceType, "SRC-" + commandId, "HQ002", List.of(lines));
    }
}
