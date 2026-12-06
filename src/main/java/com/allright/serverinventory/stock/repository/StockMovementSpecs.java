package com.allright.serverinventory.stock.repository;

import com.allright.serverinventory.stock.domain.StockMovement;
import com.allright.serverinventory.stock.dto.StockMovementSearchCondition;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StockMovementSpecs {

    private static final char ESCAPE = '\\';

    // warehouseCodes는 권한이 반영된 창고 목록. 기간은 start 이상 end 미만
    public static Specification<StockMovement> matches(StockMovementSearchCondition condition,
                                                       Collection<String> warehouseCodes,
                                                       OffsetDateTime start, OffsetDateTime end) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("warehouseCode").in(warehouseCodes));
            predicates.add(cb.greaterThanOrEqualTo(root.<OffsetDateTime>get("occurredAt"), start));
            predicates.add(cb.lessThan(root.<OffsetDateTime>get("occurredAt"), end));

            if (StringUtils.hasText(condition.keyword())) {
                predicates.add(cb.like(cb.lower(root.get("sku")), contains(condition.keyword()), ESCAPE));
            }
            if (StringUtils.hasText(condition.sku())) {
                predicates.add(cb.equal(root.get("sku"), condition.sku()));
            }
            if (condition.types() != null && !condition.types().isEmpty()) {
                predicates.add(root.get("type").in(condition.types()));
            }
            if (StringUtils.hasText(condition.sourceNo())) {
                predicates.add(cb.equal(root.get("sourceNo"), condition.sourceNo()));
            }
            if (StringUtils.hasText(condition.performedBy())) {
                predicates.add(cb.equal(root.get("performedBy"), condition.performedBy()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    // %, _는 검색어 그대로의 문자로 취급
    private static String contains(String keyword) {
        String escaped = keyword.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
