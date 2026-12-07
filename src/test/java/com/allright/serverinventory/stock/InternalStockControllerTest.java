package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.stock.controller.InternalStockController;
import com.allright.serverinventory.stock.dto.StockSummaryResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 내부 재고 KPI의 요청 파라미터 전달과 응답 형식을 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class InternalStockControllerTest {

    static final String URL = "/internal/stocks/summary";

    @Mock
    StockCommandService stockCommandService;
    @Mock
    StockQueryService stockQueryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new InternalStockController(stockCommandService, stockQueryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("branchCode 없이 호출하면 서비스에 null을 넘기고 KPI 4개를 반환한다")
    void getSummaryWithoutBranchCode() throws Exception {
        when(stockQueryService.getInternalSummary(null))
                .thenReturn(new StockSummaryResponse(40, 4, 3, 2));

        // 인증 헤더 없이 호출함 (내부 API는 헤더를 검사하지 않음)
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSku").value(40))
                .andExpect(jsonPath("$.lowStockCount").value(4))
                .andExpect(jsonPath("$.outOfStockCount").value(3))
                .andExpect(jsonPath("$.adjustmentCountLast7Days").value(2));

        verify(stockQueryService).getInternalSummary(null);
    }

    @Test
    @DisplayName("branchCode를 보내면 그 값을 서비스에 넘긴다")
    void getSummaryWithBranchCode() throws Exception {
        when(stockQueryService.getInternalSummary("WH-BR-001"))
                .thenReturn(new StockSummaryResponse(2, 0, 1, 1));

        mockMvc.perform(get(URL).param("branchCode", "WH-BR-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSku").value(2));

        verify(stockQueryService).getInternalSummary("WH-BR-001");
    }
}
