package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.stock.controller.StockController;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 컨트롤러가 소속 헤더를 읽어 서비스에 전달하는지 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class StockControllerTest {

    static final String URL = "/api/v1/inventory/stocks/ENG-OIL-5W30-1L/WH-HQ-001";

    @Mock
    StockQueryService stockQueryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StockController(stockQueryService))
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
}
