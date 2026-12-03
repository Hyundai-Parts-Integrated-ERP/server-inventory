package com.allright.serverinventory.item.client;

import com.allright.serverinventory.global.util.SeedCsv;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

// TODO: Item 서비스가 준비되면 POST /internal/items/lookup 호출 구현으로 교체
@Component
public class StubItemClient implements ItemClient {

    // sku | name | category | unit | safety_stock | unit_price | active
    private final Map<String, ItemInfo> items = SeedCsv.read("seed/items.csv").stream()
            .map(c -> new ItemInfo(
                    c[0], c[1], c[2], c[3],
                    Integer.parseInt(c[4]),
                    Boolean.parseBoolean(c[6])))
            .collect(Collectors.toUnmodifiableMap(ItemInfo::sku, Function.identity()));

    @Override
    public Map<String, ItemInfo> lookup(Collection<String> skus) {
        return skus.stream()
                .distinct()
                .map(items::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));
    }
}
