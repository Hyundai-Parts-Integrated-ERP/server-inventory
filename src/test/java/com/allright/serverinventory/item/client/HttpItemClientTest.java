package com.allright.serverinventory.item.client;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpItemClientTest {

    static final String BASE_URL = "http://item";
    static final String LOOKUP_URL = BASE_URL + "/internal/items/lookup";
    static final String TOKEN = "test-token";

    MockRestServiceServer server;
    HttpItemClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpItemClient(builder, BASE_URL, TOKEN);
    }

    @Test
    @DisplayName("SKU 목록을 토큰과 함께 보내고, 응답을 SKU별 부품 정보로 바꾼다")
    void lookup_mapsResponseBySku() {
        server.expect(requestTo(LOOKUP_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(AuthHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(jsonPath("$.skus.length()").value(2))
                .andRespond(withSuccess("""
                        [{"sku": "BAT-12V-60", "name": "배터리 12V 60Ah", "unit": "EA", "category": "전장",
                          "unitPrice": 120000, "safetyStock": 8, "active": true}]
                        """, MediaType.APPLICATION_JSON));

        // 중복 SKU는 한 번만 보내고, Item에 없는 SKU는 결과에서 빠진다
        Map<String, ItemInfo> result = client.lookup(List.of("BAT-12V-60", "BAT-12V-60", "NO-SUCH"));

        assertThat(result).containsOnlyKeys("BAT-12V-60");
        assertThat(result.get("BAT-12V-60"))
                .isEqualTo(new ItemInfo("BAT-12V-60", "배터리 12V 60Ah", "전장", "EA", 8, true));
        server.verify();
    }

    @Test
    @DisplayName("SKU가 500개를 넘으면 나눠서 호출한다")
    void lookup_splitsOverMaxSize() {
        server.expect(times(2), requestTo(LOOKUP_URL))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<String> skus = IntStream.rangeClosed(1, HttpItemClient.MAX_LOOKUP_SIZE + 1)
                .mapToObj(i -> "SKU-" + i)
                .toList();
        client.lookup(skus);

        server.verify();
    }

    @Test
    @DisplayName("Item 호출이 실패하면 UPSTREAM_UNAVAILABLE을 던진다")
    void lookup_upstreamError() {
        server.expect(requestTo(LOOKUP_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.lookup(List.of("BAT-12V-60")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE));
    }

    @Test
    @DisplayName("빈 SKU 목록은 호출하지 않는다")
    void lookup_emptySkipsCall() {
        assertThat(client.lookup(List.of())).isEmpty();
        server.verify();
    }
}
