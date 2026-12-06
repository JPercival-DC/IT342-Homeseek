package com.homeseek.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Turns a listing address into coordinates (SRS FR-014). The only class that calls the geocoder, and a failure never
 * blocks saving a listing: it is saved without a pin and the owner can set one (FR-017).
 * ponytail: uses OpenStreetMap Nominatim (no key needed, about 1 request per second). The SRS names Google Maps;
 * swap the URL/response parsing for Google's Geocoding API if a key is available. Blank GEOCODING_URL turns it off.
 */
@Service
public class GeocodingService {

    private static final Logger log = LoggerFactory.getLogger(GeocodingService.class);

    public record Point(BigDecimal latitude, BigDecimal longitude) {}

    private final RestClient http;

    public GeocodingService(@Value("${homeseek.geocoding.url:}") String url) {
        if (url == null || url.isBlank()) {
            this.http = null;
        } else {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(4000);
            factory.setReadTimeout(4000);
            this.http = RestClient.builder().requestFactory(factory).baseUrl(url)
                    .defaultHeader("User-Agent", "HomeSeek/1.0 (student project)").build();
        }
    }

    public Optional<Point> locate(String address, String barangay) {
        if (http == null) {
            return Optional.empty();
        }
        try {
            String query = address + ", " + barangay + ", Cebu City, Philippines";
            JsonNode result = http.get().uri(b -> b.queryParam("q", query).queryParam("format", "json").queryParam("limit", 1).build())
                    .retrieve().body(JsonNode.class);
            if (result == null || !result.isArray() || result.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new Point(round(result.get(0).path("lat").asText()), round(result.get(0).path("lon").asText())));
        } catch (RuntimeException e) {
            log.warn("Geocoding failed, saving the listing without coordinates: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static BigDecimal round(String value) {
        return new BigDecimal(value).setScale(6, RoundingMode.HALF_UP);
    }
}
