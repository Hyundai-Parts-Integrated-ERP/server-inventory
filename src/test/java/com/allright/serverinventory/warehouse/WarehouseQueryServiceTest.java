package com.allright.serverinventory.warehouse;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.response.WarehouseInternalResponse;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseQueryServiceTest {

    @Mock
    WarehouseRepository warehouseRepository;

    @InjectMocks
    WarehouseQueryService service;

    Warehouse hq;
    Warehouse branch;
    Warehouse inactiveBranch;

    @BeforeEach
    void setUp() {
        hq = Warehouse.of("HQ-001", "본사 창고", WarehouseType.HQ, "서울", null, true);
        branch = Warehouse.of("BR-001", "강남 지점", WarehouseType.BRANCH, "서울 강남", "HQ-001", true);
        inactiveBranch = Warehouse.of("BR-002", "폐쇄 지점", WarehouseType.BRANCH, "부산", "HQ-001", false);
    }

    private void givenAll() {
        when(warehouseRepository.findAllByOrderByCodeAsc()).thenReturn(List.of(branch, inactiveBranch, hq));
    }

    @Test
    @DisplayName("목록: 필터가 없으면 전부 반환한다")
    void getWarehouses_noFilter() {
        givenAll();

        List<WarehouseResponse> result = service.getWarehouses(null, null);

        assertThat(result).extracting(WarehouseResponse::code)
                .containsExactly("BR-001", "BR-002", "HQ-001");
    }

    @Test
    @DisplayName("목록: type으로 거른다")
    void getWarehouses_byType() {
        givenAll();

        List<WarehouseResponse> result = service.getWarehouses(WarehouseType.BRANCH, null);

        assertThat(result).extracting(WarehouseResponse::code)
                .containsExactly("BR-001", "BR-002");
    }


    @Test
    @DisplayName("목록: active으로 거른다")
    void getWarehouses_byActive() {
        givenAll();

        assertThat(service.getWarehouses(null, true)).extracting(WarehouseResponse::code)
                .containsExactly("BR-001", "HQ-001");
        assertThat(service.getWarehouses(null, false)).extracting(WarehouseResponse::code)
                .containsExactly("BR-002");
    }
    @Test
    @DisplayName("목록: type과 active를 같이 걸면 둘 다 만족하는 것만 반환한다")
    void getWarehouses_byTypeActive() {
        givenAll();

        List<WarehouseResponse> result = service.getWarehouses(WarehouseType.BRANCH, false);

        assertThat(result).extracting(WarehouseResponse::code).containsExactly("BR-002");
    }

    @Test
    @DisplayName("목록: 조건에 맞는 창고가 없으면 빈 목록을 반환한다")
    void getWarehouses_empty() {
        givenAll();

        assertThat(service.getWarehouses(WarehouseType.HQ, false)).isEmpty();
    }

    @Test
    @DisplayName("상세: 응답 필드가 엔티티와 일치한다")
    void getWarehouse_found() {
        when(warehouseRepository.findByCode("BR-001")).thenReturn(Optional.of(branch));

        WarehouseResponse result = service.getWarehouse("BR-001");

        assertThat(result.code()).isEqualTo("BR-001");
        assertThat(result.name()).isEqualTo("강남 지점");
        assertThat(result.type()).isEqualTo(WarehouseType.BRANCH);
        assertThat(result.address()).isEqualTo("서울 강남");
        assertThat(result.supplyWarehouseCode()).isEqualTo("HQ-001");
        assertThat(result.active()).isTrue();
    }

    @Test
    @DisplayName("상세: 없는 코드면 WAREHOUSE_NOT_FOUND")
    void getWarehouse_notFound() {
        when(warehouseRepository.findByCode("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getWarehouse("NOPE"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.WAREHOUSE_NOT_FOUND));
    }

    @Test
    @DisplayName("내부: 검증에 필요한 값을 반환한다")
    void getInternalWarehouse_found() {
        when(warehouseRepository.findByCode("BR-002")).thenReturn(Optional.of(inactiveBranch));

        WarehouseInternalResponse result = service.getInternalWarehouse("BR-002");

        assertThat(result.code()).isEqualTo("BR-002");
        assertThat(result.name()).isEqualTo("폐쇄 지점");
        assertThat(result.type()).isEqualTo(WarehouseType.BRANCH);
        assertThat(result.supplyWarehouseCode()).isEqualTo("HQ-001");
        assertThat(result.active()).isFalse();
    }

    @Test
    @DisplayName("내부: 없는 코드면 WAREHOUSE_NOT_FOUND")
    void getInternalWarehouse_notFound() {
        when(warehouseRepository.findByCode("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getInternalWarehouse("NOPE"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StockErrorCode.WAREHOUSE_NOT_FOUND));
    }
}