package com.allright.serverinventory.stock;

import com.allright.serverinventory.global.exception.GlobalExceptionHandler;
import com.allright.serverinventory.stock.controller.InternalStockController;
import com.allright.serverinventory.stock.dto.response.DailyStockMovementResponse;
import com.allright.serverinventory.stock.dto.response.StockCommandResponse;
import com.allright.serverinventory.stock.dto.response.StockReservationResponse;
import com.allright.serverinventory.stock.dto.response.StockSummaryResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockMovementQueryService;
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

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    @Mock
    StockMovementQueryService stockMovementQueryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new InternalStockController(stockCommandService, stockQueryService, stockMovementQueryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("일별 집계 API는 기간을 파싱하고 일자별 입출고 건수를 반환한다")
    void getDailyMovementsReturnsCounts() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 8);
        when(stockMovementQueryService.getDailyMovements(day, day))
                .thenReturn(new DailyStockMovementResponse(List.of(new DailyStockMovementResponse.Day(day, 12, 7))));

        mockMvc.perform(get("/internal/stocks/movements/daily").param("from", "2026-12-08").param("to", "2026-12-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].date").value("2026-12-08"))
                .andExpect(jsonPath("$.days[0].inbound").value(12))
                .andExpect(jsonPath("$.days[0].outbound").value(7));
    }

    @Test
    @DisplayName("일별 집계 API의 날짜가 누락되거나 파싱되지 않으면 400이다")
    void getDailyMovementsRejectsMissingOrMalformedDates() throws Exception {
        mockMvc.perform(get("/internal/stocks/movements/daily").param("to", "2026-12-08"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/internal/stocks/movements/daily").param("from", "wrong").param("to", "2026-12-08"))
                .andExpect(status().isBadRequest());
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

    @Test
    @DisplayName("예약 API는 라인별 현재고, 예약, 가용 수량을 반환한다")
    void postReserveReturnsReservedStocks() throws Exception {
        when(stockCommandService.reserve(any()))
                .thenReturn(new StockReservationResponse(List.of(
                        new StockReservationResponse.StockView("SKU-A",
                                "WH-HQ-001",
                                100,
                                30,
                                70))));

        mockMvc.perform(post("/internal/stocks/reserve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"commandId":"SO_RESERVE:SO-1","sourceType":"SALES_ORDER","sourceNo":"SO-1",
                                                         "performedBy":"HQ002",
                                                         "lines":[{"sku":"SKU-A","warehouseCode":"WH-HQ-001","quantity":20}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stocks[0].reservedQuantity").value(30))
                .andExpect(jsonPath("$.stocks[0].availableQuantity").value(70));
    }

    @Test
    @DisplayName("예약 해제 API는 해제 후 재고를 반환한다")
    void postReleaseReturnsStocks() throws Exception {
        when(stockCommandService.release(any()))
                .thenReturn(new StockReservationResponse(List.of(
                        new StockReservationResponse.StockView("SKU-A", "WH-HQ-001", 100, 10, 90))));

        mockMvc.perform(post("/internal/stocks/release")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"commandId":"SO_RELEASE:SO-1","sourceType":"SALES_ORDER","sourceNo":"SO-1",
                                 "performedBy":"HQ002",
                                 "lines":[{"sku":"SKU-A","warehouseCode":"WH-HQ-001","quantity":20}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stocks[0].reservedQuantity").value(10))
                .andExpect(jsonPath("$.stocks[0].availableQuantity").value(90));
    }

    @Test
    @DisplayName("예약분 출고 API는 이력 ID와 반영 후 현재고를 반환한다")
    void postShipReservedReturnsMovements() throws Exception {
        when(stockCommandService.shipReserved(any()))
                .thenReturn(new StockCommandResponse(List.of(101L),
                        List.of(new StockCommandResponse.StockView("SKU-A", "WH-HQ-001", 80))));

        mockMvc.perform(post("/internal/stocks/ship-reserved")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"commandId":"SO_SHIPMENT:SO-1","sourceType":"SALES_ORDER","sourceNo":"SO-1",
                                 "performedBy":"HQ002",
                                 "lines":[{"sku":"SKU-A","warehouseCode":"WH-HQ-001","quantity":20}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movementIds[0]").value(101))
                .andExpect(jsonPath("$.stocks[0].currentQuantity").value(80));
    }
}
