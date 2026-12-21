package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.response.DailyStockMovementResponse;
import com.allright.serverinventory.stock.dto.StockMovementExportFile;
import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
import com.allright.serverinventory.stock.dto.StockMovementSearchCondition;
import com.allright.serverinventory.stock.dto.StockMovementSort;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockMovementSpecs;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockMovementQueryService {

    private static final int DEFAULT_PERIOD_DAYS = 30;
    private static final int MAX_PERIOD_DAYS = 365;
    private static final int MAX_DAILY_MOVEMENT_DAYS = 30;
    private static final int MAX_EXPORT_ROWS = 10_000;
    private static final String BOM = "\uFEFF";

    private final StockMovementRepository movementRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemClient itemClient;
    private final Clock clock;

    public DailyStockMovementResponse getDailyMovements(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                    List.of(new ErrorResponse.FieldViolation("from", "to보다 늦을 수 없습니다.")));
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAILY_MOVEMENT_DAYS) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                    List.of(new ErrorResponse.FieldViolation("to", "조회 기간은 최대 30일입니다.")));
        }

        LocalDate end = to.plusDays(1);
        var countsByDate = movementRepository.countDailyMovements(
                        startOfDay(from), startOfDay(end), clock.getZone().getId())
                .stream()
                .collect(Collectors.toMap(StockMovementRepository.DailyMovementCount::getDate,
                        count -> new DailyStockMovementResponse.Day(
                                count.getDate(), count.getInbound(), count.getOutbound())));
        return new DailyStockMovementResponse(from.datesUntil(end)
                .map(date -> countsByDate.getOrDefault(date, new DailyStockMovementResponse.Day(date, 0, 0)))
                .toList());
    }

    public PageResponse<StockMovementResponse> getMovements(StockMovementSearchCondition condition,
                                                            Sort sort,
                                                            PageQuery pageQuery,
                                                            Tenancy tenancy) {
        Period period = resolvePeriod(condition);

        Map<String, Warehouse> warehouses = visibleWarehouses(condition.warehouseCodes(), tenancy);
        if (warehouses.isEmpty()) {
            return PageResponse.of(List.of(), pageQuery.page(), pageQuery.size());
        }

        Specification<StockMovement> spec = StockMovementSpecs.matches(
                condition, warehouses.keySet(), period.start(), period.end());

        // 너무 큰 page는 offset이 int를 넘어 조회할 수 없고 그 뒤에는 데이터가 없으므로 빈 목록으로 응답
        if (pageQuery.isOffsetOverflow()) {
            long total = movementRepository.count(spec);
            int totalPages = (int) Math.ceil((double) total / pageQuery.size());
            return new PageResponse<>(List.of(), pageQuery.page(), pageQuery.size(), total, totalPages);
        }

        Page<StockMovement> movements = movementRepository.findAll(
                spec, PageRequest.of(pageQuery.page(), pageQuery.size(), sort));

        // 부품 정보는 현재 페이지의 SKU만 한 번에 조회
        Map<String, ItemInfo> items = itemClient.lookup(
                movements.stream().map(StockMovement::getSku).distinct().toList());

        return PageResponse.from(movements.map(movement -> StockMovementResponse.of(
                movement, warehouses.get(movement.getWarehouseCode()), items.get(movement.getSku()))));
    }

    // 목록과 같은 조건으로 조회해 CSV로 만듦. 10,000건을 넘으면 거절
    public StockMovementExportFile exportMovements(StockMovementSearchCondition condition,
                                                   Sort sort,
                                                   Tenancy tenancy) {
        Period period = resolvePeriod(condition);

        Map<String, Warehouse> warehouses = visibleWarehouses(condition.warehouseCodes(), tenancy);
        List<StockMovementResponse> rows = warehouses.isEmpty()
                ? List.of()
                : findForExport(condition, period, sort, warehouses);

        String filename = "stock-movements-" + LocalDate.now(clock).format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv";
        String csv = BOM + StockMovementCsvWriter.write(rows, clock.getZone());
        return new StockMovementExportFile(filename, csv.getBytes(StandardCharsets.UTF_8));
    }

    // 한도보다 1건 더 조회해 초과 여부를 판단 (개수를 따로 세지 않음)
    private List<StockMovementResponse> findForExport(StockMovementSearchCondition condition,
                                                      Period period,
                                                      Sort sort,
                                                      Map<String, Warehouse> warehouses) {
        Specification<StockMovement> spec = StockMovementSpecs.matches(
                condition, warehouses.keySet(), period.start(), period.end());
        List<StockMovement> movements = movementRepository
                .findAll(spec, PageRequest.of(0, MAX_EXPORT_ROWS + 1, sort))
                .getContent();
        if (movements.size() > MAX_EXPORT_ROWS) {
            throw new BusinessException(StockErrorCode.EXPORT_TOO_LARGE);
        }

        Map<String, ItemInfo> items = itemClient.lookup(
                movements.stream().map(StockMovement::getSku).distinct().toList());
        return movements.stream()
                .map(movement -> StockMovementResponse.of(
                        movement, warehouses.get(movement.getWarehouseCode()), items.get(movement.getSku())))
                .toList();
    }

    // 조회 시작(포함)과 끝(미포함) 시각
    private record Period(OffsetDateTime start, OffsetDateTime end) {}

    // 기간 기본값을 적용하고 검증함. 종료일 하루를 모두 포함하도록 끝은 다음 날 0시
    private Period resolvePeriod(StockMovementSearchCondition condition) {
        LocalDate to = condition.to() != null ? condition.to() : LocalDate.now(clock);
        LocalDate from = condition.from() != null ? condition.from() : to.minusDays(DEFAULT_PERIOD_DAYS);
        validatePeriod(from, to);
        return new Period(startOfDay(from), startOfDay(to.plusDays(1)));
    }

    // 양 끝 날짜를 포함해 최대 365일
    private void validatePeriod(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                    List.of(new ErrorResponse.FieldViolation("from", "to보다 늦을 수 없습니다.")));
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_PERIOD_DAYS) {
            throw new BusinessException(CommonErrorCode.PERIOD_TOO_LONG);
        }
    }

    private OffsetDateTime startOfDay(LocalDate date) {
        return date.atStartOfDay(clock.getZone()).toOffsetDateTime();
    }

    // 사용자가 볼 수 있는 창고 중 요청한 창고만. 소속 밖 창고를 요청하면 결과에서 빠짐
    private Map<String, Warehouse> visibleWarehouses(List<String> requested, Tenancy tenancy) {
        return warehouseRepository.findAll().stream()
                .filter(w -> w.isVisibleTo(tenancy))
                .filter(w -> requested == null || requested.isEmpty() || requested.contains(w.getCode()))
                .collect(Collectors.toMap(Warehouse::getCode, Function.identity()));
    }

    public StockMovementResponse getMovement(Long id, Tenancy tenancy) {
        StockMovement movement = movementRepository.findById(id)
                .orElseThrow(() -> new BusinessException(StockErrorCode.MOVEMENT_NOT_FOUND));

        // 소속 밖 창고의 이력은 존재 여부를 드러내지 않도록 없는 이력과 같이 응답
        Warehouse warehouse = warehouseRepository.findByCode(movement.getWarehouseCode())
                .filter(w -> w.isVisibleTo(tenancy))
                .orElseThrow(() -> new BusinessException(StockErrorCode.MOVEMENT_NOT_FOUND));

        ItemInfo item = itemClient.lookup(List.of(movement.getSku())).get(movement.getSku());
        return StockMovementResponse.of(movement, warehouse, item);
    }

    public PageResponse<StockMovementResponse> getMyMovements(
            StockMovementSearchCondition condition,
            String employeeNumber,
            PageQuery pageQuery,
            Tenancy tenancy) {
        if (employeeNumber == null || employeeNumber.isBlank()) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED);
        }
        return getMovements(condition.forPerformer(employeeNumber),
                StockMovementSort.parse(null), pageQuery, tenancy);
    }
}
