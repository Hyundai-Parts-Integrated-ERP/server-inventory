package com.allright.serverinventory.warehouse.dto.request;

import com.allright.serverinventory.warehouse.domain.WarehouseType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "창고 등록 요청")
public record WarehouseCreateRequest(
        @Schema(description = "창고 코드. 영문, 숫자, 하이픈만 가능하고 중복 불가. 등록 후 변경 불가",
                example = "WH-BR-099", maxLength = 30, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 30)
        @Pattern(regexp = "^[A-Za-z0-9-]+$", message = "영어, 숫자, 하이픈만 사용할 수 있습니다.")
        String code,

        @Schema(description = "창고 이름", example = "서울 강남지점", maxLength = 50,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 50)
        String name,

        @Schema(description = "창고 유형. HQ는 본사 창고, BRANCH는 지점. 등록 후 변경 불가",
                example = "BRANCH", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        WarehouseType type,

        @Schema(description = "주소", example = "서울특별시 강남구 테헤란로", maxLength = 200,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 200)
        String address,

        @Schema(description = "담당 본사 창고 코드. `type`이 BRANCH이면 필수(존재하는 HQ 창고), HQ이면 null이어야 함",
                example = "WH-HQ-001", maxLength = 30, nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 30)
        String supplyWarehouseCode
) {
}
