package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.dto.response.DailyStockMovementResponse;
import com.allright.serverinventory.stock.dto.request.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.response.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.dto.response.StockCommandResponse;
import com.allright.serverinventory.stock.dto.response.StockReservationResponse;
import com.allright.serverinventory.stock.dto.response.StockSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

import java.time.LocalDate;

@Tag(name = "Internal Stock", description = "서비스 간 재고 반영 · 조회 (Gateway 미노출)")
public interface InternalStockControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "일별 입출고 이력 건수",
            description = """
            내부 서비스용으로 전체 창고의 INBOUND·OUTBOUND 이력 건수를 반환함
            - Asia/Seoul 기준 `from`과 `to`를 모두 포함하며 최대 30일 조회 가능
            - 이력이 없는 날은 건수를 0으로 채우고 날짜 오름차순으로 반환함
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = DailyStockMovementResponse.class))),
            @ApiResponse(responseCode = "400", description = "날짜 누락, 형식 오류, 시작일·종료일 순서 오류 또는 기간 초과",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    })
    DailyStockMovementResponse getDailyMovements(
            @Parameter(description = "시작일", example = "2026-12-01") LocalDate from,
            @Parameter(description = "종료일", example = "2026-12-08") LocalDate to);


    @Operation(summary = "재고 증가",
            description = """
            창고 재고를 늘리고 INBOUND 이력을 남김
            - 재고와 이력은 한 트랜잭션으로 처리됨
            - 재고 행이 없으면 0에서 새로 만들어 증가시킴
            - 같은 SKU, 창고 라인은 합산해서 처리함
            - `commandId`와 본문이 같은 재요청은 다시 반영하지 않고 이전 결과를 200으로 반환함
            - 응답을 받지 못하면 같은 `commandId`로 재시도하거나 명령 조회 API로 확인해야 함
            - SKU 존재 여부는 검증하지 않으므로 호출 측에서 보장해야 함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "반영 성공. 이미 처리된 명령이면 이전 결과임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockCommandResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 없거나 수량, 길이가 범위를 벗어난 경우
                            - `INACTIVE_WAREHOUSE`: 비활성 창고가 포함된 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "lines[0].quantity", "reason": "0보다 커야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {
                                                "code": "INACTIVE_WAREHOUSE",
                                                "message": "비활성 창고입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `WAREHOUSE_NOT_FOUND`: 존재하지 않는 창고가 포함된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {
                                        "code": "WAREHOUSE_NOT_FOUND",
                                        "message": "창고를 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `IDEMPOTENCY_KEY_REUSED`: 같은 `commandId`로 다른 본문을 보낸 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                    {
                                        "code": "IDEMPOTENCY_KEY_REUSED",
                                        "message": "같은 명령 ID로 다른 요청이 들어왔습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    StockCommandResponse increase(StockCommandRequest request);

    @Operation(summary = "재고 차감",
            description = """
            가용 재고(현재고 - 예약 재고)를 확인한 뒤 재고를 줄이고 OUTBOUND 이력을 남김
            - 라인 하나라도 부족하면 아무것도 차감하지 않고 409를 반환함
            - 부족한 라인은 `errors[]`에 모두 담김. `field`는 `SKU@창고코드`, `reason`은 `가용 N, 요청 M` 형식임
            - 재고 행이 없는 SKU는 가용 0으로 처리함
            - 같은 SKU, 창고 라인은 합산해서 검증함
            - 같은 재고의 동시 차감은 잠금으로 직렬화되어 가용 재고를 넘지 않음
            - 멱등성 규칙은 재고 증가와 같음
            - 처리 후 현재고가 안전재고 이상에서 미만으로 내려가면, 커밋 뒤 Notification에 `STOCK_LOW` 알림을 보냄. 알림 실패는 응답에 영향 없음
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "차감 성공. 이미 처리된 명령이면 이전 결과임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockCommandResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 없거나 수량, 길이가 범위를 벗어난 경우
                            - `INACTIVE_WAREHOUSE`: 비활성 창고가 포함된 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "lines[0].quantity", "reason": "0보다 커야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {
                                                "code": "INACTIVE_WAREHOUSE",
                                                "message": "비활성 창고입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `WAREHOUSE_NOT_FOUND`: 존재하지 않는 창고가 포함된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {
                                        "code": "WAREHOUSE_NOT_FOUND",
                                        "message": "창고를 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `INSUFFICIENT_STOCK`: 가용 재고가 부족한 라인이 있는 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `commandId`로 다른 본문을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INSUFFICIENT_STOCK", value = """
                                            {
                                                "code": "INSUFFICIENT_STOCK",
                                                "message": "가용 재고가 부족합니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "ENG-OIL-5W30-1L@WH-HQ-001", "reason": "가용 245, 요청 300" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                            {
                                                "code": "IDEMPOTENCY_KEY_REUSED",
                                                "message": "같은 명령 ID로 다른 요청이 들어왔습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    StockCommandResponse decrease(StockCommandRequest request);

    @Operation(summary = "재고 반영 명령 조회",
            description = """
            `commandId`의 재고 반영이 커밋되었는지 확인하고 그때의 결과를 반환함
            - 호출 측이 타임아웃 등으로 응답을 받지 못했을 때 사용함
            - 200이면 이미 반영된 것이며 증가, 차감, 예약분 출고 응답과 같은 내용임
            - 예약, 해제 명령은 이동 이력이 없어 `movementIds`, `stocks`가 빈 목록이며 반영 여부만 확인함
            - 404이면 아직 반영되지 않은 것이며 같은 `commandId`와 본문으로 다시 요청해도 안전함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "반영된 명령임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockCommandResponse.class))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `STOCK_COMMAND_NOT_COMMITTED`: 아직 반영되지 않은 명령인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "STOCK_COMMAND_NOT_COMMITTED", value = """
                                    {
                                        "code": "STOCK_COMMAND_NOT_COMMITTED",
                                        "message": "아직 반영되지 않은 재고 명령입니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    StockCommandResponse getCommand(
            @Parameter(description = "재고 반영 요청에 사용한 `commandId`", example = "SO_SHIPMENT:SO-2026-0001")
            String commandId);

    @Operation(summary = "가용 재고 조회",
            description = """
            창고 하나의 SKU별 현재고, 예약 재고, 가용 재고(현재고 - 예약 재고)를 조회함
            - 조회 시점의 값이므로 이후 출고 가능을 보장하지 않음. 실제 차감 시 다시 검증함
            - SKU는 중복을 제거하고 요청한 순서대로 반환함
            - 재고 행이 없는 SKU는 모든 수량이 0임
            - 한 번에 최대 50개까지 조회 가능
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockAvailabilityResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 창고 코드나 SKU 목록이 비어 있거나 SKU가 50개를 넘은 경우
                            - `INACTIVE_WAREHOUSE`: 비활성 창고인 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "skus", "reason": "비어 있을 수 없습니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {
                                                "code": "INACTIVE_WAREHOUSE",
                                                "message": "비활성 창고입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `WAREHOUSE_NOT_FOUND`: 해당 코드의 창고가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {
                                        "code": "WAREHOUSE_NOT_FOUND",
                                        "message": "창고를 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    StockAvailabilityResponse getAvailability(StockAvailabilityRequest request);

    @Operation(summary = "재고 KPI",
            description = """
            Sales 대시보드 집계용 재고 KPI 4개를 조회함
            - `branchCode`가 없거나 비어 있으면 전체 창고를 집계함
            - `branchCode`가 있으면 해당 코드의 지점 창고만 집계함
            - 본사 창고 코드나 없는 코드는 에러 없이 모든 값이 0임
            - 계산 기준은 재고 화면의 KPI와 같음. 재고 부족(LOW)과 재고 없음(OUT)은 따로 셈
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockSummaryResponse.class)))
    })
    StockSummaryResponse getInternalSummary(
            @Parameter(description = "지점 창고 코드. 생략하면 전체 창고 집계", example = "WH-BR-001")
            String branchCode);

    @Operation(summary = "재고 예약",
            description = """
            가용 재고(현재고 - 예약 재고)를 확인한 뒤 예약 재고를 늘림
            - 발주 승인 시 사용하며 `commandId`는 `SO_RESERVE:{발주번호}` 형식임
            - 현재고는 바뀌지 않고 이동 이력도 남기지 않음
            - 라인 하나라도 부족하면 아무것도 예약하지 않고 409를 반환함
            - 부족한 라인은 `errors[]`에 모두 담김. `field`는 `SKU@창고코드`, `reason`은 `가용 N, 요청 M` 형식임
            - 재고 행이 없는 SKU는 가용 0으로 처리함
            - 같은 SKU, 창고 라인은 합산해서 처리함
            - `commandId`와 본문이 같은 재요청은 다시 예약하지 않고 현재 재고 상태를 200으로 반환함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "예약 성공. 이미 처리된 명령이면 현재 재고 상태임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockReservationResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 없거나 수량, 길이가 범위를 벗어난 경우
                            - `INACTIVE_WAREHOUSE`: 비활성 창고가 포함된 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "lines[0].quantity", "reason": "0보다 커야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {
                                                "code": "INACTIVE_WAREHOUSE",
                                                "message": "비활성 창고입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = """
                            - `WAREHOUSE_NOT_FOUND`: 존재하지 않는 창고가 포함된 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                            {
                                                "code": "WAREHOUSE_NOT_FOUND",
                                                "message": "창고를 찾을 수 없습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `INSUFFICIENT_STOCK`: 가용 재고가 부족한 라인이 있는 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `commandId`로 다른 본문을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INSUFFICIENT_STOCK", value = """
                                            {
                                                "code": "INSUFFICIENT_STOCK",
                                                "message": "가용 재고가 부족합니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "ENG-OIL-5W30-1L@WH-HQ-001", "reason": "가용 245, 요청 300" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                            {
                                                "code": "IDEMPOTENCY_KEY_REUSED",
                                                "message": "같은 명령 ID로 다른 요청이 들어왔습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    StockReservationResponse reserve(StockCommandRequest request);

    @Operation(summary = "재고 예약 해제",
            description = """
            예약 재고를 줄여 가용 재고로 되돌림
            - 승인된 발주를 취소할 때 사용하며 `commandId`는 `SO_RELEASE:{발주번호}` 형식임
            - 현재고는 바뀌지 않고 이동 이력도 남기지 않음
            - 라인 하나라도 예약 재고보다 많으면 아무것도 해제하지 않고 409를 반환함
            - 부족한 라인은 `errors[]`에 모두 담김. `field`는 `SKU@창고코드`, `reason`은 `예약 N, 요청 M` 형식임
            - 재고 행이 없는 SKU는 예약 0으로 처리함
            - 같은 SKU, 창고 라인은 합산해서 처리함
            - 비활성 창고의 예약도 해제할 수 있음
            - `commandId`와 본문이 같은 재요청은 다시 해제하지 않고 현재 재고 상태를 200으로 반환함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "해제 성공. 이미 처리된 명령이면 현재 재고 상태임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockReservationResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 없거나 수량, 길이가 범위를 벗어난 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "lines[0].quantity", "reason": "0보다 커야 합니다" }
                                                ]
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `INSUFFICIENT_RESERVED_STOCK`: 예약 재고보다 많이 해제하는 라인이 있는 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `commandId`로 다른 본문을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INSUFFICIENT_RESERVED_STOCK", value = """
                                            {
                                                "code": "INSUFFICIENT_RESERVED_STOCK",
                                                "message": "예약 재고가 부족합니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "ENG-OIL-5W30-1L@WH-HQ-001", "reason": "예약 10, 요청 20" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                            {
                                                "code": "IDEMPOTENCY_KEY_REUSED",
                                                "message": "같은 명령 ID로 다른 요청이 들어왔습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    StockReservationResponse release(StockCommandRequest request);

    @Operation(summary = "예약분 출고",
            description = """
            예약해 둔 재고를 출고해 현재고와 예약 재고를 함께 줄이고 OUTBOUND 이력을 남김
            - 지점 입고 확인 시 사용하며 `commandId`는 `SO_SHIPMENT:{발주번호}` 형식임
            - 지점 창고의 재고 증가는 이 API가 하지 않으므로 이어서 재고 증가 API를 호출해야 함
            - 예약 재고나 현재고가 부족한 라인이 하나라도 있으면 아무것도 출고하지 않고 409를 반환함
            - 부족한 라인은 `errors[]`에 모두 담김. `field`는 `SKU@창고코드`, `reason`은 `예약 N, 현재고 M, 요청 Q` 형식임
            - 재고 행이 없는 SKU는 예약과 현재고를 0으로 처리함
            - 같은 SKU, 창고 라인은 합산해서 처리함
            - `commandId`와 본문이 같은 재요청은 다시 출고하지 않고 이전 결과를 200으로 반환함
            - 처리 후 현재고가 안전재고 이상에서 미만으로 내려가면, 커밋 뒤 Notification에 `STOCK_LOW` 알림을 보냄. 알림 실패는 응답에 영향 없음
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "출고 성공. 이미 처리된 명령이면 이전 결과임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockCommandResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 없거나 수량, 길이가 범위를 벗어난 경우
                            - `INACTIVE_WAREHOUSE`: 비활성 창고가 포함된 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "lines[0].quantity", "reason": "0보다 커야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                            {
                                                "code": "INACTIVE_WAREHOUSE",
                                                "message": "비활성 창고입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = """
                            - `WAREHOUSE_NOT_FOUND`: 존재하지 않는 창고가 포함된 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                            {
                                                "code": "WAREHOUSE_NOT_FOUND",
                                                "message": "창고를 찾을 수 없습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `INSUFFICIENT_RESERVED_STOCK`: 예약 재고나 현재고가 부족한 라인이 있는 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `commandId`로 다른 본문을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INSUFFICIENT_RESERVED_STOCK", value = """
                                            {
                                                "code": "INSUFFICIENT_RESERVED_STOCK",
                                                "message": "예약 재고가 부족합니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "ENG-OIL-5W30-1L@WH-HQ-001", "reason": "예약 10, 현재고 245, 요청 20" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                            {
                                                "code": "IDEMPOTENCY_KEY_REUSED",
                                                "message": "같은 명령 ID로 다른 요청이 들어왔습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    StockCommandResponse shipReserved(StockCommandRequest request);
}
