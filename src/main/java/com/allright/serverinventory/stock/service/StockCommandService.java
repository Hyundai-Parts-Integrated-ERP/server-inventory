package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.*;
import com.allright.serverinventory.stock.dto.request.FieldInboundRequest;
import com.allright.serverinventory.stock.dto.request.FieldOutboundRequest;
import com.allright.serverinventory.stock.dto.request.StockAdjustmentRequest;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.dto.request.StockThresholdRequest;
import com.allright.serverinventory.stock.dto.response.FieldStockResponse;
import com.allright.serverinventory.stock.dto.response.StockAdjustmentResponse;
import com.allright.serverinventory.stock.dto.response.StockCommandResponse;
import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
import com.allright.serverinventory.stock.dto.response.StockReservationResponse;
import com.allright.serverinventory.stock.dto.response.StockResponse;
import com.allright.serverinventory.stock.event.StockDecreasedEvent;
import com.allright.serverinventory.stock.repository.StockCommandRepository;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockRepository;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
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
@Slf4j
@RequiredArgsConstructor
public class StockCommandService {

    private final WarehouseRepository warehouseRepository;
    private final StockRepository stockRepository;
    private final StockMovementRepository movementRepository;
    private final StockCommandRepository commandRepository;
    private final Clock clock;
    private final ItemClient itemClient;
    private final ApplicationEventPublisher eventPublisher;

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
        if (!request.isSafetyStockOverrideProvided()) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation("body", "safetyStockOverride를 보내야 합니다.")));
        }

        // 비활성 창고도 기준 설정은 허용
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
        ItemInfo item = itemClient.lookup(List.of(sku)).get(sku);
        if (item == null) {
            throw new BusinessException(ITEM_NOT_FOUND);
        }

        // 행이 없으면 수량 0으로 만든 뒤 잠금
        stockRepository.insertIfAbsent(sku, warehouseCode);
        Stock stock = stockRepository.findForUpdate(sku, warehouseCode)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

        stock.changeSafetyStockOverride(request.getSafetyStockOverride());

        int safetyStock = stock.getSafetyStockOverride() != null
                ? stock.getSafetyStockOverride()
                : item.safetyStock();

        // version 증가를 응답에 담기 위해 바로 반영
        Stock saved = stockRepository.saveAndFlush(stock);
        return StockResponse.of(saved, warehouse, item, safetyStock);
    }

    @Transactional
    public StockAdjustmentResponse adjust(String idempotencyKey, String employeeNumber, StockAdjustmentRequest request) {
        UUID key = parseIdempotencyKey(idempotencyKey);
        validateQuantity(request);

        Warehouse warehouse = warehouseRepository.findByCode(request.warehouseCode())
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
        ItemInfo item = itemClient.lookup(List.of(request.sku())).get(request.sku());
        if (item == null) {
            throw new BusinessException(ITEM_NOT_FOUND);
        }

        String commandId = "ADJUSTMENT:" + key;
        OffsetDateTime now = OffsetDateTime.now(clock);
        String hash = adjustmentHashOf(request, employeeNumber);

        // 이미 처리된 키면 재처리 없이 이전 이력을 반환 (재고는 현재 값)
        if (commandRepository.insertIfAbsent(commandId, hash, now) == 0) {
            StockCommand existing = commandRepository.findById(commandId)
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
            if (!existing.getRequestHash().equals(hash)) {
                throw new BusinessException(IDEMPOTENCY_KEY_REUSED);
            }
            StockMovement movement = movementRepository.findByCommandIdOrderByIdAsc(commandId).stream()
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
            Stock stock = stockRepository.findBySkuAndWarehouseCode(request.sku(), request.warehouseCode())
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
            return adjustmentResponseOf(stock, movement, warehouse, item);
        }

        if (!warehouse.isActive()) {
            throw new BusinessException(INACTIVE_WAREHOUSE);
        }
        if (!item.active()) {
            throw new BusinessException(INACTIVE_ITEM);
        }

        // 행이 없으면 수량 0으로 만든 뒤 잠금. 실패하면 롤백되어 행도 명령 기록도 남지 않음
        stockRepository.insertIfAbsent(request.sku(), request.warehouseCode());
        Stock stock = stockRepository.findForUpdate(request.sku(), request.warehouseCode())
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

        if (request.expectedVersion() != null && request.expectedVersion() != stock.getVersion()) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        int delta = switch (request.adjustmentType()) {
            case INCREASE -> request.quantity();
            case DECREASE -> -request.quantity();
            case PHYSICAL_COUNT -> request.quantity() - stock.getCurrentQuantity();
        };
        if (delta == 0) {
            throw new BusinessException(NO_STOCK_CHANGE);
        }
        // 현재고가 음수가 되는 요청은 기존 NEGATIVE_STOCK 오류를 유지함
        if (request.adjustmentType() == AdjustmentType.DECREASE
                && request.quantity() <= stock.getCurrentQuantity()
                && request.quantity() > stock.availableQuantity()) {
            throw new BusinessException(INSUFFICIENT_STOCK);
        }
        stock.adjust(delta, now);

        // version 증가를 응답에 담기 위해 바로 반영
        Stock saved = stockRepository.saveAndFlush(stock);

        // 번호는 시퀀스에서 받으므로 실패한 요청이 있으면 빈 번호가 생길 수 있음
        String sourceNo = "ADJ-%d-%04d".formatted(now.getYear(), movementRepository.nextAdjustmentNo());
        StockMovement movement = movementRepository.save(StockMovement.ofAdjustment(
                commandId, request.sku(), item.unit(), request.warehouseCode(), delta,
                saved.getCurrentQuantity(), sourceNo, request.reasonCode().name(), request.memo(),
                employeeNumber, now));
        if (delta < 0) {
            publishDecreased(employeeNumber, List.of(movement), Map.of(new Key(saved.getSku(), saved.getWarehouseCode()), saved));
        }

        return adjustmentResponseOf(saved, movement, warehouse, item);
    }

    @Transactional
    public FieldStockResponse fieldOutbound(String idempotencyKey, String employeeNumber,
                                            Tenancy tenancy, FieldOutboundRequest request) {
        UUID key = parseIdempotencyKey(idempotencyKey);
        if (request.usageReason() == UsageReason.OTHER && (request.memo() == null || request.memo().isBlank())) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation("memo", "사용 사유가 기타이면 메모가 필요합니다.")));
        }

        FieldTarget target = findFieldTarget(request.warehouseCode(), request.sku(), tenancy);
        Warehouse warehouse = target.warehouse();
        ItemInfo item = target.item();

        String commandId = "FIELD_OUTBOUND:" + key;
        OffsetDateTime now = OffsetDateTime.now(clock);
        String hash = sha256(String.join("|", "FIELD_OUTBOUND",
                request.sku(), request.warehouseCode(), String.valueOf(request.quantity()),
                request.usageReason().name(), String.valueOf(request.workOrderNo()),
                String.valueOf(request.memo()), employeeNumber));

        if (commandRepository.insertIfAbsent(commandId, hash, now) == 0) {
            return replayFieldMovement(commandId, hash, request.sku(), target);
        }

        if (!warehouse.isActive()) {
            throw new BusinessException(INACTIVE_WAREHOUSE);
        }
        if (!item.active()) {
            throw new BusinessException(INACTIVE_ITEM);
        }

        // 재고 행이 없으면 출고할 수량이 없는 것이므로 부족으로 처리
        Stock stock = stockRepository.findForUpdate(request.sku(), request.warehouseCode())
                .orElseThrow(() -> new BusinessException(INSUFFICIENT_STOCK));
        stock.decrease(request.quantity(), now);

        // version 증가를 응답에 담기 위해 바로 반영
        Stock saved = stockRepository.saveAndFlush(stock);

        String sourceNo = "FO-%d-%04d".formatted(now.getYear(), movementRepository.nextFieldOutboundNo());
        StockMovement movement = movementRepository.save(StockMovement.ofField(
                commandId, request.sku(), item.unit(), request.warehouseCode(), OUTBOUND, -request.quantity(),
                saved.getCurrentQuantity(), SourceType.FIELD_OUTBOUND, sourceNo,
                request.usageReason().name(), request.memo(), employeeNumber, now));
        publishDecreased(employeeNumber, List.of(movement), Map.of(new Key(saved.getSku(), saved.getWarehouseCode()), saved));

        return fieldResponseOf(saved, movement, warehouse, item);
    }

    @Transactional
    public FieldStockResponse fieldInbound(String idempotencyKey, String employeeNumber,
                                           Tenancy tenancy, FieldInboundRequest request) {
        UUID key = parseIdempotencyKey(idempotencyKey);

        FieldTarget target = findFieldTarget(request.warehouseCode(), request.sku(), tenancy);
        Warehouse warehouse = target.warehouse();
        ItemInfo item = target.item();

        String commandId = "FIELD_INBOUND:" + key;
        OffsetDateTime now = OffsetDateTime.now(clock);
        String hash = sha256(String.join("|", "FIELD_INBOUND",
                request.sku(), request.warehouseCode(), String.valueOf(request.quantity()),
                request.reasonCode().name(), String.valueOf(request.memo()), employeeNumber));

        if (commandRepository.insertIfAbsent(commandId, hash, now) == 0) {
            return replayFieldMovement(commandId, hash, request.sku(), target);
        }

        if (!warehouse.isActive()) {
            throw new BusinessException(INACTIVE_WAREHOUSE);
        }
        if (!item.active()) {
            throw new BusinessException(INACTIVE_ITEM);
        }

        // 행이 없으면 수량 0으로 만든 뒤 잠금. 실패하면 롤백되어 행도 명령 기록도 남지 않음
        stockRepository.insertIfAbsent(request.sku(), request.warehouseCode());
        Stock stock = stockRepository.findForUpdate(request.sku(), request.warehouseCode())
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
        stock.increase(request.quantity(), now);

        // version 증가를 응답에 담기 위해 바로 반영
        Stock saved = stockRepository.saveAndFlush(stock);

        String sourceNo = "FI-%d-%04d".formatted(now.getYear(), movementRepository.nextFieldInboundNo());
        StockMovement movement = movementRepository.save(StockMovement.ofField(
                commandId, request.sku(), item.unit(), request.warehouseCode(), INBOUND, request.quantity(),
                saved.getCurrentQuantity(), SourceType.FIELD_INBOUND, sourceNo,
                request.reasonCode().name(), request.memo(), employeeNumber, now));

        return fieldResponseOf(saved, movement, warehouse, item);
    }

    @Transactional
    public StockReservationResponse reserve(StockCommandRequest request) {
        // 같은 SKU, 창고 라인은 합치고, 항상 같은 순서로 잠가 데드락을 막음
        Map<Key, Integer> lines = mergeLines(request);

        String hash = hashOf(request, "RESERVE", lines);

        // 이미 처리된 명령이면 다시 예약하지 않고 현재 재고 상태를 반환
        if (commandRepository.insertIfAbsent(request.commandId(), hash, OffsetDateTime.now(clock)) == 0) {
            return replayReservation(request.commandId(), hash, lines);
        }

        lines.keySet().stream().map(Key::warehouseCode).distinct().forEach(this::validateWarehouse);

        Map<Key, Stock> stocks = lockStocks(lines);

        // 부족한 라인을 전부 모아서 한 번에 알리고, 하나라도 부족하면 아무것도 반영하지 않음
        validateAvailable(lines, stocks);

        lines.forEach((key, quantity) -> stocks.get(key).reserve(quantity));

        return new StockReservationResponse(stocks.values().stream()
                .map(StockReservationResponse.StockView::from)
                .toList());
    }

    @Transactional
    public StockReservationResponse release(StockCommandRequest request) {
        // 같은 SKU, 창고 라인은 합치고, 항상 같은 순서로 잠가 데드락을 막음
        Map<Key, Integer> lines = mergeLines(request);
        String hash = hashOf(request, "RELEASE", lines);

        if (commandRepository.insertIfAbsent(request.commandId(), hash, OffsetDateTime.now(clock)) == 0) {
            return replayReservation(request.commandId(), hash, lines);
        }

        // 취소는 비활성 창고에서도 가능해야 하므로 창고 상태는 검사하지 않음
        Map<Key, Stock> stocks = lockStocks(lines);

        List<ErrorResponse.FieldViolation> shortages = new ArrayList<>();
        lines.forEach((key, quantity) -> {
            Stock stock = stocks.get(key);
            int reserved = (stock == null) ? 0 : stock.getReservedQuantity();
            if (reserved < quantity) {
                shortages.add(new ErrorResponse.FieldViolation(
                        key.sku() + "@" + key.warehouseCode(),
                        "예약 " + reserved + ", 요청 " + quantity));
            }
        });
        if (!shortages.isEmpty()) {
            throw new BusinessException(INSUFFICIENT_RESERVED_STOCK, shortages);
        }

        lines.forEach((key, quantity) -> stocks.get(key).release(quantity));

        return new StockReservationResponse(stocks.values().stream()
                .map(StockReservationResponse.StockView::from)
                .toList());
    }

    @Transactional
    public StockCommandResponse shipReserved(StockCommandRequest request) {
        Map<Key, Integer> lines = mergeLines(request);
        OffsetDateTime now = OffsetDateTime.now(clock);
        String hash = hashOf(request, "SHIP_RESERVED", lines);

        // 이미 처리된 명령이면 다시 출고하지 않고 저장된 이력으로 이전 응답을 반환
        if (commandRepository.insertIfAbsent(request.commandId(), hash, now) == 0) {
            // 이미 처리된 명령과 본문이 같은지 확인
            verifySameRequest(request.commandId(), hash);
            return responseOf(request.commandId());
        }

        lines.keySet().stream().map(Key::warehouseCode).distinct().forEach(this::validateWarehouse);
        Map<String, ItemInfo> items = lookupMovementItems(request.commandId(), lines.keySet());

        Map<Key, Stock> stocks = lockStocks(lines);

        // 재고 조정으로 현재고가 예약보다 적어질 수 있어 둘 다 검사
        List<ErrorResponse.FieldViolation> shortages = new ArrayList<>();
        lines.forEach((key, quantity) -> {
            Stock stock = stocks.get(key);
            int reserved = (stock == null) ? 0 : stock.getReservedQuantity();
            int current = (stock == null) ? 0 : stock.getCurrentQuantity();
            if (reserved < quantity || current < quantity) {
                shortages.add(new ErrorResponse.FieldViolation(
                        key.sku() + "@" + key.warehouseCode(),
                        "예약 " + reserved + ", 현재고 " + current + ", 요청 " + quantity));
            }
        });
        if (!shortages.isEmpty()) {
            throw new BusinessException(INSUFFICIENT_RESERVED_STOCK, shortages);
        }

        List<StockMovement> movements = new ArrayList<>();
        lines.forEach((key, quantity) -> {
            Stock stock = stocks.get(key);
            stock.shipReserved(quantity, now);
            ItemInfo item = items.get(key.sku());
            movements.add(StockMovement.ofCommand(
                    request.commandId(), key.sku(), item == null ? null : item.unit(), key.warehouseCode(),
                    OUTBOUND, -quantity,
                    stock.getCurrentQuantity(), request.sourceType(), request.sourceNo(),
                    request.performedBy(), now));
        });

        List<StockMovement> saved = movementRepository.saveAll(movements);
        publishDecreased(request.performedBy(), saved, stocks);
        return StockCommandResponse.from(saved);
    }

    // 커밋 뒤 StockLowNotifier가 안전재고 미만 진입을 판단해 알림을 보냄
    private void publishDecreased(String performedBy, List<StockMovement> movements, Map<Key, Stock> stocks) {
        List<StockDecreasedEvent.Line> lines = movements.stream()
                .filter(m -> m.getQuantity() < 0)
                .map(m -> new StockDecreasedEvent.Line(
                        m.getSku(), m.getWarehouseCode(),
                        m.getBalanceAfter() - m.getQuantity(), m.getBalanceAfter(),
                        stocks.get(new Key(m.getSku(), m.getWarehouseCode())).getSafetyStockOverride(),
                        m.getId()))
                .toList();
        if (lines.isEmpty()) {
            return;
        }
        // 알림은 다른 스레드에서 보내므로 지금 요청의 추적 ID를 담아 둠
        String traceId = MDC.get("traceId");
        eventPublisher.publishEvent(new StockDecreasedEvent(
                performedBy, traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId, lines));
    }

    // 재시도는 재고를 다시 반영하지 않고 최초 이동 이력과 조회 시점의 재고를 돌려줌
    private FieldStockResponse replayFieldMovement(String commandId, String hash, String sku, FieldTarget target) {
        verifySameRequest(commandId, hash);
        StockMovement movement = movementRepository.findByCommandIdOrderByIdAsc(commandId).stream()
                .findFirst()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
        Stock stock = stockRepository.findBySkuAndWarehouseCode(sku, target.warehouse().getCode())
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
        return fieldResponseOf(stock, movement, target.warehouse(), target.item());
    }

    private FieldStockResponse fieldResponseOf(Stock stock, StockMovement movement, Warehouse warehouse, ItemInfo item) {
        int safetyStock = stock.getSafetyStockOverride() != null
                ? stock.getSafetyStockOverride()
                : item.safetyStock();
        return new FieldStockResponse(
                StockResponse.of(stock, warehouse, item, safetyStock),
                StockMovementResponse.of(movement, warehouse, item));
    }

    private record FieldTarget(Warehouse warehouse, ItemInfo item) {}

    // 소속 밖 창고는 없는 창고와 같게 404 반환
    private FieldTarget findFieldTarget(String warehouseCode, String sku, Tenancy tenancy) {
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .filter(w -> w.isVisibleTo(tenancy))
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
        ItemInfo item = itemClient.lookup(List.of(sku)).get(sku);
        if (item == null) {
            throw new BusinessException(ITEM_NOT_FOUND);
        }
        return new FieldTarget(warehouse, item);
    }

    private UUID parseIdempotencyKey(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation("Idempotency-Key", "UUID 형식의 헤더가 필요합니다.")));
        }
    }

    // 증가, 감소는 1 이상, 실사 수량은 0 이상
    private void validateQuantity(StockAdjustmentRequest request) {
        int min = request.adjustmentType() == AdjustmentType.PHYSICAL_COUNT ? 0 : 1;
        if (request.quantity() < min) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation("quantity", min + " 이상이어야 합니다.")));
        }
    }

    private StockAdjustmentResponse adjustmentResponseOf(Stock stock, StockMovement movement,
                                                         Warehouse warehouse, ItemInfo item) {
        int safetyStock = stock.getSafetyStockOverride() != null
                ? stock.getSafetyStockOverride()
                : item.safetyStock();
        return new StockAdjustmentResponse(
                StockResponse.of(stock, warehouse, item, safetyStock),
                StockMovementResponse.of(movement, warehouse, item));
    }

    private String adjustmentHashOf(StockAdjustmentRequest request, String employeeNumber) {
        return sha256(String.join("|", "ADJUSTMENT",
                request.adjustmentType().name(), request.sku(), request.warehouseCode(),
                String.valueOf(request.quantity()), request.reasonCode().name(),
                String.valueOf(request.memo()),
                String.valueOf(request.expectedVersion()),
                employeeNumber));
    }

    private String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private StockCommandResponse apply(StockCommandRequest request, Direction direction) {
        Map<Key, Integer> lines = mergeLines(request);

        OffsetDateTime now = OffsetDateTime.now(clock);
        String hash = hashOf(request, direction.name(), lines);

        // 이미 처리된 명령이면 재처리 없이 이전 결과를 반환
        if (commandRepository.insertIfAbsent(request.commandId(), hash, now) == 0) {
            verifySameRequest(request.commandId(), hash);
            return responseOf(request.commandId());
        }

        lines.keySet().stream().map(Key::warehouseCode).distinct().forEach(this::validateWarehouse);
        Map<String, ItemInfo> items = lookupMovementItems(request.commandId(), lines.keySet());

        // 정렬된 순서로 모든 재고 행을 잠금
        Map<Key, Stock> stocks = new LinkedHashMap<>();
        for (Key key : lines.keySet()) {
            if (direction == Direction.INCREASE) {
                stockRepository.insertIfAbsent(key.sku(), key.warehouseCode());
            }
            stocks.put(key, stockRepository.findForUpdate(key.sku(), key.warehouseCode()).orElse(null));
        }

        if (direction == Direction.DECREASE) {
            // 부족한 라인을 전부 모아서 한 번에 알리고, 하나라도 부족하면 아무것도 반영하지 않음
            validateAvailable(lines, stocks);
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
            ItemInfo item = items.get(key.sku());
            movements.add(StockMovement.ofCommand(
                    request.commandId(), key.sku(), item == null ? null : item.unit(), key.warehouseCode(),
                    type, signed,
                    stock.getCurrentQuantity(), request.sourceType(), request.sourceNo(),
                    request.performedBy(), now));
        });

        List<StockMovement> saved = movementRepository.saveAll(movements);
        if (direction == Direction.DECREASE) {
            publishDecreased(request.performedBy(), saved, stocks);
        }
        return StockCommandResponse.from(saved);
    }

    private Map<String, ItemInfo> lookupMovementItems(String commandId, Set<Key> keys) {
        List<String> skus = keys.stream().map(Key::sku).distinct().toList();
        try {
            return itemClient.lookup(skus);
        } catch (BusinessException e) {
            if (e.getErrorCode() != CommonErrorCode.UPSTREAM_UNAVAILABLE) {
                throw e;
            }
            log.warn("Item 서비스에서 재고 이동 단위를 조회하지 못함 commandId={}", commandId);
            return Map.of();
        }
    }

    // 같은 SKU, 창고 라인은 합치고, 항상 같은 순서로 잠가 데드락을 막음
    private Map<Key, Integer> mergeLines(StockCommandRequest request) {
        Map<Key, Integer> lines = new TreeMap<>(
                Comparator.comparing(Key::sku).thenComparing(Key::warehouseCode));
        for (StockCommandRequest.Line line : request.lines()) {
            lines.merge(new Key(line.sku(), line.warehouseCode()), line.quantity(), Integer::sum);
        }
        return lines;
    }

    // 부족한 라인을 전부 모아서 한 번에 알리고, 하나라도 부족하면 아무것도 반영하지 않음
    private void validateAvailable(Map<Key, Integer> lines, Map<Key, Stock> stocks) {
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

    // 이미 처리된 예약/해제 명령은 본문을 비교한 뒤 현재 재고 상태를 반환
    private StockReservationResponse replayReservation(String commandId, String hash, Map<Key, Integer> lines) {
        // 이미 처리된 명령과 본문이 같은지 확인
        verifySameRequest(commandId, hash);

        return new StockReservationResponse(lines.keySet().stream()
                .map(key -> stockRepository.findBySkuAndWarehouseCode(key.sku(), key.warehouseCode())
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION)))
                .map(StockReservationResponse.StockView::from)
                .toList());
    }

    // 정렬된 순서로 재고 행을 잠금. 행이 없으면 값이 null
    private Map<Key, Stock> lockStocks(Map<Key, Integer> lines) {
        Map<Key, Stock> stocks = new LinkedHashMap<>();
        for (Key key : lines.keySet()) {
            stocks.put(key, stockRepository.findForUpdate(key.sku(), key.warehouseCode()).orElse(null));
        }
        return stocks;
    }

    // 이미 처리된 명령과 본문이 같은지 확인
    private void verifySameRequest(String commandId, String hash) {
        StockCommand existing = commandRepository.findById(commandId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));
        if (!existing.getRequestHash().equals(hash)) {
            throw new BusinessException(IDEMPOTENCY_KEY_REUSED);
        }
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

    private String hashOf(StockCommandRequest request, String operation, Map<Key, Integer> lines) {
        StringBuilder sb = new StringBuilder()
                .append(operation).append('|')
                .append(request.sourceType()).append('|')
                .append(request.sourceNo()).append('|')
                .append(request.performedBy());
        lines.forEach((k, q) -> sb.append('|').append(k.sku()).append(',')
                .append(k.warehouseCode()).append(',').append(q));

        return sha256(sb.toString());
    }
}
