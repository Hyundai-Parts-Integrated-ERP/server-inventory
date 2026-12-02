package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.global.exception.ErrorResponse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.WarehouseCreateRequest;
import com.allright.serverinventory.warehouse.dto.WarehouseResponse;
import com.allright.serverinventory.warehouse.dto.WarehouseUpdateRequest;
import com.allright.serverinventory.warehouse.service.WarehouseCommandService;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/warehouses")
@RequiredArgsConstructor
@Tag(name = "Warehouse", description = "창고 조회·관리 API")
public class WarehouseController {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private final WarehouseQueryService warehouseQueryService;
    private final WarehouseCommandService warehouseCommandService;

    @Operation(summary = "창고 목록",
            description = "코드 오름차순으로 전체 창고를 반환합니다. type, active를 생략하면 해당 조건으로 거르지 않습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(mediaType = JSON,
                            array = @ArraySchema(schema = @Schema(implementation = WarehouseResponse.class)))),
            @ApiResponse(responseCode = "400", description = "type 값이 HQ, BRANCH가 아님",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @GetMapping
    public List<WarehouseResponse> getWarehouses(
            @Parameter(description = "창고 유형 필터 (HQ, BRANCH). 생략하면 전체", example = "BRANCH")
            @RequestParam(required = false) WarehouseType type,
            @Parameter(description = "활성 여부 필터. 생략하면 활성·비활성 모두", example = "true")
            @RequestParam(required = false) Boolean active) {
        return warehouseQueryService.getWarehouses(type, active);
    }

    @Operation(summary = "창고 상세")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = WarehouseResponse.class))),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @GetMapping("/{code}")
    public WarehouseResponse getWarehouse(
            @Parameter(description = "창고 코드", example = "WH-BR-001") @PathVariable String code) {
        return warehouseQueryService.getWarehouse(code);
    }

    // TODO: ADMIN, HQ_MANAGER 권한 검사 (공통 헤더 확정 후)
    @Operation(summary = "창고 등록",
            description = """
                    새 창고를 활성 상태로 등록합니다.
                    - code는 영문·숫자·하이픈만 가능하며 중복될 수 없습니다.
                    - type이 BRANCH이면 supplyWarehouseCode(존재하는 HQ 창고)가 필수입니다.
                    - type이 HQ이면 supplyWarehouseCode는 null이어야 합니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "등록 성공. version은 0",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = WarehouseResponse.class))),
            @ApiResponse(responseCode = "400", description = "입력값 오류. errors[]에 필드별 사유 포함",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "필드 형식 오류", value = """
                                            {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"code","reason":"영어, 숫자, 하이픈만 사용할 수 있습니다."}]}
                                            """),
                                    @ExampleObject(name = "담당 창고 오류", value = """
                                            {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"supplyWarehouseCode","reason":"지점은 담당 창고가 필수입니다."}]}
                                            """)
                            })),
            @ApiResponse(responseCode = "409", description = "창고 코드 중복",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "DUPLICATE_WAREHOUSE_CODE", value = """
                                    {"code":"DUPLICATE_WAREHOUSE_CODE","message":"이미 사용 중인 창고 코드입니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseResponse createWarehouse(@Valid @RequestBody WarehouseCreateRequest request) {
        return warehouseCommandService.create(request);
    }

    // TODO: ADMIN, HQ_MANAGER 권한 검사 (공통 헤더 확정 후)
    @Operation(summary = "창고 수정 (이름 / 주소)",
            description = """
                    이름과 주소만 수정합니다. code, type은 등록 후 변경할 수 없으며 요청에 보내도 무시됩니다.
                    address를 생략하면 기존 주소가 유지되고, null을 명시하면 주소가 비워집니다.
                    조회 시점의 version을 함께 보내야 하며, 그 사이 다른 사용자가 수정했다면 409를 반환합니다.
                    성공하면 응답의 version이 1 증가하므로 이후 요청에는 응답의 version을 사용하세요.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = WarehouseResponse.class))),
            @ApiResponse(responseCode = "400", description = "입력값 오류 (이름 누락, version 누락 등)",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"version","reason":"널이어서는 안됩니다"}]}
                                    """))),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """))),
            @ApiResponse(responseCode = "409", description = "version 불일치. 다시 조회한 뒤 재시도",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                    {"code":"CONCURRENT_MODIFICATION","message":"다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """)))
    })
    @PatchMapping("/{code}")
    public WarehouseResponse updateWarehouse(
            @Parameter(description = "수정할 창고 코드", example = "WH-BR-001") @PathVariable String code,
            @Valid @RequestBody WarehouseUpdateRequest request) {
        return warehouseCommandService.update(code, request);
    }

    // TODO: ADMIN, HQ_MANAGER 권한 검사 (공통 헤더 확정 후)
    @Operation(summary = "창고 비활성 / 해제",
            description = """
                    active=false이면 비활성, true이면 해제(활성)합니다.
                    - 비활성 창고도 기존 재고와 이력은 유지되며, 신규 입출고 대상에서만 제외됩니다.
                    - 마지막 활성 본사(HQ) 창고는 비활성화할 수 없습니다.
                    - 이미 요청한 상태와 같으면 변경 없이 현재 상태를 반환하며 version도 증가하지 않습니다.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "변경 성공 (또는 이미 같은 상태)",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = WarehouseResponse.class))),
            @ApiResponse(responseCode = "400", description = "입력값 오류 (active 누락, version 누락 등)",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736","errors":[{"field":"active","reason":"널이어서는 안됩니다"}]}
                                    """))),
            @ApiResponse(responseCode = "404", description = "창고 없음",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                    {"code":"WAREHOUSE_NOT_FOUND","message":"창고를 찾을 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                    """))),
            @ApiResponse(responseCode = "409", description = "version 불일치 또는 마지막 활성 HQ 창고",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                            {"code":"CONCURRENT_MODIFICATION","message":"다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                            """),
                                    @ExampleObject(name = "LAST_HQ_WAREHOUSE", value = """
                                            {"code":"LAST_HQ_WAREHOUSE","message":"마지막 활성 본사 창고는 비활성화할 수 없습니다.","traceId":"4bf92f3577b34da6a3ce929d0e0e4736"}
                                            """)
                            }))
    })
    @PatchMapping("/{code}/active")
    public WarehouseResponse changeActive(
            @Parameter(description = "대상 창고 코드", example = "WH-BR-001") @PathVariable String code,
            @Valid @RequestBody WarehouseActiveRequest request) {
        return warehouseCommandService.changeActive(code, request);
    }
}
