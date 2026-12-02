package com.allright.serverinventory.global.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "공통 에러 응답")
public record ErrorResponse(
        @Schema(description = "에러 코드. 클라이언트 분기에 사용", example = "VALIDATION_ERROR")
        String code,

        @Schema(description = "사용자에게 보여줄 수 있는 메시지", example = "입력값을 확인해 주세요.")
        String message,

        @Schema(description = "요청 추적 ID. 문의 시 함께 전달", example = "4bf92f3577b34da6a3ce929d0e0e4736")
        String traceId,

        @Schema(description = "필드별 오류 목록. 검증 실패 등 필드 단위 오류가 있을 때만 포함")
        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        List<FieldViolation> errors
) {

    @Schema(description = "필드 단위 오류")
    public record FieldViolation(
            @Schema(description = "오류가 난 요청 필드명", example = "supplyWarehouseCode")
            String field,

            @Schema(description = "오류 사유", example = "지점은 담당 창고가 필수입니다.")
            String reason
    ) {
    }
}
