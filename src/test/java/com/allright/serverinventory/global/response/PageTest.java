package com.allright.serverinventory.global.response;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageTest {

    @ParameterizedTest(name = "전체 {0}건, page {1}, size {2} -> {3}건, {4}페이지")
    @CsvSource({
            "137, 0, 20, 20, 7",
            "137, 6, 20, 17, 7",
            "137, 7, 20, 0, 7",
            "40, 1, 20, 20, 2",
            "0, 0, 20, 0, 0",
            "5, 2147483647, 100, 0, 1"
    })
    @DisplayName("페이지를 잘라내고 전체 페이지 수를 계산한다")
    void slice(int total, int page, int size, int expectedContent, int expectedPages) {
        List<Integer> all = IntStream.range(0, total).boxed().toList();

        PageResponse<Integer> result = PageResponse.of(all, page, size);

        assertThat(result.content()).hasSize(expectedContent);
        assertThat(result.totalElements()).isEqualTo(total);
        assertThat(result.totalPages()).isEqualTo(expectedPages);
    }

    @ParameterizedTest(name = "page {0}, size {1}")
    @CsvSource({"-1, 20, page", "0, 0, size", "0, 101, size"})
    @DisplayName("범위를 벗어난 page, size는 VALIDATION_ERROR이다")
    void invalidQuery(int page, int size, String field) {
        assertThatThrownBy(() -> PageQuery.of(page, size))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
                    assertThat(e.getErrors()).singleElement()
                            .satisfies(v -> assertThat(v.field()).isEqualTo(field));
                });
    }

    @ParameterizedTest(name = "page {0}, size {1} -> 오버플로 {2}")
    @CsvSource({
            "0, 20, false",
            "21474836, 100, false",
            "21474837, 100, true",
            "2147483647, 1, false",
            "2147483647, 2, true"
    })
    @DisplayName("page × size가 int 범위를 넘는지 판단한다")
    void offsetOverflow(int page, int size, boolean expected) {
        assertThat(new PageQuery(page, size).isOffsetOverflow()).isEqualTo(expected);
    }
}
