package com.allright.serverinventory.warehouse.controller.docs;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.warehouse.dto.response.WarehouseInternalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;

@Tag(name = "Internal Warehouse", description = "서비스 간 창고 검증 (Gateway 미노출)")
public interface InternalWarehouseControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "창고 검증",
            description = """
            주문, 입고 등록 전에 창고를 사용할 수 있는지 확인함
            - 비활성 창고도 200으로 조회되며 `active`가 false임. 호출 측에서 `active`를 확인해야 함
            - `type`으로 HQ와 BRANCH를 구분하고, 지점은 `supplyWarehouseCode`가 담당 HQ 창고임
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WarehouseInternalResponse.class))),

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
    WarehouseInternalResponse getWarehouse(
            @Parameter(description = "창고 코드", example = "WH-BR-001") String code);
}
