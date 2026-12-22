package com.allright.serverinventory.warehouse.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.request.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.request.WarehouseCreateRequest;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.dto.request.WarehouseUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

import java.util.List;

@Tag(name = "Warehouse", description = "창고 조회 · 등록 · 수정 · 비활성")
public interface WarehouseControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "창고 목록",
            description = """
            창고 전체를 코드 오름차순으로 조회함
            - `type`, `active`를 생략하면 해당 조건으로 거르지 않음
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            array = @ArraySchema(schema = @Schema(implementation = WarehouseResponse.class)))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `type`이 HQ, BRANCH가 아니거나 `active`가 boolean이 아닌 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "type", "reason": "입력값 형식이 올바르지 않습니다." }
                                        ]
                                    }
                                    """)))
    })
    List<WarehouseResponse> getWarehouses(
            @Parameter(description = "창고 유형 필터. 생략하면 전체", example = "BRANCH") WarehouseType type,
            @Parameter(description = "활성 여부 필터. 생략하면 활성과 비활성 모두", example = "true") Boolean active);

    @Operation(summary = "창고 상세",
            description = """
            창고 코드로 창고 한 건을 조회함
            - 비활성 창고도 조회됨
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WarehouseResponse.class))),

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
    WarehouseResponse getWarehouse(
            @Parameter(description = "창고 코드", example = "WH-BR-001") String code);

    @Operation(summary = "창고 등록",
            description = """
            새 창고를 활성 상태로 등록함
            - `code`는 `WH-HQ-001` 또는 `WH-BR-001` 형식이며 대문자로 저장되고 중복 불가
            - `name`은 중복 및 한글 자음과 모음만으로 구성된 이름 불가
            - `type`이 BRANCH이면 `supplyWarehouseCode`(존재하는 HQ 창고)가 필수임
            - `type`이 HQ이면 `supplyWarehouseCode`는 null이어야 함
            - ADMIN, HQ_MANAGER만 가능함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "등록 성공. `version`은 0임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WarehouseResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-User-Role` 헤더가 없거나 빈 값인 경우",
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
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 없거나 형식, 길이가 맞지 않는 경우
                            - `VALIDATION_ERROR`: 담당 창고 규칙에 맞지 않는 경우 (`errors[].field`가 `supplyWarehouseCode`)
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "필드 형식 오류", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "code", "reason": "창고 코드는 WH-HQ-001 또는 WH-BR-001 형식으로 입력해야 합니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "담당 창고 오류", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "supplyWarehouseCode", "reason": "지점은 담당 창고가 필수입니다." }
                                                ]
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `DUPLICATE_WAREHOUSE_CODE`: 이미 사용 중인 창고 코드인 경우
                            - `DUPLICATE_WAREHOUSE_NAME`: 이미 사용 중인 창고 이름인 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "DUPLICATE_WAREHOUSE_CODE", value = """
                                            {
                                                "code": "DUPLICATE_WAREHOUSE_CODE",
                                                "message": "이미 사용 중인 창고 코드입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "DUPLICATE_WAREHOUSE_NAME", value = """
                                            {
                                                "code": "DUPLICATE_WAREHOUSE_NAME",
                                                "message": "이미 사용 중인 창고 이름입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    WarehouseResponse createWarehouse(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "HQ_MANAGER") String role,
            WarehouseCreateRequest request);

    @Operation(summary = "창고 수정",
            description = """
            창고의 이름과 주소를 수정함
            - `code`, `type`은 등록 후 변경 불가이며 요청에 보내도 무시됨
            - `name`은 다른 창고와 같은 이름 및 한글 자음과 모음만으로 구성된 이름 불가
            - `address`를 생략하면 기존 주소를 유지하고, null을 명시하면 주소를 비움
            - 조회 시점의 `version`을 보내야 하며, 그 사이 다른 사용자가 수정했다면 409를 반환함
            - 값이 바뀌면 `version`이 1 증가하므로 다음 요청에는 응답의 `version`을 써야 함
            - ADMIN, HQ_MANAGER만 가능함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "수정 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WarehouseResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-User-Role` 헤더가 없거나 빈 값인 경우",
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
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: 필수 값이 없거나 형식, 길이가 맞지 않는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "version", "reason": "널이어서는 안됩니다" }
                                        ]
                                    }
                                    """))),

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
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `CONCURRENT_MODIFICATION`: `version`이 서버 값과 다른 경우. 다시 조회한 뒤 재시도해야 함
                            - `DUPLICATE_WAREHOUSE_NAME`: 다른 창고가 이미 사용 중인 이름인 경우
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
                                    @ExampleObject(name = "DUPLICATE_WAREHOUSE_NAME", value = """
                                            {
                                                "code": "DUPLICATE_WAREHOUSE_NAME",
                                                "message": "이미 사용 중인 창고 이름입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    WarehouseResponse updateWarehouse(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "HQ_MANAGER") String role,
            @Parameter(description = "수정할 창고 코드", example = "WH-BR-001") String code,
            WarehouseUpdateRequest request);

    @Operation(summary = "창고 비활성 / 해제",
            description = """
            `active`가 false이면 비활성, true이면 해제함
            - 비활성 창고의 재고와 이력은 유지되며, 신규 입출고 대상에서만 제외됨
            - 마지막 활성 HQ 창고는 비활성화 불가
            - 이미 요청한 상태와 같으면 변경 없이 현재 상태를 반환하며 `version`도 증가하지 않음
            - ADMIN, HQ_MANAGER만 가능함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "변경 성공 또는 이미 같은 상태임",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WarehouseResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-User-Role` 헤더가 없거나 빈 값인 경우",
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
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `active` 또는 `version`이 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "active", "reason": "널이어서는 안됩니다" }
                                        ]
                                    }
                                    """))),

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
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `CONCURRENT_MODIFICATION`: `version`이 서버 값과 다른 경우
                            - `LAST_HQ_WAREHOUSE`: 마지막 활성 HQ 창고를 비활성화하려는 경우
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
                                    @ExampleObject(name = "LAST_HQ_WAREHOUSE", value = """
                                            {
                                                "code": "LAST_HQ_WAREHOUSE",
                                                "message": "마지막 활성 본사 창고는 비활성화할 수 없습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            }))
    })
    WarehouseResponse changeActive(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "HQ_MANAGER") String role,
            @Parameter(description = "대상 창고 코드", example = "WH-BR-001") String code,
            WarehouseActiveRequest request);
}
