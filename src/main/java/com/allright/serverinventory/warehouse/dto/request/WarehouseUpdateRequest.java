package com.allright.serverinventory.warehouse.dto.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(description = "창고 수정 요청. 이름과 주소만 수정 가능하며 `code`, `type`은 변경되지 않음")
public class WarehouseUpdateRequest {

    @Schema(description = "창고 이름. 다른 창고와 같은 이름 및 한글 자음과 모음만으로 구성된 이름 불가",
            example = "서울 강남 본점", maxLength = 50,
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank
    @Size(max = 50)
    @Pattern(regexp = WarehouseNameValidation.PATTERN, message = WarehouseNameValidation.MESSAGE)
    private String name;

    @Schema(description = "주소. 생략하면 기존 주소를 유지하고, null을 명시하면 주소를 비움",
            example = "서울특별시 강남구 테헤란로 1", maxLength = 200, nullable = true,
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    @Size(max = 200)
    private String address;

    // 요청에 address 필드가 있었는지(null 포함) 여부. 요청 본문의 속성이 아니라 내부 상태이다.
    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean addressProvided;

    @Schema(description = "조회 시점의 `version`. 서버의 현재 값과 다르면 409를 반환함. 응답으로 받은 값을 그대로 전달해야 함",
            example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull
    private Long version;

    // 주소를 포함한 요청 (address가 null이어도 "주소를 비운다"는 의미)
    // Jackson이 이 생성자로 역직렬화하면 생략된 address도 null로 전달되어 구분이 깨지므로 사용하지 않게 한다
    @JsonCreator(mode = JsonCreator.Mode.DISABLED)
    public WarehouseUpdateRequest(String name, String address, Long version) {
        this.name = name;
        this.address = address;
        this.addressProvided = true;
        this.version = version;
    }

    // 주소 필드가 생략된 요청 (기존 주소 유지)
    public static WarehouseUpdateRequest withoutAddress(String name, Long version) {
        WarehouseUpdateRequest request = new WarehouseUpdateRequest();
        request.name = name;
        request.version = version;
        return request;
    }

    // JSON에 address가 있으면 null이어도 호출되고, 생략되면 호출되지 않는다
    @JsonSetter("address")
    public void setAddress(String address) {
        this.address = address;
        this.addressProvided = true;
    }
}
