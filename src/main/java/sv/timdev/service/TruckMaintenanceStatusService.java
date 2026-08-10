package sv.timdev.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import sv.timdev.dto.TruckMaintenanceStatus;
import sv.timdev.dto.TruckMaintenanceStatusSummary;

@Service
public class TruckMaintenanceStatusService {

    private static final Logger log = LoggerFactory.getLogger(TruckMaintenanceStatusService.class);

    private final RestTemplate restTemplate;
    private final String apiBaseUrl;
    private final String apiKey;

    public TruckMaintenanceStatusService(
            RestTemplateBuilder restTemplateBuilder,
            @Value("${truck-status.api-base-url}") String apiBaseUrl,
            @Value("${truck-status.api-key}") String apiKey) {
        this.restTemplate = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(2))
                .readTimeout(Duration.ofSeconds(2))
                .build();
        this.apiBaseUrl = apiBaseUrl;
        this.apiKey = apiKey;
    }

    public Map<String, TruckMaintenanceStatusSummary> getStatuses(Collection<String> licensePlates) {
        List<String> uniquePlates = licensePlates.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(plate -> !plate.isEmpty())
                .distinct()
                .toList();
        Map<String, TruckMaintenanceStatusSummary> result = new LinkedHashMap<>();
        List<Future<TruckMaintenanceStatusSummary>> futures = new ArrayList<>();

        ExecutorService executor = Executors.newFixedThreadPool(
                Math.max(1, Math.min(uniquePlates.size(), 8)));
        try {
            for (String plate : uniquePlates) {
                futures.add(executor.submit(() -> new TruckMaintenanceStatusSummary(
                        getStatus(plate, "fats"),
                        getStatus(plate, "oils"))));
            }
            for (int index = 0; index < uniquePlates.size(); index++) {
                try {
                    result.put(uniquePlates.get(index), futures.get(index).get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    result.put(uniquePlates.get(index), new TruckMaintenanceStatusSummary(null, null));
                } catch (ExecutionException exception) {
                    log.warn("Could not load truck status for {}: {}",
                            uniquePlates.get(index), exception.getCause().getMessage());
                    result.put(uniquePlates.get(index), new TruckMaintenanceStatusSummary(null, null));
                }
            }
        } finally {
            executor.shutdownNow();
        }
        return result;
    }

    private TruckMaintenanceStatus getStatus(String licensePlate, String type) {
        String url = UriComponentsBuilder.fromUriString(apiBaseUrl)
                .pathSegment(type)
                .queryParam("licensePlate", licensePlate)
                .encode()
                .toUriString();

        HttpHeaders headers = new HttpHeaders();
        headers.set("x-api-key", apiKey);
        try {
            return restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    TruckMaintenanceStatus.class).getBody();
        } catch (RestClientException exception) {
            log.warn("Could not load {} status for truck {}: {}",
                    type, licensePlate, exception.getMessage());
            return null;
        }
    }

    public void markApprovedRequestDeducted(Long requestId, Long deductionId) {
        String url = UriComponentsBuilder.fromUriString(apiBaseUrl)
                .pathSegment("requests", requestId.toString(), "deduction")
                .queryParam("action", "DEDUCTED")
                .queryParam("deduction_id", deductionId)
                .encode()
                .toUriString();
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-api-key", apiKey);
        try {
            restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(headers), Map.class);
        } catch (RestClientException exception) {
            log.warn("Could not mark approved maintenance request {} deducted with deduction ID {}: {}",
                    requestId, deductionId, exception.getMessage());
        }
    }
}
