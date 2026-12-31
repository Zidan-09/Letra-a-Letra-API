package com.letraaletra.api.shared.infrastructure.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * ObjectMapper dedicado aos snapshots de cache (REDIS_CACHE_PLAN.md §6.8).
 *
 * <p>Isolado do mapper HTTP/WS: qualquer falha de (de)serializacao e
 * convertida em {@link CacheUnavailableException} para o adapter tratar
 * como miss (payload corrompido/schema velho = miss + eviccao, §8).</p>
 */
public final class CacheJson {

    private static final ObjectMapper MAPPER = create();

    private CacheJson() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new CacheUnavailableException("Falha ao serializar snapshot de cache", ex);
        }
    }

    public static <T> T read(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new CacheUnavailableException("Falha ao desserializar snapshot de cache", ex);
        }
    }

    public static String sortKey(com.letraaletra.api.shared.domain.pagination.SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (com.letraaletra.api.shared.domain.pagination.SortSpec.Order order : sort.getOrders()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(order.getProperty()).append(':').append(order.getDirection().name());
        }
        return sb.toString();
    }

    private static ObjectMapper create() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }
}
