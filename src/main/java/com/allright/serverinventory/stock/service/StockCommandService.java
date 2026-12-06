package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockCommand;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.StockCommandRequest;
import com.allright.serverinventory.stock.dto.StockCommandResponse;
import com.allright.serverinventory.stock.dto.StockResponse;
import com.allright.serverinventory.stock.dto.StockThresholdRequest;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockCommandRepository;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;

import static com.allright.serverinventory.stock.domain.MovementType.INBOUND;
import static com.allright.serverinventory.stock.domain.MovementType.OUTBOUND;
import static com.allright.serverinventory.stock.exception.StockErrorCode.*;

@Service
@RequiredArgsConstructor
public class StockCommandService {

    private final WarehouseRepository warehouseRepository;
    private final StockRepository stockRepository;
    private final StockMovementRepository movementRepository;
    private final StockCommandRepository commandRepository;
    private final Clock clock;
    private final ItemClient itemClient;

    private enum Direction { INCREASE, DECREASE }
    private record Key(String sku, String warehouseCode) {}

    @Transactional
    public StockCommandResponse increase(StockCommandRequest request) {
        return apply(request, Direction.INCREASE);
    }

    @Transactional
    public StockCommandResponse decrease(StockCommandRequest request) {
        return apply(request, Direction.DECREASE);
    }

    @Transactional(readOnly = true)
    public StockCommandResponse getCommand(String commandId) {
        if (!commandRepository.existsById(commandId)) {
            throw new BusinessException(STOCK_COMMAND_NOT_COMMITTED);
        }
        return responseOf(commandId);
    }

    @Transactional
    public StockResponse updateThresholds(String sku, String warehouseCode, StockThresholdRequest request) {
        if (!request.isSafetyStockOverrideProvided() && !request.isExcessThresholdProvided()) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation("body", "변경할 기준을 하나 이상 보내야 합니다.")));
        }

        // 비활성 창고도 기준 설정은 허용
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
        ItemInfo item = itemClient.lookup(List.of(sku)).get(sku);
        if (item == null) {
            throw new BusinessException(ITEM_NOT_FOUND);
        }

        // 행이 없으면 수량 0으로 만든 뒤 잠금. 검증에 실패하면 롤백되어 행도 남지 않음
        stockRepository.insertIfAbsent(sku, warehouseCode);
        Stock stock = stockRepository.findForUpdate(sku, warehouseCode)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

        stock.changeThresholds(request.isSafetyStockOverrideProvided(),
                request.getSafetyStockOverride(),
                request.isExcessThresholdProvided(),
                request.getExcessThreshold());

        int safetyStock = stock.getSafetyStockOverride() != null
                ? stock.getSafetyStockOverride()
                : item.safetyStock();
        if (stock.getExcessThreshold() != null && stock.getExcessThreshold() < safetyStock) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation("excessThreshold", "과잉 기준은 안전재고 이상이어야 합니다.")));
        }

        // version 증가를 응답에 담기 위해 바로 반영
        Stock saved = stockRepository.saveAndFlush(stock);
        return StockResponse.of(saved, warehouse, item, safetyStock);
    }

    private StockCommandResponse apply(StockCommandRequest request, Direction direction) {
        // 같은 SKU·창고 라인은 합치고, 항상 같은 순서로 잠궈 데드락을 막음
        Map<Key, Integer> lines = new TreeMap<>(
                Comparator.comparing(Key::sku).thenComparing(Key::warehouseCode));
        for (StockCommandRequest.Line line : request.lines()) {
            lines.merge(new Key(line.sku(), line.warehouseCode()), line.quantity(), Integer::sum);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        String hash = hashOf(request, direction, lines);

        // 이미 처리된 명령이면 재처리 없이 이전 결과를 반환
        if (commandRepository.insertIfAbsent(request.commandId(), hash, now) == 0) {
            StockCommand existing = commandRepository.findById(request.commandId())
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
            if (!existing.getRequestHash().equals(hash)) { // 이미 처리된 명령이지만, 본문이 다른 경우 멱등성 에러
                throw new BusinessException(StockErrorCode.IDEMPOTENCY_KEY_REUSED);
            }
            return responseOf(request.commandId());
        }

        lines.keySet().stream().map(Key::warehouseCode).distinct().forEach(this::validateWarehouse);

        // 정렬된 순서로 모든 재고 행을 잠금
        Map<Key, Stock> stocks = new LinkedHashMap<>();
        for (Key key : lines.keySet()) {
            if (direction == Direction.INCREASE) {
                stockRepository.insertIfAbsent(key.sku(), key.warehouseCode());
            }
            stocks.put(key, stockRepository.findForUpdate(key.sku(), key.warehouseCode()).orElse(null));
        }

        // 차감이면 부족한 라인을 전부 모아서 한 번에 알림
        if (direction == Direction.DECREASE) {
            List<ErrorResponse.FieldViolation> shortages = new ArrayList<>();
            lines.forEach((key, quantity) -> {
                Stock stock = stocks.get(key);
                int available = (stock == null) ? 0 : stock.availableQuantity();
                if (available < quantity) {
                    shortages.add(new ErrorResponse.FieldViolation(
                            key.sku() + "@" + key.warehouseCode(),
                            "가용 " + available + ", 요청 " + quantity));
                }
            });
            if (!shortages.isEmpty()) {
                throw new BusinessException(INSUFFICIENT_STOCK, shortages);
            }
        }

        // 반영 + 이력 생성
        List<StockMovement> movements = new ArrayList<>();
        lines.forEach((key, quantity) -> {
            Stock stock = stocks.get(key);
            MovementType type;
            int signed;
            if (direction == Direction.INCREASE) {
                stock.increase(quantity, now);
                type = INBOUND;
                signed = quantity;
            } else {
                stock.decrease(quantity, now);
                type = OUTBOUND;
                signed = -quantity;
            }
            movements.add(StockMovement.ofCommand(
                    request.commandId(), key.sku(), key.warehouseCode(), type, signed,
                    stock.getCurrentQuantity(), request.sourceType(), request.sourceNo(),
                    request.performedBy(), now));
        });

        return StockCommandResponse.from(movementRepository.saveAll(movements));
    }

    private void validateWarehouse(String code) {
        Warehouse warehouse = warehouseRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
        if (!warehouse.isActive()) {
            throw new BusinessException(INACTIVE_WAREHOUSE);
        }
    }

    private StockCommandResponse responseOf(String commandId) {
        return StockCommandResponse.from(movementRepository.findByCommandIdOrderByIdAsc(commandId));
    }

    private String hashOf(StockCommandRequest request, Direction direction, Map<Key, Integer> lines) {
        StringBuilder sb = new StringBuilder()
                .append(direction).append('|')
                .append(request.sourceType()).append('|')
                .append(request.sourceNo()).append('|')
                .append(request.performedBy());
        lines.forEach((k, q) -> sb.append('|').append(k.sku()).append(',')
                .append(k.warehouseCode()).append(',').append(q));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
