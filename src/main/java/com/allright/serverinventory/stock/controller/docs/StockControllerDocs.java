package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.StockItemDetailResponse;
import com.allright.serverinventory.stock.dto.StockResponse;
import com.allright.serverinventory.stock.dto.StockSummaryResponse;
import com.allright.serverinventory.stock.dto.StockThresholdRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

import java.util.List;

@Tag(name = "Stock", description = "재고 조회")
public interface StockControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "재고 목록",
            description = """
            재고(부품 x 창고) 목록을 조회함
            - 본사(HQ)는 모든 창고, 지점(BRANCH)은 소속 코드와 일치하는 지점 창고만 조회 가능
            - 소속 밖 창고를 `warehouseCodes`로 요청하면 에러가 아니라 결과에서 제외됨
            - `keyword`는 SKU 부분 일치(대소문자 무시)임. 부품명 검색은 Item 서비스 연동 후 지원함
            - `warehouseCodes`는 콤마로 여러 개를 보낼 수 있음
            - `sort`는 `필드,asc|desc` 형식이며 필드는 `sku`, `currentQuantity`, `safetyStock`, `lastMovedAt`. 생략하면 `sku,asc`
            - 값이 없는 `safetyStock`, `lastMovedAt`은 정렬 방향과 관계없이 뒤에 옴
            - 범위를 벗어난 `page`는 빈 `content`를 반환함
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `page`, `size`, `sort`, `status` 값이 올바르지 않은 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "size", "reason": "1 이상 100 이하여야 합니다." }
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
                                    """)))
    })
    PageResponse<StockResponse> getStocks(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "SKU 검색어", example = "OIL") String keyword,
            @Parameter(description = "창고 코드 목록. 생략하면 조회 가능한 전체 창고", example = "WH-HQ-001") List<String> warehouseCodes,
            @Parameter(description = "재고 상태", example = "LOW") StockStatus status,
            @Parameter(description = "페이지 번호. 0부터 시작함", example = "0") int page,
            @Parameter(description = "페이지 크기. 1~100", example = "20") int size,
            @Parameter(description = "정렬. `필드,asc|desc` 형식", example = "currentQuantity,desc") String sort);

    @Operation(summary = "재고 KPI",
            description = """
            재고 화면 상단에 표시하는 요약 수치를 조회함
            - 본사(HQ)는 전체 창고, 지점(BRANCH)은 자기 지점 기준임
            - `totalSku`, `lowStockCount`, `outOfStockCount`는 행 수가 아니라 고유 SKU 수임
            - 해당 상태인 재고 행이 하나라도 있는 SKU를 셈. 한 SKU가 부족과 없음에 모두 포함될 수 있음
            - `adjustmentCountLast7Days`는 최근 7일의 재고 조정 이력 건수임
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockSummaryResponse.class))),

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
    StockSummaryResponse getSummary(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "창고 코드 목록. 생략하면 조회 가능한 전체 창고", example = "WH-HQ-001") List<String> warehouseCodes);

    @Operation(summary = "부품별 창고 재고 상세",
            description = """
            부품 하나의 창고별 재고와 최근 재고 이동 5건을 조회함
            - 본사(HQ)는 모든 창고, 지점(BRANCH)은 소속 코드와 일치하는 지점 창고의 재고와 이동만 조회 가능
            - `warehouseCode`를 보내면 재고와 최근 이동 모두 해당 창고만 조회함
            - 소속 밖 창고를 `warehouseCode`로 요청하면 에러가 아니라 빈 목록을 반환함
            - 부품은 있지만 조회 가능한 재고가 없으면 `warehouses`가 빈 목록인 200을 반환함
            - `warehouses`는 창고 코드 오름차순, `recentMovements`는 발생 시각 최신순임
            - `performedByName`은 User 서비스 연동 전까지 null임
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockItemDetailResponse.class))),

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
                    description = "- `ITEM_NOT_FOUND`: 해당 SKU의 부품이 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "ITEM_NOT_FOUND", value = """
                                    {
                                        "code": "ITEM_NOT_FOUND",
                                        "message": "부품을 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    StockItemDetailResponse getItemDetail(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "부품 SKU", example = "ENG-OIL-5W30-1L") String sku,
            @Parameter(description = "조회할 창고 코드. 생략하면 조회 가능한 전체 창고", example = "WH-HQ-001") String warehouseCode);

    @Operation(summary = "단건 재고 조회",
            description = """
            부품 하나의 창고 재고를 조회함
            - 로그인한 사용자 전원 가능
            - 본사(HQ)는 모든 창고, 지점(BRANCH)은 소속 코드와 일치하는 지점 창고만 조회 가능
            - 지점 사용자는 소속 코드가 본사 창고 코드여도 본사 창고를 조회할 수 없음 (404)
            - 지점 사용자가 다른 창고를 조회하면 창고가 없는 것과 같이 404를 반환함
            - 재고 행이 아직 없으면 수량 0, `version` 0으로 응답함
            - 비활성 창고의 재고도 조회 가능
            - `status`는 현재고 기준임. 0이면 OUT, 안전재고 미만이면 LOW, 과잉 기준 초과면 EXCESS, 그 외 NORMAL
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockResponse.class))),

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
                    description = """
                            - `WAREHOUSE_NOT_FOUND`: 창고가 없거나 소속 밖 창고인 경우
                            - `ITEM_NOT_FOUND`: 재고 행이 없고 부품도 없는 경우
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
                            }))
    })
    StockResponse getStock(
            @Parameter(description = "소속 유형(HQ, BRANCH). Gateway가 전달함", example = "HQ") String tenancyType,
            @Parameter(description = "소속 코드. 본사는 HQ, 지점은 지점 창고 코드. Gateway가 전달함", example = "HQ") String tenancyCode,
            @Parameter(description = "부품 SKU", example = "ENG-OIL-5W30-1L") String sku,
            @Parameter(description = "창고 코드", example = "WH-HQ-001") String warehouseCode);

    @Operation(summary = "재고 기준 설정",
            description = """
            부품 하나의 창고별 안전재고와 과잉 기준을 설정함
            - ADMIN, HQ_MANAGER만 가능함
            - 보낸 필드만 변경함. 생략하면 기존 값을 유지하고, null을 명시하면 설정을 해제함
            - `safetyStockOverride`, `excessThreshold` 중 하나 이상 보내야 하며 값은 0 이상 정수임
            - 변경 후 `excessThreshold`는 유효 안전재고 이상이어야 함. 유효 안전재고는 `safetyStockOverride`가 있으면 그 값, 없으면 부품 기본값임
            - 재고 행이 아직 없으면 수량 0 행을 만들어 기준만 저장함
            - 비활성 창고도 설정 가능함
            - 요청 본문에 `version`은 없으며 같은 재고 행의 동시 수정은 서버가 순서대로 처리함
            - 응답은 갱신된 재고이며 값이 바뀌면 `version`이 1 증가함
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "설정 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = StockResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 값이 음수이거나 정수가 아닌 경우
                            - `VALIDATION_ERROR`: 두 필드를 모두 생략한 경우 (`errors[].field`가 `body`)
                            - `VALIDATION_ERROR`: 과잉 기준이 안전재고보다 작은 경우 (`errors[].field`가 `excessThreshold`)
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "값 오류", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "safetyStockOverride", "reason": "0 이상이어야 합니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "변경할 기준 없음", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "body", "reason": "변경할 기준을 하나 이상 보내야 합니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "과잉 기준 오류", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "excessThreshold", "reason": "과잉 기준은 안전재고 이상이어야 합니다." }
                                                ]
                                            }
                                            """)
                            })),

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
                            }))
    })
    StockResponse updateThresholds(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "HQ_MANAGER") String role,
            @Parameter(description = "부품 SKU", example = "ENG-OIL-5W30-1L") String sku,
            @Parameter(description = "창고 코드", example = "WH-HQ-001") String warehouseCode,
            StockThresholdRequest request);
}
