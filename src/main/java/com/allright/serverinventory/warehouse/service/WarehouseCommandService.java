package com.allright.serverinventory.warehouse.service;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.request.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.request.WarehouseCreateRequest;
import com.allright.serverinventory.warehouse.dto.request.WarehouseUpdateRequest;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

import static com.allright.serverinventory.stock.exception.StockErrorCode.WAREHOUSE_NOT_FOUND;
import static com.allright.serverinventory.warehouse.exception.WarehouseErrorCode.DUPLICATE_WAREHOUSE_CODE;
import static com.allright.serverinventory.warehouse.exception.WarehouseErrorCode.DUPLICATE_WAREHOUSE_NAME;
import static com.allright.serverinventory.warehouse.exception.WarehouseErrorCode.LAST_HQ_WAREHOUSE;

@Service
@RequiredArgsConstructor
@Transactional
public class WarehouseCommandService {

    private final WarehouseRepository warehouseRepository;

    public WarehouseResponse create(WarehouseCreateRequest request) {
        String code = request.code().toUpperCase(Locale.ROOT);
        if (warehouseRepository.existsByCodeIgnoreCase(code)) {
            throw new BusinessException(DUPLICATE_WAREHOUSE_CODE);
        }
        validateSupplyWarehouse(request.type(), request.supplyWarehouseCode());

        Warehouse warehouse = Warehouse.of(
                code,
                request.name(),
                request.type(),
                request.address(),
                request.supplyWarehouseCode(),
                true
        );
        return save(warehouse);
    }

    public WarehouseResponse update(String code, WarehouseUpdateRequest request) {
        Warehouse warehouse = findByCode(code);
        checkVersion(warehouse, request.getVersion());

        // 주소가 생략되면 기존 값을 유지하고, null이 명시되면 비운다
        String address = request.isAddressProvided() ? request.getAddress() : warehouse.getAddress();
        warehouse.updateInfo(request.getName(), address);
        return save(warehouse);
    }

    public WarehouseResponse changeActive(String code, WarehouseActiveRequest request) {
        Warehouse warehouse = findByCode(code);
        checkVersion(warehouse, request.version());

        boolean active = request.active();
        // 이미 같은 상태면 변경 없이 현재 상태를 반환
        if (warehouse.isActive() == active) {
            return WarehouseResponse.from(warehouse);
        }
        if (!active) {
            validateNotLastActiveHq(warehouse);
        }
        warehouse.changeActive(active);
        return WarehouseResponse.from(warehouseRepository.saveAndFlush(warehouse));
    }

    private WarehouseResponse save(Warehouse warehouse) {
        try {
            return WarehouseResponse.from(warehouseRepository.saveAndFlush(warehouse));
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violation) {
                if ("uk_warehouses_code".equals(violation.getConstraintName())) {
                    throw new BusinessException(DUPLICATE_WAREHOUSE_CODE, e);
                }
                if ("uk_warehouses_name".equals(violation.getConstraintName())) {
                    throw new BusinessException(DUPLICATE_WAREHOUSE_NAME, e);
                }
            }
            throw e;
        }
    }

    private void validateSupplyWarehouse(WarehouseType type, String supplyWarehouseCode) {
        if (type == WarehouseType.HQ) {
            if (supplyWarehouseCode != null) {
                throw invalidSupply("본사 창고는 담당 창고를 지정할 수 없습니다.");
            }
            return;
        }
        if (supplyWarehouseCode == null || supplyWarehouseCode.isBlank()) {
            throw invalidSupply("지점은 담당 창고가 필수입니다.");
        }
        Warehouse supply = warehouseRepository.findByCode(supplyWarehouseCode)
                .orElseThrow(() -> invalidSupply("존재하지 않는 담당 창고입니다."));
        if (supply.getType() != WarehouseType.HQ) {
            throw invalidSupply("담당 창고는 본사(HQ) 창고여야 합니다.");
        }
    }

    // 마지막 활성 HQ 창고는 비활성화할 수 없음
    private void validateNotLastActiveHq(Warehouse warehouse) {
        if (warehouse.getType() != WarehouseType.HQ) {
            return;
        }
        // HQ 행 전체를 잠가 HQ 비활성화 요청을 직렬화한다.
        // @Version은 행 단위라 서로 다른 HQ를 동시에 끄는 경우를 막지 못하고,
        // 잠금을 잡은 뒤에 개수를 세야 먼저 커밋한 요청의 결과가 반영된다.
        warehouseRepository.findAllByTypeForUpdate(WarehouseType.HQ);
        if (warehouseRepository.countByTypeAndActiveTrue(WarehouseType.HQ) <= 1) {
            throw new BusinessException(LAST_HQ_WAREHOUSE);
        }
    }

    // 화면에서 조회한 이후 다른 사용자가 수정했다면 거부 (Lost Update 방지)
    private void checkVersion(Warehouse warehouse, long requestVersion) {
        if (warehouse.getVersion() != requestVersion) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }
    }

    private BusinessException invalidSupply(String reason) {
        return new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                List.of(new ErrorResponse.FieldViolation("supplyWarehouseCode", reason)));
    }

    private Warehouse findByCode(String code) {
        return warehouseRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
    }
}
