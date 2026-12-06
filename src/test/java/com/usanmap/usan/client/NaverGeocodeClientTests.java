package com.usanmap.usan.client;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.*;

class NaverGeocodeClientTests {
    private NaverGeocodeClient client(HttpStatus status, String body) {
        var client = new NaverGeocodeClient("https://example.test", "id", "secret");
        ReflectionTestUtils.setField(client, "webClient", WebClient.builder()
                .baseUrl("https://example.test")
                .exchangeFunction(request -> Mono.just(ClientResponse.create(status)
                        .header("Content-Type", "application/json").body(body).build())).build());
        return client;
    }

    @Test
    void identifiesQuotaBodyForBothSuccessfulAndErrorHttpStatuses() {
        for (var status : new HttpStatus[]{HttpStatus.OK, HttpStatus.INTERNAL_SERVER_ERROR, HttpStatus.TOO_MANY_REQUESTS}) {
            assertThatThrownBy(() -> client(status, """
                    {"error":{"errorCode":500,"message":"사용량이 한도를 초과했습니다."}}
                    """).geocode("서울").block()).isInstanceOf(GeocodingQuotaExceededException.class);
        }
    }

    @Test
    void preservesOrdinaryHttpErrorAndBody() {
        assertThatThrownBy(() -> client(HttpStatus.INTERNAL_SERVER_ERROR,
                "{\"error\":{\"errorCode\":500,\"message\":\"other error\"}}")
                .geocode("서울").block()).isInstanceOf(WebClientResponseException.class)
                .satisfies(e -> assertThat(((WebClientResponseException) e).getResponseBodyAsString()).contains("other error"));
        assertThatThrownBy(() -> client(HttpStatus.BAD_GATEWAY, "bad gateway").geocode("서울").block())
                .isInstanceOf(WebClientResponseException.class);
    }

    @Test
    void preservesNormalResponseWithAdditionalApiFields() {
        var result = client(HttpStatus.OK, """
                {"status":"OK","meta":{"count":1},"addresses":[{"roadAddress":"서울","distance":0}],"errorMessage":""}
                """).geocode("서울").block();
        assertThat(result.getAddresses().get(0).getRoadAddress()).isEqualTo("서울");
    }
}
