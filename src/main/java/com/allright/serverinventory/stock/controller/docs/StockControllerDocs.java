package com.allright.serverinventory.stock.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.stock.dto.StockResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

@Tag(name = "Stock", description = "재고 조회")
public interface StockControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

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
}
