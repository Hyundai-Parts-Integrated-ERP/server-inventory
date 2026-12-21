package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.stock.controller.FieldStockController;
import com.allright.serverinventory.stock.domain.InboundReason;
import com.allright.serverinventory.stock.domain.UsageReason;
import com.allright.serverinventory.stock.dto.request.FieldInboundRequest;
import com.allright.serverinventory.stock.dto.request.FieldOutboundRequest;
import com.allright.serverinventory.stock.service.StockCommandService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 컨트롤러가 역할과 헤더를 검사하고 서비스에 전달하는지 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class FieldStockControllerTest {

    static final String URL = "/api/v1/inventory/field/outbound";
    static final String INBOUND_URL = "/api/v1/inventory/field/inbound";
    static final String KEY = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    static final String BODY = """
            {
                "sku": "ENG-OIL-5W30-1L",
                "warehouseCode": "WH-BR-001",
                "quantity": 2,
                "usageReason": "REPAIR",
                "workOrderNo": "WO-2026-0123",
                "memo": "엔진오일 교환"
            }
            """;

    static final String INBOUND_BODY = """
            {
                "sku": "ENG-OIL-5W30-1L",
                "warehouseCode": "WH-BR-001",
                "quantity": 5,
                "reasonCode": "RETURN_FROM_CUSTOMER",
                "memo": "고객 반품 입고"
            }
            """;

    @Mock
    StockCommandService stockCommandService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FieldStockController(stockCommandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // 모든 헤더가 갖춰진 요청. 테스트마다 필요한 헤더만 바꿔서 씀
    private MockHttpServletRequestBuilder request(String role, String employee, String type, String code) {
        MockHttpServletRequestBuilder builder = post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", KEY)
                .content(BODY);
        if (role != null) {
            builder.header(AuthHeaders.ROLE, role);
        }
        if (employee != null) {
            builder.header(AuthHeaders.EMPLOYEE_NUMBER, employee);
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
        mockMvc.perform(request(null, "BR001", "BRANCH", "WH-BR-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("지점 직원이 아닌 역할은 403이고 서비스를 호출하지 않는다")
    void nonBranchRole_forbidden() throws Exception {
        for (String role : new String[]{"ADMIN", "HQ_MANAGER"}) {
            mockMvc.perform(request(role, "HQ001", "HQ", "WH-HQ-001"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("사번 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void withoutEmployeeNumber_unauthorized() throws Exception {
        mockMvc.perform(request("BRANCH_STAFF", null, "BRANCH", "WH-BR-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("소속 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void withoutTenancy_unauthorized() throws Exception {
        mockMvc.perform(request("BRANCH_STAFF", "BR001", null, null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("지점 직원이면 키, 사번, 소속, 본문을 서비스에 전달한다")
    void branchMember_passesHeadersToService() throws Exception {
        for (String role : new String[]{"BRANCH_STAFF", "BRANCH_MANAGER"}) {
            mockMvc.perform(request(role, "BR001", "BRANCH", "WH-BR-001"))
                    .andExpect(status().isOk());
        }

        // 두 역할 모두 통과하므로 두 번 호출됨
        verify(stockCommandService, times(2)).fieldOutbound(
                eq(KEY), eq("BR001"), eq(new Tenancy("BRANCH", "WH-BR-001")),
                eq(new FieldOutboundRequest("ENG-OIL-5W30-1L", "WH-BR-001", 2,
                        UsageReason.REPAIR, "WO-2026-0123", "엔진오일 교환")));
    }

    @Test
    @DisplayName("본문이 형식에 맞지 않으면 400이고 서비스를 호출하지 않는다")
    void invalidBody_badRequest() throws Exception {
        String invalid = """
                { "sku": "eng-oil", "warehouseCode": "WH-BR-001", "quantity": 0, "usageReason": "REPAIR" }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", KEY)
                        .header(AuthHeaders.ROLE, "BRANCH_STAFF")
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "BR001")
                        .header(AuthHeaders.TENANCY_TYPE, "BRANCH")
                        .header(AuthHeaders.TENANCY_CODE, "WH-BR-001")
                        .content(invalid))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(stockCommandService);
    }

    // 입고 요청. 출고와 같은 방식으로 필요한 헤더만 바꿔서 씀
    private MockHttpServletRequestBuilder inboundRequest(String role, String employee, String type, String code) {
        MockHttpServletRequestBuilder builder = post(INBOUND_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", KEY)
                .content(INBOUND_BODY);
        if (role != null) {
            builder.header(AuthHeaders.ROLE, role);
        }
        if (employee != null) {
            builder.header(AuthHeaders.EMPLOYEE_NUMBER, employee);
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
    @DisplayName("입고: 역할 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void inbound_withoutRole_unauthorized() throws Exception {
        mockMvc.perform(inboundRequest(null, "BR001", "BRANCH", "WH-BR-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("입고: 지점 직원이 아닌 역할은 403이고 서비스를 호출하지 않는다")
    void inbound_nonBranchRole_forbidden() throws Exception {
        for (String role : new String[]{"ADMIN", "HQ_MANAGER"}) {
            mockMvc.perform(inboundRequest(role, "HQ001", "HQ", "WH-HQ-001"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("입고: 사번 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void inbound_withoutEmployeeNumber_unauthorized() throws Exception {
        mockMvc.perform(inboundRequest("BRANCH_STAFF", null, "BRANCH", "WH-BR-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("입고: 소속 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void inbound_withoutTenancy_unauthorized() throws Exception {
        mockMvc.perform(inboundRequest("BRANCH_STAFF", "BR001", null, null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(stockCommandService);
    }

    @Test
    @DisplayName("입고: 지점 직원이면 키, 사번, 소속, 본문을 서비스에 전달한다")
    void inbound_branchMember_passesHeadersToService() throws Exception {
        for (String role : new String[]{"BRANCH_STAFF", "BRANCH_MANAGER"}) {
            mockMvc.perform(inboundRequest(role, "BR001", "BRANCH", "WH-BR-001"))
                    .andExpect(status().isOk());
        }

        // 두 역할 모두 통과하므로 두 번 호출됨
        verify(stockCommandService, times(2)).fieldInbound(
                eq(KEY), eq("BR001"), eq(new Tenancy("BRANCH", "WH-BR-001")),
                eq(new FieldInboundRequest("ENG-OIL-5W30-1L", "WH-BR-001", 5,
                        InboundReason.RETURN_FROM_CUSTOMER, "고객 반품 입고")));
    }

    @Test
    @DisplayName("입고: 본문이 형식에 맞지 않으면 400이고 서비스를 호출하지 않는다")
    void inbound_invalidBody_badRequest() throws Exception {
        String invalid = """
                { "sku": "eng-oil", "warehouseCode": "WH-BR-001", "quantity": 0, "reasonCode": "FOUND" }
                """;

        mockMvc.perform(post(INBOUND_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", KEY)
                        .header(AuthHeaders.ROLE, "BRANCH_STAFF")
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "BR001")
                        .header(AuthHeaders.TENANCY_TYPE, "BRANCH")
                        .header(AuthHeaders.TENANCY_CODE, "WH-BR-001")
                        .content(invalid))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(stockCommandService);
    }
}
