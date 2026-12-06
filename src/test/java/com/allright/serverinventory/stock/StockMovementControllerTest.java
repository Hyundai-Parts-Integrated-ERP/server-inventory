package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.stock.controller.StockMovementController;
import com.allright.serverinventory.stock.dto.StockMovementSearchCondition;
import com.allright.serverinventory.stock.service.StockMovementQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 컨트롤러가 헤더와 쿼리를 읽어 서비스에 전달하는지 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class StockMovementControllerTest {

    static final String ME = "/api/v1/inventory/stock-movements/me";

    @Mock
    StockMovementQueryService stockMovementQueryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StockMovementController(stockMovementQueryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("내 이력: 역할 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void me_withoutRole_unauthorized() throws Exception {
        mockMvc.perform(get(ME)
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "BR002")
                        .header(AuthHeaders.TENANCY_TYPE, "BRANCH")
                        .header(AuthHeaders.TENANCY_CODE, "WH-BR-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockMovementQueryService);
    }

    @Test
    @DisplayName("내 이력: 지점 직원이 아니면 403이고 서비스를 호출하지 않는다")
    void me_hqRole_forbidden() throws Exception {
        mockMvc.perform(get(ME)
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ002")
                        .header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .header(AuthHeaders.TENANCY_TYPE, "HQ")
                        .header(AuthHeaders.TENANCY_CODE, "HQ"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(stockMovementQueryService);
    }

    @Test
    @DisplayName("내 이력: 사번과 소속을 서비스에 전달하고 size 기본값은 20이다")
    void me_passesEmployeeNumberAndDefaultSize() throws Exception {
        mockMvc.perform(get(ME)
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "BR002")
                        .header(AuthHeaders.ROLE, "BRANCH_STAFF")
                        .header(AuthHeaders.TENANCY_TYPE, "BRANCH")
                        .header(AuthHeaders.TENANCY_CODE, "WH-BR-001"))
                .andExpect(status().isOk());

        verify(stockMovementQueryService).getMyMovements(
                new StockMovementSearchCondition(null, null, null, null, null, null, null),
                "BR002",
                new PageQuery(0, 20),
                new Tenancy("BRANCH", "WH-BR-001"));
    }

    @Test
    @DisplayName("내 이력: /me 경로는 단건 조회의 id로 해석되지 않는다")
    void me_isNotParsedAsId() throws Exception {
        mockMvc.perform(get(ME)
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "BR002")
                        .header(AuthHeaders.ROLE, "BRANCH_MANAGER")
                        .header(AuthHeaders.TENANCY_TYPE, "BRANCH")
                        .header(AuthHeaders.TENANCY_CODE, "WH-BR-001"))
                .andExpect(status().isOk());

        verify(stockMovementQueryService, never()).getMovement(any(), any());
    }
}
