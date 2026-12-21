package com.allright.serverinventory.warehouse.service;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.response.WarehouseInternalResponse;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.allright.serverinventory.stock.exception.StockErrorCode.WAREHOUSE_NOT_FOUND;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WarehouseQueryService {

    private final WarehouseRepository warehouseRepository;

    // type을 전달하지 않은 경우 HQ, BRANCH 모두 반환, 전달한 경우 그 type만 반환
    // active를 전달하지 않은 경우 모두 반환, 전달한 경우 그 active만 반환
    public List<WarehouseResponse> getWarehouses(WarehouseType type, Boolean active) {
        return warehouseRepository.findAllByOrderByCodeAsc().stream()
                .filter(w -> type == null || w.getType() == type)
                .filter(w -> active == null || w.isActive() == active)
                .map(WarehouseResponse::from)
                .toList();
    }

    public WarehouseResponse getWarehouse(String code) {
        return WarehouseResponse.from(findByCode(code));
    }

    public WarehouseInternalResponse getInternalWarehouse(String code) {
        return WarehouseInternalResponse.from(findByCode(code));
    }

    private Warehouse findByCode(String code) {
        return warehouseRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(WAREHOUSE_NOT_FOUND));
    }
}
