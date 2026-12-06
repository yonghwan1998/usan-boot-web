package com.usanmap.usan.client;

import org.springframework.beans.factory.annotation.Value;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import java.nio.charset.StandardCharsets;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class NaverGeocodeClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    public NaverGeocodeClient(
            @Value("${naver.geocode.base-url}") String baseUrl,
            @Value("${naver.geocode.client-id}") String clientId,
            @Value("${naver.geocode.client-secret}") String clientSecret
    ) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-NCP-APIGW-API-KEY-ID", clientId)
                .defaultHeader("X-NCP-APIGW-API-KEY", clientSecret)
                .build();
    }

    public Mono<NaverGeocodeDto.Response> geocode(String query) {
        return webClient.get()
                .uri(uri -> uri.path("/map-geocode/v2/geocode")
                        .queryParam("query", query)
                        .build())
                .exchangeToMono(response -> response.bodyToMono(String.class).defaultIfEmpty("")
                        .flatMap(body -> {
                            if (isQuotaExceeded(body)) {
                                return Mono.error(new GeocodingQuotaExceededException());
                            }
                            if (response.statusCode().isError()) {
                                return Mono.error(WebClientResponseException.create(
                                        response.statusCode().value(), response.statusCode().toString(),
                                        response.headers().asHttpHeaders(), body.getBytes(StandardCharsets.UTF_8),
                                        StandardCharsets.UTF_8));
                            }
                            if (body.isEmpty()) return Mono.empty();
                            return Mono.fromCallable(() -> objectMapper.readValue(body, NaverGeocodeDto.Response.class));
                        }));
    }

    private boolean isQuotaExceeded(String body) {
        try {
            var json = objectMapper.readTree(body);
            return json != null && json.path("error").path("errorCode").asInt() == 500
                    && "사용량이 한도를 초과했습니다.".equals(json.path("error").path("message").asText());
        } catch (java.io.IOException e) {
            // JSON이 아닌 오류는 호출부에서 기존 HTTP 상태와 본문으로 전달한다.
            return false;
        }
    }

}
