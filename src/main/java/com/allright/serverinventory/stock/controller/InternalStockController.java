package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.dto.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.StockCommandRequest;
import com.allright.serverinventory.stock.dto.StockCommandResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/stocks")
@RequiredArgsConstructor
@Tag(name = "Internal Stock", description = "서비스 간 재고 반영 API (Gateway 미노출)")
public class InternalStockController {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private final StockCommandService stockCommandService;
    private final StockQueryService stockQueryService;

    @Operation(summary = "재고 증가 + INBOUND 이력",
            description = """
                    창고 재고를 늘리고 INBOUND 이력을 남깁니다. 재고와 이력은 한 트랜잭션으로 처리됩니다.
                    - 재고 행이 없으면 0에서 새로 만들어 증가시킵니다.
                    - 같은 SKU·창고 라인은 합산해서 처리합니다.
                    - **멱등성:** commandId가 같고 본문도 같으면 재고를 다시 늘리지 않고 이전 결과를 200으로 반환합니다.
                      같은 commandId에 본문이 다르면 409 IDEMPOTENCY_KEY_REUSED 입니다.
                    - 타임아웃 등으로 결과를 모르면 **같은 commandId로 재시도**하거나 GET /internal/stocks/commands/{commandId}로 확인하세요.
                    - SKU 존재 여부는 검증하지 않으므로 호출 측에서 보장해야 합니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "반영 성공 (이미 처리된 명령이면 이전 결과)",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = StockCommandResponse.class))),
            @ApiResponse(responseCode = "400", description = "입력값 오류 또는 비활성 창고",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"lines[0].quantity","reason":"0보다 커야 합니다"}]}
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {"code":"INACTIVE_WAREHOUSE","message":"비활성 창고입니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                            """)
                            })),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """))),
            @ApiResponse(responseCode = "409", description = "같은 commandId로 다른 본문을 보냄",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                    {"code":"IDEMPOTENCY_KEY_REUSED","message":"같은 명령 ID로 다른 요청이 들어왔습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @PostMapping("/increase")
    public StockCommandResponse increase(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.increase(request);
    }

    @Operation(summary = "가용 검증 + 차감 + OUTBOUND 이력",
            description = """
                    가용 재고(현재고 - 예약 재고)를 확인한 뒤 재고를 줄이고 OUTBOUND 이력을 남깁니다.
                    - 요청한 라인 중 하나라도 부족하면 **아무것도 차감하지 않고** 409 INSUFFICIENT_STOCK을 반환합니다.
                      부족한 라인은 errors[]에 모두 담기며 field는 `SKU@창고코드`, reason은 `가용 N, 요청 M` 형식입니다.
                    - 재고 행이 없는 SKU는 가용 0으로 취급합니다.
                    - 같은 SKU·창고 라인은 합산해서 검증하고, 멱등성 규칙은 increase와 같습니다.
                    - 같은 재고 행에 대한 동시 차감은 잠금으로 직렬화되어 가용 재고를 넘어 차감되지 않습니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "차감 성공 (이미 처리된 명령이면 이전 결과)",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = StockCommandResponse.class))),
            @ApiResponse(responseCode = "400", description = "입력값 오류 또는 비활성 창고",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"lines[0].quantity","reason":"0보다 커야 합니다"}]}
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {"code":"INACTIVE_WAREHOUSE","message":"비활성 창고입니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                            """)
                            })),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """))),
            @ApiResponse(responseCode = "409", description = "가용 재고 부족 또는 같은 commandId로 다른 본문을 보냄",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INSUFFICIENT_STOCK", value = """
                                            {"code":"INSUFFICIENT_STOCK","message":"가용 재고가 부족합니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"ENG-OIL-5W30-1L@WH-HQ-001","reason":"가용 245, 요청 300"}]}
                                            """),
                                    @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                            {"code":"IDEMPOTENCY_KEY_REUSED","message":"같은 명령 ID로 다른 요청이 들어왔습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                            """)
                            }))
    })
    @PostMapping("/decrease")
    public StockCommandResponse decrease(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.decrease(request);
    }

    @Operation(summary = "재고 반영 명령의 커밋 여부 확인",
            description = """
                    commandId로 재고 반영이 커밋되었는지 확인하고, 커밋되었다면 그때의 결과를 반환합니다.
                    호출 측이 타임아웃으로 응답을 받지 못했을 때 결과를 확인하는 용도입니다.
                    - 200: 이미 반영됨. increase/decrease 응답과 같은 내용입니다.
                    - 404 STOCK_COMMAND_NOT_COMMITTED: 아직 반영되지 않음. 같은 commandId와 본문으로 increase/decrease를 다시 호출해도 안전합니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "반영됨",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = StockCommandResponse.class))),
            @ApiResponse(responseCode = "404", description = "아직 반영되지 않은 명령",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "STOCK_COMMAND_NOT_COMMITTED", value = """
                                    {"code":"STOCK_COMMAND_NOT_COMMITTED","message":"아직 반영되지 않은 재고 명령입니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @GetMapping("/commands/{commandId}")
    public StockCommandResponse getCommand(
            @Parameter(description = "재고 반영 요청에 사용한 commandId", example = "SO_SHIPMENT:SO-2026-0001")
            @PathVariable String commandId) {
        return stockCommandService.getCommand(commandId);
    }

    @Operation(summary = "지정 창고의 SKU별 가용 재고",
            description = """
                    창고 하나에 대해 SKU별 현재고, 예약 재고, 가용 재고(현재고 - 예약 재고)를 조회합니다. 읽기 전용입니다.
                    - 조회 시점의 스냅샷이므로 이후 출고가 가능함을 보장하지 않습니다. 실제 차감 시 decrease가 다시 검증합니다.
                    - SKU는 중복을 제거하고 요청한 순서대로 반환합니다. 재고 행이 없는 SKU는 모든 수량이 0입니다.
                    - 한 번에 최대 50개 SKU까지 조회할 수 있습니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = StockAvailabilityResponse.class))),
            @ApiResponse(responseCode = "400", description = "입력값 오류(SKU 없음·51개 이상 등) 또는 비활성 창고",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"skus","reason":"비어 있을 수 없습니다"}]}
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {"code":"INACTIVE_WAREHOUSE","message":"비활성 창고입니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                            """)
                            })),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @PostMapping("/availability")
    public StockAvailabilityResponse getAvailability(@Valid @RequestBody StockAvailabilityRequest request) {
        return stockQueryService.getAvailability(request);
    }
}
