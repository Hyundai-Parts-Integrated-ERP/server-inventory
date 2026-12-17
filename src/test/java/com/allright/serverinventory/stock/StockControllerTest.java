package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.StockSearchCondition;
import com.allright.serverinventory.stock.dto.StockSort;
import com.allright.serverinventory.stock.controller.StockController;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 컨트롤러가 소속 헤더를 읽어 서비스에 전달하는지 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class StockControllerTest {

    static final String URL = "/api/v1/inventory/stocks/ENG-OIL-5W30-1L/WH-HQ-001";

    @Mock
    StockQueryService stockQueryService;
    @Mock
    StockCommandService stockCommandService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StockController(stockQueryService, stockCommandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("소속 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void withoutTenancy_unauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("소속 헤더를 Tenancy로 바꿔 서비스에 전달한다")
    void passesTenancy() throws Exception {
        mockMvc.perform(get(URL)
                        .header(AuthHeaders.TENANCY_TYPE, "BRANCH")
                        .header(AuthHeaders.TENANCY_CODE, "WH-BR-001"))
                .andExpect(status().isOk());

        verify(stockQueryService).getStock("ENG-OIL-5W30-1L", "WH-HQ-001", new Tenancy("BRANCH", "WH-BR-001"));
    }

    static final String LIST = "/api/v1/inventory/stocks";
    static final Tenancy HQ = new Tenancy("HQ", "HQ");

    @Test
    @DisplayName("목록: 쿼리를 조건, 정렬, 페이지로 바꿔 서비스에 전달한다")
    void list_passesQuery() throws Exception {
        mockMvc.perform(get(LIST + "?keyword=OIL&warehouseCodes=WH-HQ-001,WH-HQ-002&status=LOW&page=1&size=5&sort=currentQuantity,desc")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());

        verify(stockQueryService).getStocks(
                new StockSearchCondition("OIL", List.of("WH-HQ-001", "WH-HQ-002"), List.of(StockStatus.LOW)),
                new StockSort(StockSort.Field.CURRENT_QUANTITY, true),
                new PageQuery(1, 5),
                HQ);
    }

    @Test
    @DisplayName("목록: status는 콤마와 반복 파라미터 모두 여러 값으로 받는다")
    void list_multipleStatuses() throws Exception {
        mockMvc.perform(get(LIST + "?status=LOW,OUT")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());
        mockMvc.perform(get(LIST + "?status=LOW&status=OUT")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());

        verify(stockQueryService, times(2)).getStocks(
                new StockSearchCondition(null, null, List.of(StockStatus.LOW, StockStatus.OUT)),
                new StockSort(StockSort.Field.SKU, false),
                new PageQuery(0, 20),
                HQ);
    }

    @Test
    @DisplayName("목록: 쿼리가 없으면 page 0, size 20, sku 오름차순이다")
    void list_defaults() throws Exception {
        mockMvc.perform(get(LIST)
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());

        verify(stockQueryService).getStocks(
                new StockSearchCondition(null, null, null),
                new StockSort(StockSort.Field.SKU, false),
                new PageQuery(0, 20),
                HQ);
    }

    @Test
    @DisplayName("목록: 잘못된 size는 400이고 서비스를 호출하지 않는다")
    void list_invalidSize() throws Exception {
        mockMvc.perform(get(LIST + "?size=101")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("목록: status 중 하나라도 없는 값이면 400이고 서비스를 호출하지 않는다")
    void list_invalidStatus() throws Exception {
        mockMvc.perform(get(LIST + "?status=LOW,WRONG")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("status"));

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("목록·KPI: 소속 헤더가 없으면 입력값 오류보다 401이 먼저이다")
    void listAndSummary_withoutTenancy() throws Exception {
        mockMvc.perform(get(LIST + "?size=101")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(LIST + "/summary")).andExpect(status().isUnauthorized());

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("KPI: summary 경로는 단건 조회가 아니라 KPI로 처리한다")
    void summary_route() throws Exception {
        mockMvc.perform(get(LIST + "/summary?warehouseCodes=WH-HQ-001")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());

        verify(stockQueryService).getSummary(List.of("WH-HQ-001"), HQ);
    }

    @Test
    @DisplayName("부품 상세: items 경로는 단건 조회가 아니라 부품 상세로 처리한다")
    void itemDetail_route() throws Exception {
        mockMvc.perform(get(LIST + "/items/ENG-OIL-5W30-1L?warehouseCode=WH-HQ-001")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());

        verify(stockQueryService).getItemDetail("ENG-OIL-5W30-1L", "WH-HQ-001", HQ);
    }

    @Test
    @DisplayName("부품 상세: 소속 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void itemDetail_withoutTenancy() throws Exception {
        mockMvc.perform(get(LIST + "/items/ENG-OIL-5W30-1L")).andExpect(status().isUnauthorized());

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("경로: SKU가 대문자 ITEMS여도 단건 조회로 처리한다 (items 경로는 소문자만 해당)")
    void upperCaseItemsSku_isSingleStock() throws Exception {
        mockMvc.perform(get(LIST + "/ITEMS/WH-HQ-001")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isOk());

        verify(stockQueryService).getStock("ITEMS", "WH-HQ-001", HQ);
    }

    static final String THRESHOLDS = "/api/v1/inventory/stocks/ENG-OIL-5W30-1L/WH-HQ-001/thresholds";

    @Test
    @DisplayName("기준 설정: 음수 값은 400 VALIDATION_ERROR이고 서비스를 호출하지 않는다")
    void rejectsNegativeValue() throws Exception {
        mockMvc.perform(patch(THRESHOLDS)
                        .header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"safetyStockOverride\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("기준 설정: 역할 헤더가 없으면 401, ADMIN과 HQ_MANAGER 외는 403")
    void requiresWarehouseManagerRole() throws Exception {
        mockMvc.perform(patch(THRESHOLDS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"safetyStockOverride\":100}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(patch(THRESHOLDS).header(AuthHeaders.ROLE, "BRANCH_MANAGER")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"safetyStockOverride\":100}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(stockCommandService);
    }
}
