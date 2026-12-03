package com.zerotrust.gateway.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.zerotrust.gateway.config.OpenFgaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class OpenFgaClient implements AuthorizationClient {

    private static final Logger log = LoggerFactory.getLogger(OpenFgaClient.class);

    private final RestClient restClient;
    private final OpenFgaProperties properties;
    private final AtomicReference<String> activeStoreId = new AtomicReference<>();

    public OpenFgaClient(OpenFgaProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
            .baseUrl(properties.baseUrl())
            .build();

        if (properties.storeId() != null && !properties.storeId().isBlank()) {
            this.activeStoreId.set(properties.storeId());
        }
    }

    public boolean check(String user, String relation, String object) {
        String storeId = getOrResolveStoreId();
        if (storeId == null) {
            log.error("Cannot perform OpenFGA check: No active Store ID found or resolved");
            return false;
        }

        try {
            CheckRequest request = new CheckRequest(
                new TupleKey(user, relation, object),
                properties.modelId() != null && !properties.modelId().isBlank() ? properties.modelId() : null
            );

            log.debug("Calling OpenFGA Check: user='{}', relation='{}', object='{}' on store='{}'",
                user, relation, object, storeId);

            CheckResponse response = restClient.post()
                .uri("/stores/{storeId}/check", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(CheckResponse.class);

            boolean allowed = response != null && Boolean.TRUE.equals(response.allowed());
            log.info("OpenFGA Check result: allowed={} for user='{}', relation='{}', object='{}'",
                allowed, user, relation, object);
            return allowed;
        } catch (Exception ex) {
            log.error("Failed to execute OpenFGA check: {}", ex.getMessage(), ex);
            return false;
        }
    }

    @Override
    public boolean writeTuple(String user, String relation, String object) {
        String storeId = getOrResolveStoreId();
        if (storeId == null) {
            log.error("Cannot perform OpenFGA write: No active Store ID found or resolved");
            return false;
        }

        try {
            WritePayload payload = new WritePayload(
                new Writes(List.of(new TupleKey(user, relation, object))),
                null
            );

            log.debug("Writing OpenFGA tuple: user='{}', relation='{}', object='{}' on store='{}'",
                user, relation, object, storeId);

            restClient.post()
                .uri("/stores/{storeId}/write", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();

            log.info("Successfully wrote OpenFGA tuple: user='{}', relation='{}', object='{}'",
                user, relation, object);
            return true;
        } catch (Exception ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("already exists")) {
                log.info("OpenFGA tuple already exists: user='{}', relation='{}', object='{}'", user, relation, object);
                return true;
            }
            log.error("Failed to write OpenFGA tuple: {}", ex.getMessage(), ex);
            return false;
        }
    }

    @Override
    public boolean deleteTuple(String user, String relation, String object) {
        String storeId = getOrResolveStoreId();
        if (storeId == null) {
            log.error("Cannot perform OpenFGA delete: No active Store ID found or resolved");
            return false;
        }

        try {
            WritePayload payload = new WritePayload(
                null,
                new Deletes(List.of(new TupleKey(user, relation, object)))
            );

            log.debug("Deleting OpenFGA tuple: user='{}', relation='{}', object='{}' on store='{}'",
                user, relation, object, storeId);

            restClient.post()
                .uri("/stores/{storeId}/write", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();

            log.info("Successfully deleted OpenFGA tuple: user='{}', relation='{}', object='{}'",
                user, relation, object);
            return true;
        } catch (Exception ex) {
            log.error("Failed to delete OpenFGA tuple: {}", ex.getMessage(), ex);
            return false;
        }
    }

    private String getOrResolveStoreId() {
        if (activeStoreId.get() != null) {
            return activeStoreId.get();
        }

        synchronized (this) {
            if (activeStoreId.get() != null) {
                return activeStoreId.get();
            }

            try {
                StoresListResponse storesList = restClient.get()
                    .uri("/stores")
                    .retrieve()
                    .body(StoresListResponse.class);

                if (storesList != null && storesList.stores() != null) {
                    for (StoreItem s : storesList.stores()) {
                        if ("consent-gateway".equalsIgnoreCase(s.name())) {
                            activeStoreId.set(s.id());
                            log.info("Auto-discovered OpenFGA store 'consent-gateway' with ID: {}", s.id());
                            return s.id();
                        }
                    }
                    if (!storesList.stores().isEmpty()) {
                        String fallbackId = storesList.stores().getFirst().id();
                        activeStoreId.set(fallbackId);
                        log.info("Using first available OpenFGA store with ID: {}", fallbackId);
                        return fallbackId;
                    }
                }
            } catch (Exception ex) {
                log.warn("Could not query OpenFGA stores: {}", ex.getMessage());
            }
        }
        return null;
    }

    public record TupleKey(String user, String relation, String object) {}
    public record CheckRequest(
        @JsonProperty("tuple_key") TupleKey tupleKey,
        @JsonProperty("authorization_model_id") String authorizationModelId
    ) {}
    public record CheckResponse(Boolean allowed, String resolution) {}
    public record Writes(@JsonProperty("tuple_keys") List<TupleKey> tupleKeys) {}
    public record Deletes(@JsonProperty("tuple_keys") List<TupleKey> tupleKeys) {}
    public record WritePayload(Writes writes, Deletes deletes) {}
    public record StoreItem(String id, String name) {}
    public record StoresListResponse(List<StoreItem> stores) {}
}
