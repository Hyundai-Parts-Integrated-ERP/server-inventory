package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.StockMovementResponse;
import com.allright.serverinventory.stock.dto.StockMovementSearchCondition;
import com.allright.serverinventory.stock.dto.StockMovementSort;
import com.allright.serverinventory.stock.exception.StockErrorCode;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.repository.StockMovementSpecs;
import com.allright.serverinventory.stock.service.StockMovementQueryService;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockMovementQueryServiceTest {

    static final String HQ_WH = "WH-HQ-001";
    static final String BR_WH = "WH-BR-001";
    static final String SKU = "A-SKU";
    static final Tenancy HQ = new Tenancy("HQ", "HQ");

    @Mock
    StockMovementRepository movementRepository;
    @Mock
    WarehouseRepository warehouseRepository;

    // 오늘은 2026-12-03 (Asia/Seoul)
    final Clock clock = Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"), ZoneId.of("Asia/Seoul"));

    // UNKNOWN으로 시작하는 SKU는 부품 정보가 없음
    final ItemClient itemClient = skus -> skus.stream()
            .filter(sku -> !sku.startsWith("UNKNOWN"))
            .map(sku -> new ItemInfo(sku, sku + " 이름", "분류", "EA", 10, true))
            .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));

    StockMovementQueryService service;

    @BeforeEach
    void setUp() {
        service = new StockMovementQueryService(movementRepository, warehouseRepository, itemClient, clock);
        lenient().when(warehouseRepository.findAll()).thenReturn(List.of(
                Warehouse.of(HQ_WH, "서울 창고", WarehouseType.HQ, "서울", null, true),
                Warehouse.of(BR_WH, "서울 강남지점", WarehouseType.BRANCH, "서울", HQ_WH, true)));
    }

    private PageResponse<StockMovementResponse> list(LocalDate from, LocalDate to, Tenancy tenancy, int size) {
        return service.getMovements(
                new StockMovementSearchCondition(null, null, null, null, null, from, to),
                StockMovementSort.parse(null), new PageQuery(0, size), tenancy);
    }

    private PageResponse<StockMovementResponse> myList(String employeeNumber, Tenancy tenancy) {
        return service.getMyMovements(
                new StockMovementSearchCondition(null, null, null, null, null, null, null, null),
                employeeNumber, new PageQuery(0, 20), tenancy);
    }

    private void givenPage(Page<StockMovement> page) {
        when(movementRepository.findAll(
                org.mockito.ArgumentMatchers.<Specification<StockMovement>>any(), any(Pageable.class)))
                .thenReturn(page);
    }

    private StockMovement movement(String sku, String warehouseCode) {
        OffsetDateTime at = OffsetDateTime.parse("2026-12-01T10:00:00+09:00");
        return StockMovement.builder()
                .id(1L).sku(sku).warehouseCode(warehouseCode).type(MovementType.OUTBOUND)
                .quantity(-30).balanceAfter(245)
                .sourceType(SourceType.SALES_ORDER).sourceNo("SO-2026-0012")
                .performedBy("HQ002").occurredAt(at).recordedAt(at)
                .build();
    }

    private StockMovement movement(String sku) {
        return movement(sku, HQ_WH);
    }

    private void assertErrorCode(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    private void givenWarehouse(String code, String name, WarehouseType type) {
        when(warehouseRepository.findByCode(code))
                .thenReturn(Optional.of(Warehouse.of(code, name, type, "서울", null, true)));
    }

    @Test
    @DisplayName("목록: 기간을 생략하면 오늘까지 최근 30일을 조회한다")
    void defaultPeriod() {
        givenPage(Page.empty(PageRequest.of(0, 50)));

        try (MockedStatic<StockMovementSpecs> specs = mockStatic(StockMovementSpecs.class)) {
            specs.when(() -> StockMovementSpecs.matches(any(), any(), any(), any()))
                    .thenReturn((Specification<StockMovement>) (root, query, cb) -> null);

            list(null, null, HQ, 50);

            specs.verify(() -> StockMovementSpecs.matches(
                    new StockMovementSearchCondition(null, null, null, null, null, null, null),
                    Set.of(HQ_WH, BR_WH),
                    OffsetDateTime.parse("2026-11-03T00:00:00+09:00"),
                    OffsetDateTime.parse("2026-12-04T00:00:00+09:00")));
        }
    }

    @Test
    @DisplayName("목록: 시작일과 종료일을 포함해 365일이면 조회된다")
    void periodOf365Days_allowed() {
        givenPage(Page.empty(PageRequest.of(0, 50)));

        assertThatCode(() -> list(LocalDate.of(2025, 12, 4), LocalDate.of(2026, 12, 3), HQ, 50))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("목록: 조회 기간이 365일을 넘으면 PERIOD_TOO_LONG이다")
    void periodTooLong() {
        assertErrorCode(() -> list(LocalDate.of(2025, 12, 3), LocalDate.of(2026, 12, 3), HQ, 50),
                CommonErrorCode.PERIOD_TOO_LONG);

        verifyNoInteractions(movementRepository);
    }

    @Test
    @DisplayName("목록: from이 to보다 늦으면 VALIDATION_ERROR이다")
    void fromAfterTo() {
        assertThatThrownBy(() -> list(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 2), HQ, 50))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
                    assertThat(e.getErrors()).extracting(ErrorResponse.FieldViolation::field)
                            .containsExactly("from");
                });

        verifyNoInteractions(movementRepository);
    }

    @Test
    @DisplayName("목록: 볼 수 있는 창고가 없으면 이력을 조회하지 않고 빈 결과이다")
    void noVisibleWarehouse_empty() {
        PageResponse<StockMovementResponse> result = list(null, null, new Tenancy("BRANCH", HQ_WH), 50);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        verifyNoInteractions(movementRepository);
    }

    @Test
    @DisplayName("목록: 부품 이름과 창고 이름을 붙이고 페이지 정보를 돌려준다")
    void mapsResponse() {
        givenPage(new PageImpl<>(List.of(movement(SKU)), PageRequest.of(0, 1), 3));

        PageResponse<StockMovementResponse> result = list(null, null, HQ, 1);

        assertThat(result.content()).singleElement().satisfies(response -> {
            assertThat(response.itemName()).isEqualTo(SKU + " 이름");
            assertThat(response.warehouseName()).isEqualTo("서울 창고");
            assertThat(response.quantity()).isEqualTo(-30);
            assertThat(response.performedByName()).isNull();
        });
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(1);
        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.totalPages()).isEqualTo(3);
    }

    @Test
    @DisplayName("목록: 부품 정보가 없으면 부품 이름은 null이다")
    void unknownItem_nullName() {
        givenPage(new PageImpl<>(List.of(movement("UNKNOWN-SKU")), PageRequest.of(0, 50), 1));

        assertThat(list(null, null, HQ, 50).content())
                .singleElement()
                .satisfies(response -> assertThat(response.itemName()).isNull());
    }

    @Test
    @DisplayName("단건: 본사는 모든 창고의 이력을 조회한다")
    void getMovement_hq() {
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement(SKU)));
        givenWarehouse(HQ_WH, "서울 창고", WarehouseType.HQ);

        StockMovementResponse response = service.getMovement(1L, HQ);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.quantity()).isEqualTo(-30);
        assertThat(response.warehouseName()).isEqualTo("서울 창고");
        assertThat(response.itemName()).isEqualTo(SKU + " 이름");
    }

    @Test
    @DisplayName("단건: 지점은 자기 지점 창고의 이력을 조회한다")
    void getMovement_branchOwn() {
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement(SKU, BR_WH)));
        givenWarehouse(BR_WH, "서울 강남지점", WarehouseType.BRANCH);

        StockMovementResponse response = service.getMovement(1L, new Tenancy("BRANCH", BR_WH));

        assertThat(response.warehouseCode()).isEqualTo(BR_WH);
        assertThat(response.warehouseName()).isEqualTo("서울 강남지점");
    }

    @Test
    @DisplayName("단건: 지점이 다른 창고의 이력을 조회하면 MOVEMENT_NOT_FOUND이다")
    void getMovement_branchOther_notFound() {
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement(SKU, HQ_WH)));
        givenWarehouse(HQ_WH, "서울 창고", WarehouseType.HQ);

        assertErrorCode(() -> service.getMovement(1L, new Tenancy("BRANCH", BR_WH)),
                StockErrorCode.MOVEMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("단건: 없는 이력이면 MOVEMENT_NOT_FOUND이다")
    void getMovement_missing_notFound() {
        when(movementRepository.findById(1L)).thenReturn(Optional.empty());

        assertErrorCode(() -> service.getMovement(1L, HQ), StockErrorCode.MOVEMENT_NOT_FOUND);

        verifyNoInteractions(warehouseRepository);
    }

    @Test
    @DisplayName("단건: 이력의 창고 정보가 없으면 MOVEMENT_NOT_FOUND이다")
    void getMovement_missingWarehouse_notFound() {
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement(SKU, "WH-XX-999")));
        when(warehouseRepository.findByCode("WH-XX-999")).thenReturn(Optional.empty());

        assertErrorCode(() -> service.getMovement(1L, HQ), StockErrorCode.MOVEMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("단건: 부품 정보가 없으면 부품 이름은 null이다")
    void getMovement_unknownItem_nullName() {
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement("UNKNOWN-SKU")));
        givenWarehouse(HQ_WH, "서울 창고", WarehouseType.HQ);

        StockMovementResponse response = service.getMovement(1L, HQ);

        assertThat(response.itemName()).isNull();
        assertThat(response.quantity()).isEqualTo(-30);
    }

    @Test
    @DisplayName("내 이력: 로그인 사번을 처리자 조건으로 조회한다")
    void getMyMovements_addsPerformer() {
        givenPage(Page.empty(PageRequest.of(0, 20)));

        try (MockedStatic<StockMovementSpecs> specs = mockStatic(StockMovementSpecs.class)) {
            specs.when(() -> StockMovementSpecs.matches(any(), any(), any(), any()))
                    .thenReturn((Specification<StockMovement>) (root, query, cb) -> null);

            myList("BR002", HQ);

            specs.verify(() -> StockMovementSpecs.matches(
                    eq(new StockMovementSearchCondition(null, null, null, null, null, null, null, "BR002")),
                    any(), any(), any()));
        }
    }

    @Test
    @DisplayName("내 이력: 지점은 자기 지점 창고로 제한해 조회한다")
    void getMyMovements_limitsToOwnBranch() {
        givenPage(Page.empty(PageRequest.of(0, 20)));

        try (MockedStatic<StockMovementSpecs> specs = mockStatic(StockMovementSpecs.class)) {
            specs.when(() -> StockMovementSpecs.matches(any(), any(), any(), any()))
                    .thenReturn((Specification<StockMovement>) (root, query, cb) -> null);

            myList("BR002", new Tenancy("BRANCH", BR_WH));

            specs.verify(() -> StockMovementSpecs.matches(any(), eq(Set.of(BR_WH)), any(), any()));
        }
    }

    @Test
    @DisplayName("내 이력: 사번이 없거나 비어 있으면 UNAUTHENTICATED이다")
    void getMyMovements_blankEmployee_unauthenticated() {
        for (String employeeNumber : Arrays.asList(null, "", "  ")) {
            assertErrorCode(() -> myList(employeeNumber, HQ), CommonErrorCode.UNAUTHENTICATED);
        }

        verifyNoInteractions(movementRepository);
    }
}
