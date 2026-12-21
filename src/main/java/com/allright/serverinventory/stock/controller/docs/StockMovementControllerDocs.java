package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "StockMovement", description = "재고 이동 이력 조회")
public interface StockMovementControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "재고 이동 이력 목록",
            description = """
            재고 이동 이력을 조회함
            - 본사(HQ)는 모든 창고, 지점(BRANCH)은 소속 코드와 일치하는 지점 창고만 조회 가능
            - 소속 밖 창고를 `warehouseCodes`로 요청하면 에러가 아니라 결과에서 제외됨
            - `keyword`는 SKU 부분 일치(대소문자 무시)임. 부품명 검색은 Item 서비스 연동 후 지원함
            - `sku`, `sourceNo`는 정확 일치임
            - `warehouseCodes`, `types`는 콤마로 여러 개를 보낼 수 있음
            - `from`, `to`는 양 끝 날짜를 포함하며 Asia/Seoul 기준임
            - `to`를 생략하면 오늘, `from`을 생략하면 `to`의 30일 전임
            - 조회 기간은 최대 365일
            - `sort`는 `occurredAt,asc|desc` 형식이며 생략하면 `occurredAt,desc`임. 방향을 생략하면 오름차순임
            - 범위를 벗어난 `page`는 빈 `content`를 반환함
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: `page`, `size`, `sort`, `types`, 날짜 형식이 올바르지 않거나 `from`이 `to`보다 늦은 경우
                            - `PERIOD_TOO_LONG`: 조회 기간이 365일을 넘는 경우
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
                                                    { "field": "from", "reason": "to보다 늦을 수 없습니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "PERIOD_TOO_LONG", value = """
                                            {
                                                "code": "PERIOD_TOO_LONG",
                                                "message": "조회 기간은 최대 365일입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: 소속 헤더가 없거나 빈 값인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UNAUTHENTICATED", value = """
                                    {
                                        "code": "UNAUTHENTICATED",
                                        "message": "인증이 필요합니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    PageResponse<StockMovementResponse> getMovements(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "SKU 검색어", example = "OIL") String keyword,
            @Parameter(description = "부품 SKU", example = "ENG-OIL-5W30-1L") String sku,
            @Parameter(description = "창고 코드 목록. 생략하면 조회 가능한 전체 창고", example = "WH-HQ-001") List<String> warehouseCodes,
            @Parameter(description = "이동 유형 목록. 생략하면 전체", example = "OUTBOUND") List<MovementType> types,
            @Parameter(description = "원천 문서 번호", example = "SO-2026-0012") String sourceNo,
            @Parameter(description = "조회 시작일", example = "2026-11-01") LocalDate from,
            @Parameter(description = "조회 종료일", example = "2026-11-30") LocalDate to,
            @Parameter(description = "페이지 번호. 0부터 시작함", example = "0") int page,
            @Parameter(description = "페이지 크기. 1~100", example = "50") int size,
            @Parameter(description = "정렬", example = "occurredAt,desc") String sort);

    @Operation(summary = "재고 이동 이력 단건",
            description = """
            재고 이동 이력 한 건을 조회함
            - 본사(HQ)는 모든 이력, 지점(BRANCH)은 소속 코드와 일치하는 지점 창고의 이력만 조회 가능
            - 소속 밖 창고의 이력은 존재 여부를 숨기려고 없는 이력과 같이 404로 응답함
            - 응답 항목은 목록의 항목과 같음
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockMovementResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `id`가 숫자가 아닌 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "id", "reason": "입력값 형식이 올바르지 않습니다." }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: 소속 헤더가 없거나 빈 값인 경우",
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
                    responseCode = "404",
                    description = "- `MOVEMENT_NOT_FOUND`: 이력이 없거나 소속 밖 창고의 이력인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "MOVEMENT_NOT_FOUND", value = """
                                    {
                                        "code": "MOVEMENT_NOT_FOUND",
                                        "message": "재고 이동 이력을 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    StockMovementResponse getMovement(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "이력 ID", example = "9812") Long id);

    @Operation(summary = "내 작업 이력 목록",
            description = """
            로그인한 지점 직원이 처리한 재고 이동 이력을 조회함
            - `BRANCH_MANAGER`, `BRANCH_STAFF`만 호출 가능
            - 처리자가 로그인 사번과 같은 이력만 조회하며, 소속 지점 창고의 이력으로 제한됨
            - `keyword`는 SKU 부분 일치(대소문자 무시)임. 부품명 검색은 Item 서비스 연동 후 지원함
            - `sku`는 정확 일치임
            - `types`는 콤마로 여러 개를 보낼 수 있음
            - `from`, `to`는 양 끝 날짜를 포함하며 Asia/Seoul 기준임
            - `to`를 생략하면 오늘, `from`을 생략하면 `to`의 30일 전임
            - 조회 기간은 최대 365일
            - 정렬은 `occurredAt` 내림차순으로 고정됨
            - 범위를 벗어난 `page`는 빈 `content`를 반환함
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: `page`, `size`, `types`, 날짜 형식이 올바르지 않거나 `from`이 `to`보다 늦은 경우
                            - `PERIOD_TOO_LONG`: 조회 기간이 365일을 넘는 경우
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
                                                    { "field": "size", "reason": "1 이상 100 이하여야 합니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "PERIOD_TOO_LONG", value = """
                                            {
                                                "code": "PERIOD_TOO_LONG",
                                                "message": "조회 기간은 최대 365일입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: 사번, 역할, 소속 헤더 중 하나라도 없거나 빈 값인 경우",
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
                    description = "- `FORBIDDEN`: 지점 직원(`BRANCH_MANAGER`, `BRANCH_STAFF`)이 아닌 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                    {
                                        "code": "FORBIDDEN",
                                        "message": "접근 권한이 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    PageResponse<StockMovementResponse> getMyMovements(
            @Parameter(description = "로그인 사번. Gateway가 전달함", example = "BR002") String employeeNumber,
            @Parameter(description = "역할. Gateway가 전달함", example = "BRANCH_STAFF") String role,
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "BRANCH") String tenancyType,
            @Parameter(description = "소속 코드. 지점은 지점 창고 코드. Gateway가 전달함", example = "WH-BR-001") String tenancyCode,
            @Parameter(description = "SKU 검색어", example = "OIL") String keyword,
            @Parameter(description = "부품 SKU", example = "ENG-OIL-5W30-1L") String sku,
            @Parameter(description = "이동 유형 목록. 생략하면 전체", example = "OUTBOUND") List<MovementType> types,
            @Parameter(description = "조회 시작일", example = "2026-11-01") LocalDate from,
            @Parameter(description = "조회 종료일", example = "2026-11-30") LocalDate to,
            @Parameter(description = "페이지 번호. 0부터 시작함", example = "0") int page,
            @Parameter(description = "페이지 크기. 1~100", example = "20") int size);

    @Operation(summary = "재고 이동 이력 CSV 다운로드",
            description = """
            재고 이동 이력을 목록과 같은 조건으로 조회해 CSV 파일로 내려줌
            - 본사(HQ)는 모든 창고, 지점(BRANCH)은 소속 코드와 일치하는 지점 창고만 포함됨
            - 소속 밖 창고를 `warehouseCodes`로 요청하면 에러가 아니라 결과에서 제외됨
            - 조회 조건은 목록과 같으며 `page`, `size`는 사용하지 않음
            - `keyword`는 SKU 부분 일치(대소문자 무시)임. 부품명 검색은 Item 서비스 연동 후 지원함
            - `from`, `to`는 양 끝 날짜를 포함하며 Asia/Seoul 기준임. 조회 기간은 최대 365일
            - `sort`는 `occurredAt,asc|desc` 형식이며 생략하면 `occurredAt,desc`임
            - 최대 10,000행이며 초과하면 `EXPORT_TOO_LARGE`로 거절하므로 조회 조건을 좁혀야 함
            - 응답은 `text/csv; charset=UTF-8`이며 파일 이름은 `stock-movements-yyyyMMdd.csv`임
            - 엑셀에서 한글이 깨지지 않도록 파일 맨 앞에 UTF-8 BOM이 포함됨
            - 발생일시는 `yyyy-MM-dd HH:mm`(Asia/Seoul) 형식이며, 작업자 열은 User 서비스 연동 전까지 사번임
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "다운로드 성공",
                    content = @Content(
                            mediaType = "text/csv",
                            schema = @Schema(type = "string"),
                            examples = @ExampleObject(name = "CSV", value = """
                                    발생일시,SKU,부품명,단위,창고,유형,수량,잔량,원천,원천번호,작업자
                                    2026-11-24 15:20,ENG-OIL-5W30-1L,엔진오일 5W-30 1L,EA,서울 창고,OUTBOUND,-30,245,SALES_ORDER,SO-2026-0012,HQ002
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: `sort`, `types`, 날짜 형식이 올바르지 않거나 `from`이 `to`보다 늦은 경우
                            - `PERIOD_TOO_LONG`: 조회 기간이 365일을 넘는 경우
                            - `EXPORT_TOO_LARGE`: 내보낼 이력이 10,000건을 초과하는 경우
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
                                                    { "field": "from", "reason": "to보다 늦을 수 없습니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "PERIOD_TOO_LONG", value = """
                                            {
                                                "code": "PERIOD_TOO_LONG",
                                                "message": "조회 기간은 최대 365일입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "EXPORT_TOO_LARGE", value = """
                                            {
                                                "code": "EXPORT_TOO_LARGE",
                                                "message": "내보낼 이력이 10,000건을 초과합니다. 조회 조건을 좁혀 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: 소속 헤더가 없거나 빈 값인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UNAUTHENTICATED", value = """
                                    {
                                        "code": "UNAUTHENTICATED",
                                        "message": "인증이 필요합니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    ResponseEntity<byte[]> exportMovements(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "SKU 검색어", example = "OIL") String keyword,
            @Parameter(description = "부품 SKU", example = "ENG-OIL-5W30-1L") String sku,
            @Parameter(description = "창고 코드 목록. 생략하면 조회 가능한 전체 창고", example = "WH-HQ-001") List<String> warehouseCodes,
            @Parameter(description = "이동 유형 목록. 생략하면 전체", example = "OUTBOUND") List<MovementType> types,
            @Parameter(description = "원천 문서 번호", example = "SO-2026-0012") String sourceNo,
            @Parameter(description = "조회 시작일", example = "2026-11-01") LocalDate from,
            @Parameter(description = "조회 종료일", example = "2026-11-30") LocalDate to,
            @Parameter(description = "정렬", example = "occurredAt,desc") String sort);
}
