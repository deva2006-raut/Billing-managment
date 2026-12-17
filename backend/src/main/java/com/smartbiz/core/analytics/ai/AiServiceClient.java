package com.smartbiz.core.analytics.ai;

import com.smartbiz.core.analytics.ai.dto.AiPayloads.AiForecastApiResponse;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.AiInsightsApiResponse;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.PyForecastRequest;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.PyForecastResponse;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.PyInsightsRequest;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.PyInsightsResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

@Component
public class AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);
    private static final String INTERNAL_KEY_HEADER = "X-Internal-Service-Key";

    private final AiServiceProperties properties;
    private final RestClient.Builder restClientBuilder;

    public AiServiceClient(AiServiceProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClientBuilder = restClientBuilder;
        if (properties.getInternalKey() == null || properties.getInternalKey().isBlank()) {
            log.warn("AI service internal authentication key is not configured. AI endpoints will return UNAVAILABLE.");
        }
    }

    public AiForecastApiResponse fetchForecast(PyForecastRequest request) {
        String key = properties.getInternalKey();
        if (key == null || key.isBlank()) {
            return unavailableForecast(
                    request.currencyCode(),
                    "AI service internal authentication key is not configured on the backend."
            );
        }

        try {
            PyForecastResponse py = buildRestClient()
                    .post()
                    .uri("/internal/v1/ai/forecast")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(INTERNAL_KEY_HEADER, key)
                    .body(request)
                    .retrieve()
                    .body(PyForecastResponse.class);

            if (py == null) {
                return unavailableForecast(request.currencyCode(), "AI service returned an empty forecast response.");
            }

            return new AiForecastApiResponse(
                    true,
                    py.status(),
                    null,
                    py.currencyCode(),
                    py.forecastPeriod(),
                    py.dataPeriodUsed(),
                    py.dataPointsCount(),
                    py.methodology(),
                    py.confidenceLevel(),
                    py.trendDirection(),
                    py.predictedTotalRevenue(),
                    py.predictions() != null ? py.predictions() : List.of(),
                    py.productPredictions() != null ? py.productPredictions() : List.of(),
                    py.insufficientDataReason(),
                    py.limitations() != null ? py.limitations() : List.of()
            );
        } catch (RestClientResponseException ex) {
            log.warn("AI forecast request rejected with HTTP status={}", ex.getStatusCode().value());
            return unavailableForecast(
                    request.currencyCode(),
                    "AI forecasting service rejected the request (status " + ex.getStatusCode().value() + ")."
            );
        } catch (RestClientException ex) {
            log.warn("AI forecasting service unreachable or timed out: {}", ex.getMessage());
            return unavailableForecast(
                    request.currencyCode(),
                    "AI forecasting service is temporarily unavailable or timed out."
            );
        }
    }

    public AiInsightsApiResponse fetchInsights(PyInsightsRequest request) {
        String key = properties.getInternalKey();
        if (key == null || key.isBlank()) {
            return unavailableInsights(
                    request.currencyCode(),
                    "AI service internal authentication key is not configured on the backend."
            );
        }

        try {
            PyInsightsResponse py = buildRestClient()
                    .post()
                    .uri("/internal/v1/ai/insights")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(INTERNAL_KEY_HEADER, key)
                    .body(request)
                    .retrieve()
                    .body(PyInsightsResponse.class);

            if (py == null) {
                return unavailableInsights(request.currencyCode(), "AI service returned an empty insights response.");
            }

            return new AiInsightsApiResponse(
                    true,
                    py.status(),
                    null,
                    py.currencyCode(),
                    py.dataPeriodUsed(),
                    py.dataPointsCount(),
                    py.salesTrendDirection(),
                    py.salesTrendPercent(),
                    py.anomalyDetectionReady(),
                    py.anomalyInsufficientReason(),
                    py.anomalies() != null ? py.anomalies() : List.of(),
                    py.lowStockAlerts() != null ? py.lowStockAlerts() : List.of(),
                    py.insights() != null ? py.insights() : List.of(),
                    py.limitations() != null ? py.limitations() : List.of()
            );
        } catch (RestClientResponseException ex) {
            log.warn("AI insights request rejected with HTTP status={}", ex.getStatusCode().value());
            return unavailableInsights(
                    request.currencyCode(),
                    "AI insights service rejected the request (status " + ex.getStatusCode().value() + ")."
            );
        } catch (RestClientException ex) {
            log.warn("AI insights service unreachable or timed out: {}", ex.getMessage());
            return unavailableInsights(
                    request.currencyCode(),
                    "AI insights service is temporarily unavailable or timed out."
            );
        }
    }

    private RestClient buildRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.max(200, properties.getConnectTimeoutMs()));
        factory.setReadTimeout(Math.max(200, properties.getReadTimeoutMs()));
        return restClientBuilder.clone()
                .baseUrl(properties.getUrl())
                .requestFactory(factory)
                .build();
    }

    private AiForecastApiResponse unavailableForecast(String currencyCode, String notice) {
        return new AiForecastApiResponse(
                false,
                "UNAVAILABLE",
                notice,
                currencyCode,
                "Unavailable",
                "Unavailable",
                0,
                "Unavailable",
                "Unavailable",
                "INSUFFICIENT_DATA",
                null,
                List.of(),
                List.of(),
                notice,
                List.of("Live AI forecasting service could not be reached; core business analytics remain unaffected.")
        );
    }

    private AiInsightsApiResponse unavailableInsights(String currencyCode, String notice) {
        return new AiInsightsApiResponse(
                false,
                "UNAVAILABLE",
                notice,
                currencyCode,
                "Unavailable",
                0,
                "INSUFFICIENT_DATA",
                null,
                false,
                notice,
                List.of(),
                List.of(),
                List.of(),
                List.of("Live AI insights service could not be reached; core business analytics remain unaffected.")
        );
    }

}
