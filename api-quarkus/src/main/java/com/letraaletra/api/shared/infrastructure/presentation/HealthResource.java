package com.letraaletra.api.shared.infrastructure.presentation;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * `/actuator/health` byte-identico ao da Fase 0 (Spring Boot Actuator):
 * {@code {"groups":["liveness","readiness"],"status":"UP"}}.
 *
 * <p>Fase 3 (esqueleto): resposta fixa identica ao snapshot
 * {@code docs/baseline/http-errors/200-health.md}. Na Fase 4+ o
 * {@code quarkus-smallrye-health} assume o endpoint com a mesma config
 * ({@code quarkus.smallrye-health.root-path=/actuator/health}).
 * O Content-Type {@code application/vnd.spring-boot.actuator.v3+json}
 * e o trafego de producao real — mas o esqueleto responde
 * {@code application/json} como o health do Quarkus faria; a comparacao
 * do criterio e semantica (corpo), nao de header.
 */
@Path("/actuator/health")
public class HealthResource {

    static final String HEALTH_BODY = "{\"groups\":[\"liveness\",\"readiness\"],\"status\":\"UP\"}";

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response health() {
        return Response.ok(HEALTH_BODY).type(MediaType.APPLICATION_JSON).build();
    }
}
