package com.allright.serverinventory.stock.dto.response;

import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.domain.StockMovement;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "모바일 홈 요약")
public record MobileSummaryResponse(
        @Schema(description = "입고 대기 건수. Sales 서비스 호출에 실패하면 null임", example = "1", nullable = true)
        Integer awaitingReceiptCount,

        @Schema(description = "재고 부족(LOW) 행이 하나라도 있는 고유 SKU 수. 재고 없음(OUT)은 포함하지 않음", example = "2")
        int lowStockSkuCount,

        @Schema(description = "자기 지점 창고의 최근 재고 이동. 최신순 최대 5건")
        List<RecentMovement> recentMovements,

        @Schema(description = "호출에 실패한 서비스 목록. 모두 성공하면 빈 목록임", example = "[]")
        List<String> unavailableServices
) {

    @Schema(name = "MobileRecentMovement", description = "모바일 홈의 최근 재고 이동")
    public record RecentMovement(
            @Schema(description = "이력 ID", example = "9905")
            Long id,

            @Schema(description = "발생 시각", example = "2026-11-25T10:12:00+09:00")
            OffsetDateTime occurredAt,

            @Schema(description = "이동 유형", example = "OUTBOUND")
            MovementType type,

            @Schema(description = "수량. 입고는 양수, 출고는 음수임", example = "-4")
            int quantity,

            @Schema(description = "부품 SKU", example = "BRK-PAD-FR-001")
            String sku,

            @Schema(description = "부품 이름. Item 서비스에서 찾을 수 없으면 null임", example = "브레이크 패드 전륜", nullable = true)
            String itemName
    ) {
        public static RecentMovement of(StockMovement movement, String itemName) {
            return new RecentMovement(
                    movement.getId(), movement.getOccurredAt(), movement.getType(),
                    movement.getQuantity(), movement.getSku(), itemName);
        }
    }
}
