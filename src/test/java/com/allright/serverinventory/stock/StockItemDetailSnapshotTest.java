package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.stock.domain.SourceType;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.dto.response.StockItemDetailResponse;
import com.allright.serverinventory.stock.repository.StockMovementRepository;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import com.allright.serverinventory.support.SeedItemClientConfig;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;

// 실제 DB가 필요한 통합 테스트 (Jenkins는 Postgres를 주입, 로컬은 SPRING_DATASOURCE_* 지정)
@SpringBootTest
@Import(SeedItemClientConfig.class)
class StockItemDetailSnapshotTest {

    static final String WH = "WH-HQ-TS";
    static final String SKU = "ENG-OIL-5W30-1L";
    static final String COMMAND = "TEST_SNAPSHOT:1";

    @Autowired
    StockQueryService queryService;
    @Autowired
    StockCommandService commandService;
    @Autowired
    WarehouseRepository warehouseRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;
    @MockitoSpyBean
    StockMovementRepository movementRepository;

    @BeforeEach
    void setUp() {
        cleanUp();
        warehouseRepository.save(Warehouse.of(WH, "스냅숏 테스트 창고", WarehouseType.HQ, null, null, true));
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from stock_movements where warehouse_code = ?", WH);
        jdbcTemplate.update("delete from stock_commands where command_id = ?", COMMAND);
        jdbcTemplate.update("delete from stocks where warehouse_code = ?", WH);
        warehouseRepository.findByCode(WH).ifPresent(warehouseRepository::delete);
    }

    @Test
    @DisplayName("부품 상세: 조회 도중 입고가 커밋돼도 현재고와 최근 이동은 같은 시점이다")
    void sameSnapshot() {
        // 재고를 읽은 뒤, 이동 이력을 읽기 직전에 다른 트랜잭션이 첫 입고를 커밋한다
        doAnswer(invocation -> {
            CompletableFuture.runAsync(() -> commandService.increase(new StockCommandRequest(
                    COMMAND, SourceType.PURCHASE_ORDER, "PO-TS-1", "HQ002",
                    List.of(new StockCommandRequest.Line(SKU, WH, 10))))).get(10, TimeUnit.SECONDS);
            // 저장소 프록시는 인터페이스라 callRealMethod 대신 스파이의 기본 응답(원본에 위임)을 사용
            return mockingDetails(movementRepository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(movementRepository).findTop5BySkuAndWarehouseCodeInOrderByOccurredAtDescIdDesc(anyString(), any());

        StockItemDetailResponse response = queryService.getItemDetail(SKU, WH, new Tenancy("HQ", "HQ"));

        assertThat(response.warehouses()).isEmpty();
        assertThat(response.recentMovements()).isEmpty();
    }
}
