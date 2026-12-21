package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.dto.request.StockAdjustmentRequest;
import com.allright.serverinventory.stock.dto.response.StockAdjustmentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

@Tag(name = "Stock Adjustment", description = "재고 직접 추가 · 조정")
public interface StockAdjustmentControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "재고 조정",
            description = """
            실사, 파손, 분실 등으로 전산 재고와 실물이 다를 때 한 부품의 한 창고 재고를 조정함
            - 권한은 ADMIN, HQ_MANAGER만 가능함
            - `Idempotency-Key`(UUID) 헤더가 필수이며, 문서나 작업 한 건에는 항상 같은 값을 보내야 함
            - 같은 키와 같은 본문으로 다시 요청하면 재고를 다시 바꾸지 않고 처음 처리한 이력을 반환함. 이때 `stock`은 현재 값임
            - 같은 키에 본문이 다르면 409 `IDEMPOTENCY_KEY_REUSED`임
            - `adjustmentType`이 `INCREASE`, `DECREASE`이면 `quantity`는 변동량(1 이상)이고, `PHYSICAL_COUNT`이면 실측 최종 수량(0 이상)임
            - `DECREASE`로 조정한 현재고가 0 이상이면서 예약량보다 작으면 409 `INSUFFICIENT_STOCK`임
            - `PHYSICAL_COUNT`는 실측 수량만 현재고에 반영하고 예약량은 유지함. 실측 수량이 예약량보다 작으면 가용 재고가 음수가 될 수 있음
            - `PHYSICAL_COUNT`는 `실측 수량 - 현재고`만큼을 이력에 기록하며, 차이가 0이면 409 `NO_STOCK_CHANGE`임
            - 조정 후 재고가 0보다 작으면 409 `NEGATIVE_STOCK`임
            - 재고 행이 없으면 수량 0에서 시작함
            - `expectedVersion`을 보내면 현재 재고의 `version`과 같을 때만 처리하고, 다르면 409 `CONCURRENT_MODIFICATION`이므로 다시 조회한 뒤 재시도해야 함
            - 이력은 이동 유형 `ADJUST`, 원천 유형 `ADJUSTMENT`로 기록되고, 처리자는 `X-Employee-Number` 헤더의 사번임
            - 비활성 창고와 비활성 부품은 조정할 수 없음
            - `reasonCode`는 `PHYSICAL_COUNT`(실사 차이), `DAMAGED`(파손), `LOST`(분실), `OTHER`(기타) 중 하나이며, 그 외 값은 400 `VALIDATION_ERROR`임
            - 처리 후 현재고가 안전재고 이상에서 미만으로 내려가면, 커밋 뒤 Notification에 `STOCK_LOW` 알림을 보냄. 알림 실패는 응답에 영향 없음
            - 성공하면 응답의 `stock.version`이 1 증가함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조정 성공. 같은 키로 재시도한 경우에도 200임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockAdjustmentResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값 누락, 형식 오류, `Idempotency-Key`가 UUID 형식이 아닌 경우, 유형별 `quantity` 범위(증감 1 이상, 실사 0 이상)를 벗어난 경우
                            - `INACTIVE_WAREHOUSE`: 비활성 창고인 경우
                            - `INACTIVE_ITEM`: 비활성 부품인 경우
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
                                            { "field": "Idempotency-Key", "reason": "UUID 형식의 헤더가 필요합니다." }
                                        ]
                                    }
                                    """),
                                    @ExampleObject(name = "INACTIVE_WAREHOUSE", value = """
                                    {
                                        "code": "INACTIVE_WAREHOUSE",
                                        "message": "비활성 창고입니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """),
                                    @ExampleObject(name = "INACTIVE_ITEM", value = """
                                    {
                                        "code": "INACTIVE_ITEM",
                                        "message": "비활성 부품입니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)
                            })),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-User-Role` 또는 `X-Employee-Number` 헤더가 없거나 빈 값인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UNAUTHENTICATED", value = """
                                    {
                                        "code": "UNAUTHENTICATED",
                                        "message": "인증이 필요합니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: ADMIN, HQ_MANAGER가 아닌 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                    {
                                        "code": "FORBIDDEN",
                                        "message": "접근 권한이 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "404",
                    description = """
                            - `WAREHOUSE_NOT_FOUND`: 해당 코드의 창고가 없는 경우
                            - `ITEM_NOT_FOUND`: 해당 SKU의 부품이 없는 경우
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
                                    """),
                                    @ExampleObject(name = "ITEM_NOT_FOUND", value = """
                                    {
                                        "code": "ITEM_NOT_FOUND",
                                        "message": "부품을 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `NEGATIVE_STOCK`: 조정 후 재고가 0보다 작은 경우
                            - `INSUFFICIENT_STOCK`: 수동 감소 후 현재고가 0 이상이면서 예약량보다 작은 경우
                            - `NO_STOCK_CHANGE`: 조정 전후 재고가 같은 경우
                            - `CONCURRENT_MODIFICATION`: `expectedVersion`이 현재 `version`과 다르거나 다른 요청이 처리 중인 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `Idempotency-Key`로 본문이 다른 요청을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "NEGATIVE_STOCK", value = """
                                    {
                                        "code": "NEGATIVE_STOCK",
                                        "message": "조정 후 재고가 0보다 작을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """),
                                    @ExampleObject(name = "NO_STOCK_CHANGE", value = """
                                    {
                                        "code": "NO_STOCK_CHANGE",
                                        "message": "조정 전후 재고가 같습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """),
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                    {
                                        "code": "CONCURRENT_MODIFICATION",
                                        "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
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
    StockAdjustmentResponse adjust(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "HQ_MANAGER") String role,
            @Parameter(description = "처리자 사번. Gateway가 전달하며 이력의 처리자로 기록됨", example = "HQ001") String employeeNumber,
            @Parameter(description = "멱등성 키(UUID). 같은 작업을 재시도할 때는 같은 값을 보내야 함",
                    example = "7c9e6679-7425-40de-944b-e07fc1f90ae7") String idempotencyKey,
            StockAdjustmentRequest request);
}
