package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.stock.controller.MobileController;
import com.allright.serverinventory.stock.dto.response.MobileSummaryResponse;
import com.allright.serverinventory.stock.service.StockQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 역할, 소속 헤더 검사와 서비스 전달을 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class MobileControllerTest {

    static final String URL = "/api/v1/inventory/mobile/summary";

    @Mock
    StockQueryService stockQueryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new MobileController(stockQueryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // 테스트마다 필요한 헤더만 바꿔서 씀
    private MockHttpServletRequestBuilder request(String role, String type, String code) {
        MockHttpServletRequestBuilder builder = get(URL);
        if (role != null) {
            builder.header(AuthHeaders.ROLE, role);
        }
        if (type != null) {
            builder.header(AuthHeaders.TENANCY_TYPE, type);
        }
        if (code != null) {
            builder.header(AuthHeaders.TENANCY_CODE, code);
        }
        return builder;
    }

    @Test
    @DisplayName("역할 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void withoutRole_unauthorized() throws Exception {
        mockMvc.perform(request(null, "BRANCH", "WH-BR-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("지점 직원이 아닌 역할이면 403이고 서비스를 호출하지 않는다")
    void notBranchRole_forbidden() throws Exception {
        mockMvc.perform(request("HQ_MANAGER", "HQ", "HQ"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("소속 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void withoutTenancy_unauthorized() throws Exception {
        mockMvc.perform(request("BRANCH_STAFF", null, null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockQueryService);
    }

    @Test
    @DisplayName("소속 헤더를 Tenancy로 바꿔 서비스에 전달하고 응답 필드를 내려준다")
    void passesTenancy_returnsSummary() throws Exception {
        Tenancy tenancy = new Tenancy("BRANCH", "WH-BR-001");
        when(stockQueryService.getMobileSummary(tenancy))
                .thenReturn(new MobileSummaryResponse(1, 2, List.of(), List.of()));

        mockMvc.perform(request("BRANCH_STAFF", "BRANCH", "WH-BR-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awaitingReceiptCount").value(1))
                .andExpect(jsonPath("$.lowStockSkuCount").value(2))
                .andExpect(jsonPath("$.recentMovements").isEmpty())
                .andExpect(jsonPath("$.unavailableServices").isEmpty());

        verify(stockQueryService).getMobileSummary(tenancy);
    }
}
