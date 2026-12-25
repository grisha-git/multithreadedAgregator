package org.example.http;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

public class HttpClientWrapper implements AutoCloseable {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private final HttpClient client;

    public HttpClientWrapper() {
        this.client = HttpClient.newBuilder() //позволяет вписать настройки дл клиента
                .followRedirects(HttpClient.Redirect.NORMAL) //если не меняют с GET на POST
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
    }

    public Optional<String> get(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("User-Agent", "JavaDataAggregator/1.0")
                .header("Accept", "application/json")
                .GET()
                .timeout(REQUEST_TIMEOUT)
                .build();

        var pending = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            HttpResponse<String> response = pending.get(REQUEST_TIMEOUT.toNanos(), TimeUnit.NANOSECONDS);
            if (response.statusCode() == 204) {
                return Optional.empty();
            }
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return Optional.of(response.body());
            }
            throw new IOException("HTTP error " + response.statusCode() + " for URL: " + url);
        } catch (InterruptedException e) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request was interrupted for URL: " + url, e);
        } catch (TimeoutException e) {
            pending.cancel(true);
            HttpTimeoutException timeout = new HttpTimeoutException("HTTP response timed out for URL: " + url);
            timeout.initCause(e);
            throw timeout;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException cause) {
                throw cause;
            }
            throw new IOException("HTTP request failed for URL: " + url, e.getCause());
        }
    }

    @Override
    public void close() {
        client.shutdownNow();
    }

    public static String buildUrl(String baseUrl, Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return baseUrl;
        }
        String query = params.entrySet().stream() //превращаем мапу во множество сначала а потом в поток
                .map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return baseUrl + (baseUrl.contains("?") ? "&" : "?") + query;
    }
}
