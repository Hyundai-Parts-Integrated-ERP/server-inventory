package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.stock.controller.StockAdjustmentController;
import com.allright.serverinventory.stock.domain.AdjustmentReason;
import com.allright.serverinventory.stock.dto.request.StockAdjustmentRequest;
import com.allright.serverinventory.stock.service.StockCommandService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 조정 사유 코드를 enum으로 받는지 HTTP 요청으로 확인한다 (DB 불필요)
@ExtendWith(MockitoExtension.class)
class StockAdjustmentControllerTest {

    static final String URL = "/api/v1/inventory/stock-adjustments";

    @Mock
    StockCommandService stockCommandService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StockAdjustmentController(stockCommandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String body(String reasonCode) {
        return """
                { "sku": "BAT-12V-60", "warehouseCode": "WH-BR-001", "adjustmentType": "DECREASE",
                  "quantity": 1, "reasonCode": "%s" }
                """.formatted(reasonCode);
    }

    @Test
    @DisplayName("분실(LOST) 사유를 받아 서비스에 전달한다")
    void lostReason_passed() throws Exception {
        mockMvc.perform(post(URL)
                        .header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("LOST")))
                .andExpect(status().isOk());

        ArgumentCaptor<StockAdjustmentRequest> request = ArgumentCaptor.forClass(StockAdjustmentRequest.class);
        verify(stockCommandService).adjust(anyString(), eq("HQ001"), request.capture());
        assertThat(request.getValue().reasonCode()).isEqualTo(AdjustmentReason.LOST);
    }

    @Test
    @DisplayName("목록에 없는 사유 코드는 400이고 서비스를 호출하지 않는다")
    void unknownReason_rejected() throws Exception {
        mockMvc.perform(post(URL)
                        .header(AuthHeaders.ROLE, "HQ_MANAGER")
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("STOLEN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(stockCommandService);
    }
}
