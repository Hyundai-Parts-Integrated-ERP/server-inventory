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

    public static void requireWarehouseManager(String role) {
        if (role == null || role.isBlank()) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED);
        }
        if (!WAREHOUSE_MANAGERS.contains(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }
}
