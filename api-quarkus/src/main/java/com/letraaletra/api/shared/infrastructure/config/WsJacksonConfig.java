package com.letraaletra.api.shared.infrastructure.config;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.CreateGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.JoinGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.LeftGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.StartGameWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.ExitMatchmakingGameWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.JoinMatchmakingGameWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.MatchReadyWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.BanParticipantWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.KickParticipantWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.SwapPositionWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.UnbanParticipantWsRequest;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.DiscardPowerWsRequest;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.PlayerActionWsRequest;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request.ExitRankingGameWsRequest;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request.JoinRankingGameWsRequest;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.ErrorWsResponse;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Named;

import java.util.List;

/**
 * Registra os subtypes polimorficos do WsRequest/WsResponse no mapper do
 * Quarkus ({\"type\"}/{\"event\"}). Equivalente ao JacksonConfig Spring,
 * que derivava os subtypes dos handlers; aqui a lista e explicita (mesmos
 * 14 tipos dos handlers) + ErrorWsResponse.
 */
@ApplicationScoped
public class WsJacksonConfig {

    @Produces
    @Named("wsObjectMapper")
    @ApplicationScoped
    public ObjectMapper wsObjectMapper() {
        // Nao injetar o ObjectMapper default aqui: o parametro resolve para
        // este proprio produtor (ciclo -> StackOverflow). Novo mapper com
        // os modulos do classpath replica o default do Quarkus.
        // Fase 12 (Native): em JVM o findAndRegisterModules descobre o
        // JavaTimeModule via ServiceLoader; em imagem nativa o ServiceLoader
        // nao enxerga modulos nao registrados e Instant/LocalDateTime dos
        // payloads WS falham ("Java 8 date/time type not supported").
        // Registro explicito — em JVM e redundante, mas inofensivo.
        ObjectMapper baseMapper = new ObjectMapper().findAndRegisterModules().registerModule(new JavaTimeModule());
        // Lista explicita (nao injetar List<RoomRequestHandler<?>> @Any aqui:
        // parametro de metodo produtor nao resolve a colecao no ArC 3.20.3,
        // chegando null e quebrando a serializacao REST e WS).
        NamedType[] subtypes = KNOWN_REQUEST_TYPES.stream()
                .map(type -> {
                    JsonTypeName typeName = type.getAnnotation(JsonTypeName.class);
                    if (typeName == null) {
                        throw new IllegalStateException("WsRequest sem @JsonTypeName: " + type.getName());
                    }
                    return new NamedType(type, typeName.value());
                })
                .toArray(NamedType[]::new);

        ObjectMapper mapper = baseMapper.copy();
        // Protocolo WS usa ISO-8601 para Instant (preparationDeadline, startAt,
        // turnEndsAt) — mesmo formato do Spring; sem isto o Jackson emite epoch.
        mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        mapper.registerSubtypes(subtypes);
        mapper.registerSubtypes(new NamedType(ErrorWsResponse.class, "ERROR"));
        return mapper;
    }

    // Referencia explicita dos 14 tipos (documentacao / substituicao futura)
    @SuppressWarnings("unused")
    private static final List<Class<?>> KNOWN_REQUEST_TYPES = List.of(
            CreateGameWsRequest.class,
            JoinGameWsRequest.class,
            LeftGameWsRequest.class,
            StartGameWsRequest.class,
            BanParticipantWsRequest.class,
            KickParticipantWsRequest.class,
            SwapPositionWsRequest.class,
            UnbanParticipantWsRequest.class,
            PlayerActionWsRequest.class,
            DiscardPowerWsRequest.class,
            JoinMatchmakingGameWsRequest.class,
            ExitMatchmakingGameWsRequest.class,
            MatchReadyWsRequest.class,
            JoinRankingGameWsRequest.class,
            ExitRankingGameWsRequest.class
    );
}
