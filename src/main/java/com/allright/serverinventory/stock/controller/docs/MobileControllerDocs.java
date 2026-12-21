package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.dto.response.MobileSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

@Tag(name = "Mobile", description = "모바일 홈 요약")
public interface MobileControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "모바일 홈 요약",
            description = """
            모바일 홈 화면(M-HOME)에 필요한 값을 한 번에 조회함
            - BRANCH_MANAGER, BRANCH_STAFF만 호출 가능하며 자기 지점 창고 기준임
            - `awaitingReceiptCount`는 Sales 서비스의 입고 대기 건수임
            - Sales 서비스 호출에 실패해도 200이며 `awaitingReceiptCount`는 null, `unavailableServices`에 `SALES`가 담김
            - `lowStockSkuCount`는 재고 부족(LOW) 행이 하나라도 있는 고유 SKU 수임. 재고 없음(OUT)은 포함하지 않음
            - `recentMovements`는 자기 지점 창고의 최근 재고 이동이며 최신순 최대 5건임
            - `itemName`은 Item 서비스에서 찾을 수 없으면 null임
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = MobileSummaryResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: 역할 또는 소속 헤더가 없거나 빈 값인 경우",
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
                    description = "- `FORBIDDEN`: BRANCH_STAFF, BRANCH_MANAGER가 아니거나 소속 유형이 BRANCH가 아닌 경우",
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
    MobileSummaryResponse getMobileSummary(
            @Parameter(description = "사용자 역할. Gateway가 전달함", example = "BRANCH_STAFF") String role,
            @Parameter(description = "소속 유형. Gateway가 전달함", example = "BRANCH") String tenancyType,
            @Parameter(description = "소속 코드. Gateway가 전달하며 본인 지점 창고 판별에 쓰임", example = "WH-BR-001") String tenancyCode);
}
