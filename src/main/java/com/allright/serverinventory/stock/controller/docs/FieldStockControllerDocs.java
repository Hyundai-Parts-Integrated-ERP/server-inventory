package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.dto.request.FieldInboundRequest;
import com.allright.serverinventory.stock.dto.request.FieldOutboundRequest;
import com.allright.serverinventory.stock.dto.response.FieldStockResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

@Tag(name = "Field Stock", description = "현장 출고 · 입고")
public interface FieldStockControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "현장 출고",
            description = """
            지점 직원이 모바일 스캔 화면에서 정비에 사용한 부품을 지점 창고에서 출고함
            - 권한은 BRANCH_STAFF, BRANCH_MANAGER만 가능함
            - 본인 지점의 창고만 사용할 수 있으며, 소속 밖 창고는 없는 창고와 같게 404 `WAREHOUSE_NOT_FOUND`임
            - `Idempotency-Key`(UUID) 헤더가 필수이며, 같은 작업을 재시도할 때는 같은 값을 보내야 함
            - 같은 키와 같은 본문으로 다시 요청하면 재고를 다시 바꾸지 않고 처음 처리한 이력을 반환함. 이때 `stock`은 현재 값임
            - 같은 키에 본문이 다르면 409 `IDEMPOTENCY_KEY_REUSED`임
            - 가용 재고(현재고 - 예약 재고)가 `quantity`보다 적으면 409 `INSUFFICIENT_STOCK`이며, 재고 행이 없는 경우도 같음
            - `usageReason`이 `OTHER`이면 `memo`가 필수이며, 없으면 400 `VALIDATION_ERROR`임
            - `workOrderNo`는 요청 동일성 확인에만 쓰이며 이력에는 저장되지 않음
            - 이력은 이동 유형 `OUTBOUND`, 원천 유형 `FIELD_OUTBOUND`, 수량은 음수로 기록되고 `sourceNo`는 `FO-{연도}-{순번}` 형식임
            - 이력의 사유 코드는 `usageReason`이고, 처리자는 `X-Employee-Number` 헤더의 사번임
            - 비활성 창고와 비활성 부품은 출고할 수 없음
            - 처리 후 현재고가 안전재고 이상에서 미만으로 내려가면, 커밋 뒤 Notification에 `STOCK_LOW` 알림을 보냄. 알림 실패는 응답에 영향 없음
            - 성공하면 응답의 `stock.version`이 1 증가함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "출고 성공. 같은 키로 재시도한 경우에도 200임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = FieldStockResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값 누락, 형식 오류, `Idempotency-Key`가 UUID 형식이 아닌 경우, `usageReason`이 `OTHER`인데 `memo`가 없는 경우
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
                                            { "field": "memo", "reason": "사용 사유가 기타이면 메모가 필요합니다." }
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
                    description = "- `UNAUTHENTICATED`: `X-User-Role`, `X-Employee-Number`, `X-Tenancy-Type`, `X-Tenancy-Code` 헤더가 없거나 빈 값인 경우",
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
                    description = "- `FORBIDDEN`: BRANCH_STAFF, BRANCH_MANAGER가 아닌 경우",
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
                            - `WAREHOUSE_NOT_FOUND`: 해당 코드의 창고가 없거나 소속 밖 창고인 경우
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
                            - `INSUFFICIENT_STOCK`: 가용 재고가 출고 수량보다 적은 경우
                            - `CONCURRENT_MODIFICATION`: 다른 요청이 처리 중인 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `Idempotency-Key`로 본문이 다른 요청을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INSUFFICIENT_STOCK", value = """
                                    {
                                        "code": "INSUFFICIENT_STOCK",
                                        "message": "가용 재고가 부족합니다.",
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
    FieldStockResponse fieldOutbound(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "BRANCH_STAFF") String role,
            @Parameter(description = "처리자 사번. Gateway가 전달하며 이력의 처리자로 기록됨", example = "BR001") String employeeNumber,
            @Parameter(description = "소속 유형. Gateway가 전달함", example = "BRANCH") String tenancyType,
            @Parameter(description = "소속 코드. Gateway가 전달하며 본인 지점 창고 판별에 쓰임", example = "WH-BR-001") String tenancyCode,
            @Parameter(description = "멱등성 키(UUID). 같은 작업을 재시도할 때는 같은 값을 보내야 함",
                    example = "7c9e6679-7425-40de-944b-e07fc1f90ae7") String idempotencyKey,
            FieldOutboundRequest request);

    @Operation(summary = "현장 입고",
            description = """
            지점 직원이 모바일 스캔 화면에서 발주 없이 발견했거나 고객에게 반품받은 부품을 지점 창고에 입고함
            - 권한은 BRANCH_STAFF, BRANCH_MANAGER만 가능함
            - 발주 연결 입고는 이 API가 아니라 Sales의 입고 처리가 담당함
            - 본인 지점의 창고만 사용할 수 있으며, 소속 밖 창고는 없는 창고와 같게 404 `WAREHOUSE_NOT_FOUND`임
            - `Idempotency-Key`(UUID) 헤더가 필수이며, 같은 작업을 재시도할 때는 같은 값을 보내야 함
            - 같은 키와 같은 본문으로 다시 요청하면 재고를 다시 바꾸지 않고 처음 처리한 이력을 반환함. 이때 `stock`은 현재 값임
            - 같은 키에 본문이 다르면 409 `IDEMPOTENCY_KEY_REUSED`임
            - 재고 행이 없으면 수량 0에서 시작함
            - `reasonCode`는 FOUND(발견), RETURN_FROM_CUSTOMER(고객 반품), OTHER(기타)이며 `OTHER`여도 `memo`는 선택임
            - 이력은 이동 유형 `INBOUND`, 원천 유형 `FIELD_INBOUND`, 수량은 양수로 기록되고 `sourceNo`는 `FI-{연도}-{순번}` 형식임
            - 이력의 사유 코드는 `reasonCode`이고, 처리자는 `X-Employee-Number` 헤더의 사번임
            - 비활성 창고와 비활성 부품은 입고할 수 없음
            - 성공하면 응답의 `stock.version`이 1 증가함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "입고 성공. 같은 키로 재시도한 경우에도 200임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = FieldStockResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값 누락, 형식 오류, `Idempotency-Key`가 UUID 형식이 아닌 경우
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
                    description = "- `UNAUTHENTICATED`: `X-User-Role`, `X-Employee-Number`, `X-Tenancy-Type`, `X-Tenancy-Code` 헤더가 없거나 빈 값인 경우",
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
                    description = "- `FORBIDDEN`: BRANCH_STAFF, BRANCH_MANAGER가 아닌 경우",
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
                            - `WAREHOUSE_NOT_FOUND`: 해당 코드의 창고가 없거나 소속 밖 창고인 경우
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
                            - `CONCURRENT_MODIFICATION`: 다른 요청이 처리 중인 경우
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `Idempotency-Key`로 본문이 다른 요청을 보낸 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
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
    FieldStockResponse fieldInbound(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "BRANCH_STAFF") String role,
            @Parameter(description = "처리자 사번. Gateway가 전달하며 이력의 처리자로 기록됨", example = "BR001") String employeeNumber,
            @Parameter(description = "소속 유형. Gateway가 전달함", example = "BRANCH") String tenancyType,
            @Parameter(description = "소속 코드. Gateway가 전달하며 본인 지점 창고 판별에 쓰임", example = "WH-BR-001") String tenancyCode,
            @Parameter(description = "멱등성 키(UUID). 같은 작업을 재시도할 때는 같은 값을 보내야 함",
                    example = "7c9e6679-7425-40de-944b-e07fc1f90ae7") String idempotencyKey,
            FieldInboundRequest request);
}
