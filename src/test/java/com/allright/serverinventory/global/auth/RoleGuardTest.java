package com.allright.serverinventory.global.auth;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.global.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "HQ_MANAGER"})
    @DisplayName("창고 관리 권한: ADMIN, HQ_MANAGER는 통과한다")
    void warehouseManager_allowed(String role) {
        assertThatCode(() -> RoleGuard.requireWarehouseManager(role)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HQ_STAFF", "BRANCH_MANAGER", "BRANCH_STAFF", "hq_manager", "UNKNOWN"})
    @DisplayName("창고 관리 권한: 그 밖의 역할은 FORBIDDEN이다")
    void otherRoles_forbidden(String role) {
        assertError(role, CommonErrorCode.FORBIDDEN);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("창고 관리 권한: 역할이 없으면 UNAUTHENTICATED이다")
    void missingRole_unauthenticated(String role) {
        assertError(role, CommonErrorCode.UNAUTHENTICATED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"BRANCH_MANAGER", "BRANCH_STAFF"})
    @DisplayName("지점 직원 권한: BRANCH_MANAGER, BRANCH_STAFF는 통과한다")
    void branchMember_allowed(String role) {
        assertThatCode(() -> RoleGuard.requireBranchMember(role)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "HQ_MANAGER", "HQ_STAFF", "branch_staff", "UNKNOWN"})
    @DisplayName("지점 직원 권한: 그 밖의 역할은 FORBIDDEN이다")
    void branchMember_otherRoles_forbidden(String role) {
        assertBranchMemberError(role, CommonErrorCode.FORBIDDEN);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("지점 직원 권한: 역할이 없으면 UNAUTHENTICATED이다")
    void branchMember_missingRole_unauthenticated(String role) {
        assertBranchMemberError(role, CommonErrorCode.UNAUTHENTICATED);
    }

    private void assertError(String role, ErrorCode expected) {
        assertThatThrownBy(() -> RoleGuard.requireWarehouseManager(role))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    private void assertBranchMemberError(String role, ErrorCode expected) {
        assertThatThrownBy(() -> RoleGuard.requireBranchMember(role))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }
}
