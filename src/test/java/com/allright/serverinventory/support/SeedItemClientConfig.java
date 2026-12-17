package com.allright.serverinventory.support;

import com.allright.serverinventory.global.util.SeedCsv;
import com.allright.serverinventory.item.client.ItemClient;
import com.allright.serverinventory.item.client.ItemInfo;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

// DB 통합 테스트가 Item 서버 없이 돌도록 시드 부품 목록으로 응답하는 ItemClient
@TestConfiguration(proxyBeanMethods = false)
public class SeedItemClientConfig {

    @Bean
    @Primary
    ItemClient seedItemClient() {
        // sku | name | category | unit | safety_stock | unit_price | active
        Map<String, ItemInfo> items = SeedCsv.read("seed/items.csv").stream()
                .map(c -> new ItemInfo(c[0], c[1], c[2], c[3], Integer.parseInt(c[4]), Boolean.parseBoolean(c[6])))
                .collect(Collectors.toUnmodifiableMap(ItemInfo::sku, Function.identity()));

        return skus -> skus.stream()
                .distinct()
                .map(items::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));
    }
}
