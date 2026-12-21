package com.allright.serverinventory.warehouse.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "창고 비활성 / 해제 요청")
public record WarehouseActiveRequest(
        @Schema(description = "true는 해제(활성), false는 비활성. 이미 같은 상태이면 변경 없이 현재 상태를 반환함",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean active,

        @Schema(description = "조회 시점의 `version`. 서버의 현재 값과 다르면 409를 반환함",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Long version
) {
}
