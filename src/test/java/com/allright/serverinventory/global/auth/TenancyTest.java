package com.allright.serverinventory.global.auth;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenancyTest {

    @ParameterizedTest(name = "type={0}, code={1}")
    @CsvSource(nullValues = "null", value = {"null, HQ", "HQ, null", "'', HQ", "BRANCH, ''", "'  ', WH-BR-001"})
    @DisplayName("소속 헤더가 없으면 UNAUTHENTICATED이다")
    void missingHeader(String type, String code) {
        assertThatThrownBy(() -> Tenancy.of(type, code))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UNAUTHENTICATED));
    }

    @Test
    @DisplayName("본사는 모든 창고에 접근할 수 있다")
    void hq_canAccessAll() {
        Tenancy hq = Tenancy.of("HQ", "HQ");

        assertThat(hq.canAccess("WH-HQ-001")).isTrue();
        assertThat(hq.canAccess("WH-BR-001")).isTrue();
    }

    @Test
    @DisplayName("지점은 자기 지점 창고만 접근할 수 있다")
    void branch_canAccessOwnOnly() {
        Tenancy branch = Tenancy.of("BRANCH", "WH-BR-001");

        assertThat(branch.canAccess("WH-BR-001")).isTrue();
        assertThat(branch.canAccess("WH-BR-002")).isFalse();
        assertThat(branch.canAccess("WH-HQ-001")).isFalse();
    }

    @Test
    @DisplayName("알 수 없는 소속 유형은 접근할 수 없다")
    void unknownType_denied() {
        assertThat(Tenancy.of("DEALER", "WH-BR-001").canAccess("WH-BR-001")).isFalse();
    }
}
