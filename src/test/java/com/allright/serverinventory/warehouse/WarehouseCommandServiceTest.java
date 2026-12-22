package com.allright.serverinventory.warehouse;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.request.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.request.WarehouseCreateRequest;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.dto.request.WarehouseUpdateRequest;
import com.allright.serverinventory.warehouse.exception.WarehouseErrorCode;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import com.allright.serverinventory.warehouse.service.WarehouseCommandService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseCommandServiceTest {

    @Mock
    WarehouseRepository warehouseRepository;

    @InjectMocks
    WarehouseCommandService service;

    Warehouse hq;
    Warehouse branch;

    @BeforeEach
    void setUp() {
        hq = Warehouse.of("WH-HQ-001", "서울 창고", WarehouseType.HQ, "서울", null, true);
        branch = Warehouse.of("WH-BR-001", "서울 강남지점", WarehouseType.BRANCH, "서울 강남", "WH-HQ-001", true);
        ReflectionTestUtils.setField(hq, "version", 3L);
        ReflectionTestUtils.setField(branch, "version", 3L);
    }

    // saveAndFlush가 받은 엔티티를 그대로 돌려주도록 스텁 (예외가 나는 테스트에서는 호출하지 않는다)
    private void stubSaveAndFlush() {
        when(warehouseRepository.saveAndFlush(any(Warehouse.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubUniqueConstraintViolation(String constraintName) {
        var violation = new ConstraintViolationException("unique", new SQLException(), constraintName);
        when(warehouseRepository.saveAndFlush(any(Warehouse.class)))
                .thenThrow(new DataIntegrityViolationException("unique", violation));
    }

    private void assertError(Throwable thrown, ErrorCode expected) {
        assertThat(thrown).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    private void assertSupplyViolation(Throwable thrown) {
        assertThat(thrown).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
            assertThat(e.getErrors()).extracting(ErrorResponse.FieldViolation::field)
                    .containsExactly("supplyWarehouseCode");
        });
    }

    // ---------- 등록 ----------

    @Test
    @DisplayName("등록: 소문자 코드로 요청해도 대문자 코드로 활성 본사 창고를 등록한다")
    void create_hq() {
        stubSaveAndFlush();
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("wh-hq-009", "신규 창고", WarehouseType.HQ, "서울", null);

        WarehouseResponse result = service.create(request);

        assertThat(result.code()).isEqualTo("WH-HQ-009");
        assertThat(result.type()).isEqualTo(WarehouseType.HQ);
        assertThat(result.supplyWarehouseCode()).isNull();
        assertThat(result.active()).isTrue();
    }

    @Test
    @DisplayName("등록: 지점은 본사 창고를 담당 창고로 지정해 등록한다")
    void create_branch() {
        when(warehouseRepository.findByCode("WH-HQ-001")).thenReturn(Optional.of(hq));
        stubSaveAndFlush();
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-BR-099", "신규 지점", WarehouseType.BRANCH, "서울", "WH-HQ-001");

        WarehouseResponse result = service.create(request);

        assertThat(result.type()).isEqualTo(WarehouseType.BRANCH);
        assertThat(result.supplyWarehouseCode()).isEqualTo("WH-HQ-001");
        assertThat(result.active()).isTrue();
    }

    @Test
    @DisplayName("등록: 코드가 이미 있으면 DUPLICATE_WAREHOUSE_CODE이고 저장하지 않는다")
    void create_duplicateCode() {
        when(warehouseRepository.existsByCodeIgnoreCase("WH-HQ-001")).thenReturn(true);
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("wh-hq-001", "중복", WarehouseType.HQ, null, null);

        assertThatThrownBy(() -> service.create(request))
                .satisfies(e -> assertError(e, WarehouseErrorCode.DUPLICATE_WAREHOUSE_CODE));
        verify(warehouseRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("등록: 동시 등록으로 유니크 제약에 걸려도 DUPLICATE_WAREHOUSE_CODE로 변환한다")
    void create_uniqueConstraintViolation() {
        stubUniqueConstraintViolation("uk_warehouses_code");
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-HQ-009", "신규", WarehouseType.HQ, null, null);

        assertThatThrownBy(() -> service.create(request))
                .satisfies(e -> assertError(e, WarehouseErrorCode.DUPLICATE_WAREHOUSE_CODE));
    }

    @Test
    @DisplayName("등록: 중복 이름은 DUPLICATE_WAREHOUSE_NAME으로 반환한다")
    void create_duplicateName() {
        stubUniqueConstraintViolation("uk_warehouses_name");
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-HQ-009", "서울 창고", WarehouseType.HQ, null, null);

        assertThatThrownBy(() -> service.create(request))
                .satisfies(e -> assertError(e, WarehouseErrorCode.DUPLICATE_WAREHOUSE_NAME));
    }

    @Test
    @DisplayName("등록: 본사 창고에 담당 창고를 지정하면 검증 오류이다")
    void create_hqWithSupply() {
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-HQ-009", "신규", WarehouseType.HQ, null, "WH-HQ-001");

        assertThatThrownBy(() -> service.create(request)).satisfies(this::assertSupplyViolation);
        verify(warehouseRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("등록: 지점에 담당 창고가 없으면 검증 오류이다")
    void create_branchWithoutSupply() {
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-BR-099", "신규 지점", WarehouseType.BRANCH, null, null);

        assertThatThrownBy(() -> service.create(request)).satisfies(this::assertSupplyViolation);
    }

    @Test
    @DisplayName("등록: 존재하지 않는 담당 창고를 지정하면 검증 오류이다")
    void create_branchSupplyNotFound() {
        when(warehouseRepository.findByCode("WH-HQ-999")).thenReturn(Optional.empty());
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-BR-099", "신규 지점", WarehouseType.BRANCH, null, "WH-HQ-999");

        assertThatThrownBy(() -> service.create(request)).satisfies(this::assertSupplyViolation);
    }

    @Test
    @DisplayName("등록: 담당 창고가 본사(HQ)가 아니면 검증 오류이다")
    void create_branchSupplyNotHq() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));
        WarehouseCreateRequest request =
                new WarehouseCreateRequest("WH-BR-099", "신규 지점", WarehouseType.BRANCH, null, "WH-BR-001");

        assertThatThrownBy(() -> service.create(request)).satisfies(this::assertSupplyViolation);
    }

    // ---------- 수정 ----------

    @Test
    @DisplayName("수정: 다른 창고의 이름으로 바꾸면 DUPLICATE_WAREHOUSE_NAME으로 반환한다")
    void update_duplicateName() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));
        stubUniqueConstraintViolation("uk_warehouses_name");
        var request = WarehouseUpdateRequest.withoutAddress("서울 창고", 3L);

        assertThatThrownBy(() -> service.update("WH-BR-001", request))
                .satisfies(e -> assertError(e, WarehouseErrorCode.DUPLICATE_WAREHOUSE_NAME));
    }

    @Test
    @DisplayName("수정: 이름과 주소만 바뀌고 code·type은 유지된다")
    void update_success() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));
        stubSaveAndFlush();

        WarehouseResponse result = service.update("WH-BR-001",
                new WarehouseUpdateRequest("서울 강남 본점", "서울 강남구 테헤란로", 3L));

        assertThat(result.name()).isEqualTo("서울 강남 본점");
        assertThat(result.address()).isEqualTo("서울 강남구 테헤란로");
        assertThat(result.code()).isEqualTo("WH-BR-001");
        assertThat(result.type()).isEqualTo(WarehouseType.BRANCH);
    }

    @Test
    @DisplayName("수정: 주소를 생략하면 기존 주소를 유지한다")
    void update_omittedAddress_keepsAddress() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));
        stubSaveAndFlush();

        WarehouseResponse result = service.update("WH-BR-001", WarehouseUpdateRequest.withoutAddress("새 이름", 3L));

        assertThat(result.name()).isEqualTo("새 이름");
        assertThat(result.address()).isEqualTo("서울 강남");
    }

    @Test
    @DisplayName("수정: 주소를 null로 명시하면 주소를 비운다")
    void update_explicitNullAddress_clearsAddress() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));
        stubSaveAndFlush();

        WarehouseResponse result = service.update("WH-BR-001", new WarehouseUpdateRequest("새 이름", null, 3L));

        assertThat(result.name()).isEqualTo("새 이름");
        assertThat(result.address()).isNull();
    }

    @Test
    @DisplayName("수정: 없는 창고이면 WAREHOUSE_NOT_FOUND이다")
    void update_notFound() {
        when(warehouseRepository.findByCode("WH-XX-000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("WH-XX-000", new WarehouseUpdateRequest("이름", null, 0L)))
                .satisfies(e -> assertError(e, StockErrorCode.WAREHOUSE_NOT_FOUND));
    }

    @Test
    @DisplayName("수정: version이 다르면 CONCURRENT_MODIFICATION이고 값이 바뀌지 않는다")
    void update_versionMismatch() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));

        assertThatThrownBy(() -> service.update("WH-BR-001", new WarehouseUpdateRequest("변경", "변경", 2L)))
                .satisfies(e -> assertError(e, CommonErrorCode.CONCURRENT_MODIFICATION));
        assertThat(branch.getName()).isEqualTo("서울 강남지점");
        verify(warehouseRepository, never()).saveAndFlush(any());
    }

    // ---------- 활성 / 비활성 ----------

    @Test
    @DisplayName("비활성: 지점은 활성 HQ 개수와 무관하게 비활성화된다")
    void changeActive_deactivateBranch() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));
        stubSaveAndFlush();

        WarehouseResponse result = service.changeActive("WH-BR-001", new WarehouseActiveRequest(false, 3L));

        assertThat(result.active()).isFalse();
        verify(warehouseRepository, never()).countByTypeAndActiveTrue(any());
    }

    @Test
    @DisplayName("비활성: 활성 HQ가 여러 개이면 HQ 창고도 비활성화된다")
    void changeActive_deactivateHq() {
        when(warehouseRepository.findByCode("WH-HQ-001")).thenReturn(Optional.of(hq));
        when(warehouseRepository.countByTypeAndActiveTrue(WarehouseType.HQ)).thenReturn(5L);
        stubSaveAndFlush();

        WarehouseResponse result = service.changeActive("WH-HQ-001", new WarehouseActiveRequest(false, 3L));

        assertThat(result.active()).isFalse();
    }

    @Test
    @DisplayName("비활성: 마지막 활성 HQ이면 LAST_HQ_WAREHOUSE이고 상태가 바뀌지 않는다")
    void changeActive_lastHq() {
        when(warehouseRepository.findByCode("WH-HQ-001")).thenReturn(Optional.of(hq));
        when(warehouseRepository.countByTypeAndActiveTrue(WarehouseType.HQ)).thenReturn(1L);

        assertThatThrownBy(() -> service.changeActive("WH-HQ-001", new WarehouseActiveRequest(false, 3L)))
                .satisfies(e -> assertError(e, WarehouseErrorCode.LAST_HQ_WAREHOUSE));
        assertThat(hq.isActive()).isTrue();
        verify(warehouseRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("해제: 비활성 창고를 다시 활성화한다")
    void changeActive_activate() {
        Warehouse closed = Warehouse.of("WH-BR-016", "서울 중랑지점", WarehouseType.BRANCH, "서울", "WH-HQ-001", false);
        ReflectionTestUtils.setField(closed, "version", 1L);
        when(warehouseRepository.findByCode("WH-BR-016")).thenReturn(Optional.of(closed));
        stubSaveAndFlush();

        WarehouseResponse result = service.changeActive("WH-BR-016", new WarehouseActiveRequest(true, 1L));

        assertThat(result.active()).isTrue();
        verify(warehouseRepository, never()).countByTypeAndActiveTrue(any());
    }

    @Test
    @DisplayName("이미 같은 상태이면 저장 없이 현재 상태를 반환한다 (마지막 HQ 검사도 하지 않는다)")
    void changeActive_sameState() {
        Warehouse closedHq = Warehouse.of("WH-HQ-009", "폐쇄 창고", WarehouseType.HQ, "서울", null, false);
        ReflectionTestUtils.setField(closedHq, "version", 2L);
        when(warehouseRepository.findByCode("WH-HQ-009")).thenReturn(Optional.of(closedHq));

        WarehouseResponse result = service.changeActive("WH-HQ-009", new WarehouseActiveRequest(false, 2L));

        assertThat(result.active()).isFalse();
        verify(warehouseRepository, never()).saveAndFlush(any());
        verify(warehouseRepository, never()).countByTypeAndActiveTrue(any());
    }

    @Test
    @DisplayName("활성 변경: version이 다르면 CONCURRENT_MODIFICATION이다")
    void changeActive_versionMismatch() {
        when(warehouseRepository.findByCode("WH-BR-001")).thenReturn(Optional.of(branch));

        assertThatThrownBy(() -> service.changeActive("WH-BR-001", new WarehouseActiveRequest(false, 0L)))
                .satisfies(e -> assertError(e, CommonErrorCode.CONCURRENT_MODIFICATION));
        assertThat(branch.isActive()).isTrue();
    }

    @Test
    @DisplayName("활성 변경: 없는 창고이면 WAREHOUSE_NOT_FOUND이다")
    void changeActive_notFound() {
        when(warehouseRepository.findByCode("WH-XX-000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeActive("WH-XX-000", new WarehouseActiveRequest(false, 0L)))
                .satisfies(e -> assertError(e, StockErrorCode.WAREHOUSE_NOT_FOUND));
    }
}
