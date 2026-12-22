package com.allright.serverinventory.warehouse.dto.request;

import com.allright.serverinventory.warehouse.domain.WarehouseType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "창고 등록 요청")
public record WarehouseCreateRequest(
        @Schema(description = "창고 코드. WH-HQ-001 또는 WH-BR-001 형식이며 대문자로 저장됨. 중복 및 변경 불가",
                example = "WH-BR-001", maxLength = 9, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 9)
        @Pattern(regexp = "WH-(?:HQ|BR)-[0-9]{3}", flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "창고 코드는 WH-HQ-001 또는 WH-BR-001 형식으로 입력해야 합니다.")
        String code,

        @Schema(description = "창고 이름. 중복 및 한글 자음과 모음만으로 구성된 이름 불가",
                example = "서울 강남지점", maxLength = 50,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 50)
        @Pattern(regexp = WarehouseNameValidation.PATTERN, message = WarehouseNameValidation.MESSAGE)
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
