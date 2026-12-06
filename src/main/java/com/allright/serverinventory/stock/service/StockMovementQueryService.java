package com.allright.serverinventory.stock.service;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.StockMovementResponse;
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

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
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

    private final StockMovementRepository movementRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemClient itemClient;
    private final Clock clock;

    public PageResponse<StockMovementResponse> getMovements(StockMovementSearchCondition condition,
                                                            Sort sort,
                                                            PageQuery pageQuery,
                                                            Tenancy tenancy) {
        LocalDate to = condition.to() != null ? condition.to() : LocalDate.now(clock);
        LocalDate from = condition.from() != null ? condition.from() : to.minusDays(DEFAULT_PERIOD_DAYS);
        validatePeriod(from, to);

        Map<String, Warehouse> warehouses = visibleWarehouses(condition.warehouseCodes(), tenancy);
        if (warehouses.isEmpty()) {
            return PageResponse.of(List.of(), pageQuery.page(), pageQuery.size());
        }

        // 종료일 하루를 모두 포함하도록 다음 날 0시 전까지 조회
        Specification<StockMovement> spec = StockMovementSpecs.matches(
                condition, warehouses.keySet(), startOfDay(from), startOfDay(to.plusDays(1)));
        Page<StockMovement> movements = movementRepository.findAll(
                spec, PageRequest.of(pageQuery.page(), pageQuery.size(), sort));

        // 부품 정보는 현재 페이지의 SKU만 한 번에 조회
        Map<String, ItemInfo> items = itemClient.lookup(
                movements.stream().map(StockMovement::getSku).distinct().toList());

        return PageResponse.from(movements.map(movement -> StockMovementResponse.of(
                movement, warehouses.get(movement.getWarehouseCode()), items.get(movement.getSku()))));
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
