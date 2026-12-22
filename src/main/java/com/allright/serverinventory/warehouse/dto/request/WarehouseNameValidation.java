package com.allright.serverinventory.warehouse.dto.request;

final class WarehouseNameValidation {

    static final String PATTERN = "(?Us)\\A(?![\\p{InHangul_Jamo}\\p{InHangul_Compatibility_Jamo}"
            + "\\p{InHangul_Jamo_Extended_A}\\p{InHangul_Jamo_Extended_B}\\uFFA0-\\uFFDC\\s]+\\z).*\\z";
    static final String MESSAGE = "창고 이름을 한글 자음과 모음만으로 입력할 수 없습니다.";

    private WarehouseNameValidation() {
    }
}
