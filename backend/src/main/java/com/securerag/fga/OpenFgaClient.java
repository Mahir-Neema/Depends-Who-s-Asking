package com.securerag.fga;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Minimal OpenFGA HTTP API client. Writes and deletes read first so they are
 * idempotent (the API rejects duplicate writes and deletes of missing tuples).
 */
public class OpenFgaClient {

    public record TupleKey(String user, String relation, String object) {}

    record Store(String id, String name) {}
    record StoresResponse(List<Store> stores) {}
    record ModelCreated(@JsonProperty("authorization_model_id") String authorizationModelId) {}
    record CheckResponse(boolean allowed) {}
    record ListObjectsResponse(List<String> objects) {}
    record ReadTuple(TupleKey key) {}
    record ReadResponse(List<ReadTuple> tuples) {}

    private final RestClient rest;
    private String storeId;
    private String modelId;

    public OpenFgaClient(String baseUrl, RestClient.Builder builder) {
        this.rest = builder.baseUrl(baseUrl).build();
    }

    public String storeId() {
        return storeId;
    }

    public String modelId() {
        return modelId;
    }

    public String ensureStore(String name) {
        StoresResponse existing = rest.get().uri("/stores?page_size=100")
                .retrieve().body(StoresResponse.class);
        if (existing != null && existing.stores() != null) {
            for (Store store : existing.stores()) {
                if (name.equals(store.name())) {
                    storeId = store.id();
                    return storeId;
                }
            }
        }
        Store created = rest.post().uri("/stores")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", name))
                .retrieve().body(Store.class);
        storeId = created.id();
        return storeId;
    }

    /** Models are immutable; each call writes a new version and uses it from now on. */
    public String writeModel(String modelJson) {
        ModelCreated created = rest.post().uri("/stores/{s}/authorization-models", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(modelJson)
                .retrieve().body(ModelCreated.class);
        modelId = created.authorizationModelId();
        return modelId;
    }

    public boolean exists(String user, String relation, String object) {
        ReadResponse response = rest.post().uri("/stores/{s}/read", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("tuple_key", new TupleKey(user, relation, object)))
                .retrieve().body(ReadResponse.class);
        return response != null && response.tuples() != null && !response.tuples().isEmpty();
    }

    public void write(String user, String relation, String object) {
        if (exists(user, relation, object)) {
            return;
        }
        rest.post().uri("/stores/{s}/write", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("writes", Map.of("tuple_keys", List.of(new TupleKey(user, relation, object))),
                        "authorization_model_id", modelId))
                .retrieve().toBodilessEntity();
    }

    public void delete(String user, String relation, String object) {
        if (!exists(user, relation, object)) {
            return;
        }
        rest.post().uri("/stores/{s}/write", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("deletes", Map.of("tuple_keys", List.of(new TupleKey(user, relation, object))),
                        "authorization_model_id", modelId))
                .retrieve().toBodilessEntity();
    }

    public boolean check(String user, String relation, String object) {
        CheckResponse response = rest.post().uri("/stores/{s}/check", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("tuple_key", new TupleKey(user, relation, object),
                        "authorization_model_id", modelId))
                .retrieve().body(CheckResponse.class);
        return response != null && response.allowed();
    }

    public List<String> listObjects(String type, String relation, String user) {
        ListObjectsResponse response = rest.post().uri("/stores/{s}/list-objects", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", type, "relation", relation, "user", user,
                        "authorization_model_id", modelId))
                .retrieve().body(ListObjectsResponse.class);
        return response == null || response.objects() == null ? List.of() : response.objects();
    }

    public List<TupleKey> readObject(String object) {
        ReadResponse response = rest.post().uri("/stores/{s}/read", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("tuple_key", Map.of("object", object)))
                .retrieve().body(ReadResponse.class);
        if (response == null || response.tuples() == null) {
            return List.of();
        }
        return response.tuples().stream().map(ReadTuple::key).toList();
    }
}
