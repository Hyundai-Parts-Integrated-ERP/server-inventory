package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.sales.client.SalesClient;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.StockSearchCondition;
import com.allright.serverinventory.stock.dto.StockSort;
import com.allright.serverinventory.stock.dto.request.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.response.MobileSummaryResponse;
import com.allright.serverinventory.stock.dto.response.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.response.StockItemDetailResponse;
import com.allright.serverinventory.stock.dto.response.StockResponse;
import com.allright.serverinventory.stock.dto.response.StockSummaryResponse;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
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
    private final StockMovementRepository movementRepository;
    private final SalesClient salesClient;
    private final Clock clock;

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

    public PageResponse<StockResponse> getStocks(StockSearchCondition condition,
                                                 StockSort sort,
                                                 PageQuery pageQuery,
                                                 Tenancy tenancy) {
        Map<String, Warehouse> warehouses = visibleWarehouses(condition.warehouseCodes(), tenancy);

        // status는 계산값이라 응답을 만든 뒤 거르고, 정렬과 페이지도 메모리에서 처리
        List<StockResponse> stocks = findStocks(warehouses, condition.keyword()).stream()
                .filter(s -> condition.statuses() == null || condition.statuses().isEmpty()
                        || condition.statuses().contains(s.status()))
                .sorted(sort.comparator())
                .toList();

        return PageResponse.of(stocks, pageQuery.page(), pageQuery.size());
    }

    public StockSummaryResponse getSummary(List<String> warehouseCodes, Tenancy tenancy) {
        Map<String, Warehouse> warehouses = visibleWarehouses(warehouseCodes, tenancy);
        List<StockResponse> stocks = findStocks(warehouses, null);

        long adjustments = warehouses.isEmpty() ? 0
                : movementRepository.countByTypeAndWarehouseCodeInAndOccurredAtGreaterThanEqual(
                MovementType.ADJUST, warehouses.keySet(), OffsetDateTime.now(clock).minusDays(7));

        return new StockSummaryResponse(
                countSku(stocks, null),
                countSku(stocks, StockStatus.LOW),
                countSku(stocks, StockStatus.OUT),
                adjustments);
    }

    public StockSummaryResponse getInternalSummary(String branchCode) {
        Tenancy tenancy = (branchCode == null || branchCode.isBlank())
                ? new Tenancy("HQ", "HQ")
                : new Tenancy("BRANCH", branchCode.trim());

        return getSummary(null, tenancy);
    }

    public MobileSummaryResponse getMobileSummary(Tenancy tenancy) {
        // 역할은 지점 직원인데 소속이 지점이 아니면 본사 창고가 보이므로 막음
        if (!tenancy.isBranch()) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        Map<String, Warehouse> warehouses = visibleWarehouses(null, tenancy);

        int lowStockSkuCount = countSku(findStocks(warehouses, null), StockStatus.LOW);

        List<StockMovement> movements = warehouses.isEmpty()
                ? List.of()
                : movementRepository.findTop5ByWarehouseCodeInOrderByOccurredAtDescIdDesc(warehouses.keySet());
        Map<String, ItemInfo> items = itemClient.lookup(
                movements.stream().map(StockMovement::getSku).distinct().toList());
        List<MobileSummaryResponse.RecentMovement> recentMovements = movements.stream()
                .map(m -> MobileSummaryResponse.RecentMovement.of(
                        m, items.containsKey(m.getSku()) ? items.get(m.getSku()).name() : null))
                .toList();

        // Sales 장애가 전체 실패로 번지지 않게 이 값만 null로 내려줌
        Integer awaitingReceiptCount = null;
        List<String> unavailableServices = new ArrayList<>();
        try {
            awaitingReceiptCount = salesClient.countAwaitingReceipt(tenancy.code());
        } catch (RuntimeException e) {
            unavailableServices.add("SALES");
        }

        return new MobileSummaryResponse(
                awaitingReceiptCount, lowStockSkuCount, recentMovements, unavailableServices);
    }

    // 재고와 최근 이동을 같은 시점에서 읽는다 (READ COMMITTED는 조회마다 시점이 달라짐)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StockItemDetailResponse getItemDetail(String sku, String warehouseCode, Tenancy tenancy) {
        ItemInfo item = itemClient.lookup(List.of(sku)).get(sku);
        if (item == null) {
            throw new BusinessException(ITEM_NOT_FOUND);
        }

        // warehouseCode를 보내면 그 창고만. 소속 밖 창고면 빈 결과 반환
        List<String> requested = (warehouseCode == null || warehouseCode.isBlank()) ? null : List.of(warehouseCode);
        Map<String, Warehouse> warehouses = visibleWarehouses(requested, tenancy);
        if (warehouses.isEmpty()) {
            return StockItemDetailResponse.of(item, List.of(), List.of());
        }

        List<StockItemDetailResponse.WarehouseStock> stocks = stockRepository
                .findBySkuAndWarehouseCodeInOrderByWarehouseCodeAsc(sku, warehouses.keySet()).stream()
                .map(stock -> StockItemDetailResponse.WarehouseStock.of(
                        stock, warehouses.get(stock.getWarehouseCode()), effectiveSafetyStock(stock, item)))
                .toList();

        // 이동 이력도 볼 수 있는 창고의 것만 조회
        List<StockItemDetailResponse.RecentMovement> movements = movementRepository
                .findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(sku, warehouses.keySet()).stream()
                .map(StockItemDetailResponse.RecentMovement::from)
                .toList();

        return StockItemDetailResponse.of(item, stocks, movements);
    }

    // keyword는 SKU 부분 일치 (대소문자 무시). 부품명 검색은 Item 서비스 연동 후 적용
    private List<StockResponse> findStocks(Map<String, Warehouse> warehouses, String keyword) {
        if (warehouses.isEmpty()) {
            return List.of();
        }
        String needle = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<Stock> stocks = stockRepository.findByWarehouseCodeIn(warehouses.keySet());

        // 부품명은 Item에만 있어서, 부품 정보를 먼저 한 번에 조회한 뒤 검색어로 거름
        Map<String, ItemInfo> items = itemClient.lookup(stocks.stream().map(Stock::getSku).distinct().toList());

        return stocks.stream()
                .filter(stock -> matches(stock.getSku(), items.get(stock.getSku()), needle))
                .map(stock -> {
                    ItemInfo item = items.get(stock.getSku());
                    return StockResponse.of(stock, warehouses.get(stock.getWarehouseCode()), item,
                            effectiveSafetyStock(stock, item));
                })
                .toList();
    }

    // SKU나 부품명 부분 일치. 부품 정보가 없으면 SKU로만 찾음
    private static boolean matches(String sku, ItemInfo item, String needle) {
        if (needle.isEmpty() || sku.toLowerCase(Locale.ROOT).contains(needle)) {
            return true;
        }
        return item != null && item.name() != null && item.name().toLowerCase(Locale.ROOT).contains(needle);
    }

    // 사용자가 볼 수 있는 창고 중 요청한 창고만. 소속 밖 창고를 요청하면 결과에서 빠짐
    private Map<String, Warehouse> visibleWarehouses(List<String> requested, Tenancy tenancy) {
        return warehouseRepository.findAll().stream()
                .filter(w -> w.isVisibleTo(tenancy))
                .filter(w -> requested == null || requested.isEmpty() || requested.contains(w.getCode()))
                .collect(Collectors.toMap(Warehouse::getCode, Function.identity()));
    }

    // status가 null이면 전체
    private int countSku(List<StockResponse> stocks, StockStatus status) {
        return (int) stocks.stream()
                .filter(s -> status == null || s.status() == status)
                .map(StockResponse::sku)
                .distinct()
                .count();
    }
}
