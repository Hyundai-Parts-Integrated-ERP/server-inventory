package com.allright.serverinventory.global.auth;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Set;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RoleGuard {

    // 창고 등록/수정/비활성화가 가능한 역할
    private static final Set<String> WAREHOUSE_MANAGERS = Set.of("ADMIN", "HQ_MANAGER");

    // 지점 직원 역할
    private static final Set<String> BRANCH_MEMBERS = Set.of("BRANCH_MANAGER", "BRANCH_STAFF");

    public static void requireWarehouseManager(String role) {
        validateRole(role);
        if (!WAREHOUSE_MANAGERS.contains(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    public static void requireBranchMember(String role) {
        validateRole(role);
        if (!BRANCH_MEMBERS.contains(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    private static void validateRole(String role) {
        if (role == null || role.isBlank()) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED);
        }
    }
}
