package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.warehouse.dto.WarehouseInternalResponse;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/warehouses")
@RequiredArgsConstructor
@Tag(name = "Internal Warehouse", description = "서비스 간 창고 검증 API (Gateway 미노출)")
public class InternalWarehouseController {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private final WarehouseQueryService warehouseQueryService;

    @Operation(summary = "창고 활성/유형/지점 검증",
            description = """
                    주문·입고 등록 전에 창고가 사용 가능한지 확인합니다.
                    - 비활성 창고도 404가 아니라 200으로 조회되며, active=false로 내려갑니다. 호출 측에서 active를 확인하세요.
                    - type으로 HQ/BRANCH를 구분하고, 지점이면 supplyWarehouseCode로 담당 본사 창고를 알 수 있습니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = WarehouseInternalResponse.class))),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @GetMapping("/{code}")
    public WarehouseInternalResponse getWarehouse(
            @Parameter(description = "창고 코드", example = "WH-BR-001") @PathVariable String code) {
        return warehouseQueryService.getInternalWarehouse(code);
    }
}
