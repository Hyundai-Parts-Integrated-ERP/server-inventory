package com.allright.serverinventory.warehouse.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "창고 수정 요청. 이름과 주소만 수정할 수 있고 code, type은 변경되지 않음")
public record WarehouseUpdateRequest(
        @Schema(description = "창고 이름", example = "서울 강남 본점", maxLength = 50,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 50)
        String name,

        @Schema(description = "주소. null을 보내면 주소가 비워짐", example = "서울특별시 강남구 테헤란로 1",
                maxLength = 200, nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 200)
        String address,

        @Schema(description = "조회 시점의 version. 서버의 현재 값과 다르면 409. 응답으로 받은 version을 그대로 전달",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Long version
) {
}
