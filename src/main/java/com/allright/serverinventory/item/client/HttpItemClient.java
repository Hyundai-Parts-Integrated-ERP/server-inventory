package com.allright.serverinventory.item.client;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class HttpItemClient implements ItemClient {

    // Item lookup API가 한 번에 받는 SKU 최대 개수
    static final int MAX_LOOKUP_SIZE = 500;

    private static final ParameterizedTypeReference<List<ItemInfo>> ITEM_LIST = new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    // 타임아웃은 spring.http.clients 설정이 Builder에 적용됨
    public HttpItemClient(
            RestClient.Builder builder,
            @Value("${services.item.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    @Override
    public Map<String, ItemInfo> lookup(Collection<String> skus) {
        List<String> distinctSkus = skus.stream().distinct().toList();
        if (distinctSkus.isEmpty()) {
            return Map.of();
        }

        // 재고 목록 전체 조회처럼 SKU가 500개를 넘을 수 있어 나눠서 호출함
        Map<String, ItemInfo> result = new HashMap<>();
        for (int from = 0; from < distinctSkus.size(); from += MAX_LOOKUP_SIZE) {
            List<String> chunk = distinctSkus.subList(from, Math.min(from + MAX_LOOKUP_SIZE, distinctSkus.size()));
            for (ItemInfo item : call(chunk)) {
                result.putIfAbsent(item.sku(), item);
            }
        }
        return result;
    }

    // 부품명 없이 재고를 보여주면 화면이 틀린 정보를 내보내므로, 실패는 조회 전체를 503으로 끝냄
    private List<ItemInfo> call(List<String> skus) {
        try {
            List<ItemInfo> items = restClient.post()
                    .uri("/internal/items/lookup")
                    .body(new LookupRequest(skus))
                    .retrieve()
                    .body(ITEM_LIST);
            if (items == null) {
                throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE);
            }
            return items;
        } catch (RestClientException e) {
            throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }

    private record LookupRequest(List<String> skus) {
    }
}
