package com.allright.serverinventory.warehouse;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.warehouse.controller.WarehouseController;
import com.allright.serverinventory.warehouse.service.WarehouseCommandService;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 컨트롤러에서 X-User-Role 헤더로 권한 검사가 실제로 적용되는지 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class WarehouseAuthorizationTest {

    static final String BASE = "/api/v1/inventory/warehouses";

    @Mock
    WarehouseQueryService warehouseQueryService;
    @Mock
    WarehouseCommandService warehouseCommandService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new WarehouseController(warehouseQueryService, warehouseCommandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private List<MockHttpServletRequestBuilder> writeRequests() {
        return List.of(
                post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"WH-HQ-099\",\"name\":\"창고\",\"type\":\"HQ\"}"),
                patch(BASE + "/WH-HQ-001").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"창고\",\"version\":0}"),
                patch(BASE + "/WH-HQ-001/active").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false,\"version\":0}")
        );
    }

    @Test
    @DisplayName("쓰기 API: 역할 헤더가 없으면 401이고 서비스를 호출하지 않는다")
    void write_withoutRole_unauthorized() throws Exception {
        for (MockHttpServletRequestBuilder request : writeRequests()) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
        verifyNoInteractions(warehouseCommandService);
    }

    @Test
    @DisplayName("쓰기 API: 권한이 없는 역할이면 403이고 서비스를 호출하지 않는다")
    void write_withOtherRole_forbidden() throws Exception {
        for (MockHttpServletRequestBuilder request : writeRequests()) {
            mockMvc.perform(request.header(AuthHeaders.ROLE, "BRANCH_STAFF"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        verifyNoInteractions(warehouseCommandService);
    }

    @Test
    @DisplayName("쓰기 API: HQ_MANAGER이면 서비스를 호출한다")
    void write_withManagerRole_callsService() throws Exception {
        List<MockHttpServletRequestBuilder> requests = writeRequests();
        mockMvc.perform(requests.get(0).header(AuthHeaders.ROLE, "HQ_MANAGER")).andExpect(status().isCreated());
        mockMvc.perform(requests.get(1).header(AuthHeaders.ROLE, "HQ_MANAGER")).andExpect(status().isOk());
        mockMvc.perform(requests.get(2).header(AuthHeaders.ROLE, "ADMIN")).andExpect(status().isOk());

        verify(warehouseCommandService).create(any());
        verify(warehouseCommandService).update(any(), any());
        verify(warehouseCommandService).changeActive(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"WAREHOUSE-01", "WH-BR-01", "WH-HQ-0001", "WH-HQ-１２３"})
    void create_rejectsInvalidCode(String code) throws Exception {
        mockMvc.perform(post(BASE).header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","name":"창고","type":"HQ"}
                                """.formatted(code)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("code"));
        verifyNoInteractions(warehouseCommandService);
    }

    @Test
    void create_acceptsLowercaseCode() throws Exception {
        mockMvc.perform(post(BASE).header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"wh-hq-099","name":"창고","type":"HQ"}
                                """))
                .andExpect(status().isCreated());
        verify(warehouseCommandService).create(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ㄱㄴㄷ", "ㅏㅗㅜ", "ㄱ ㅏ", "가"})
    void createAndUpdate_rejectJamoOnlyName(String name) throws Exception {
        mockMvc.perform(post(BASE).header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"WH-HQ-099","name":"%s","type":"HQ"}
                                """.formatted(name)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        mockMvc.perform(patch(BASE + "/WH-HQ-001").header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","version":0}
                                """.formatted(name)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        verifyNoInteractions(warehouseCommandService);
    }

    @Test
    @DisplayName("조회 API: 역할 헤더 없이도 호출된다")
    void read_withoutRole_ok() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isOk());
        mockMvc.perform(get(BASE + "/WH-HQ-001")).andExpect(status().isOk());
    }
}
