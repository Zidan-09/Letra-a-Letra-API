# api-quarkus — Esqueleto Quarkus (Fase 3)

Módulo Quarkus (3.20.3 LTS, Jackson 2 — decisão P8) que consome o
`lal-core` (Opção B, Fase 2). Hoje é apenas o esqueleto: sobe, responde
`/actuator/health` byte-idêntico à Fase 0 e reproduz os envelopes de erro
do `GlobalExceptionHandler` (21 handlers Spring → `ExceptionMapper` JAX-RS).

## Estrutura

```
src/main/java/com/letraaletra/api/
├── shared/infrastructure/
│   ├── listener/ShutdownListener.java          (@Observes ShutdownEvent)
│   └── presentation/
│       ├── HealthResource.java                  (/actuator/health byte-idêntico)
│       ├── ErrorProbeResource.java              (sondas p/ testes — remover na Fase 6+)
│       └── dto/
│           ├── response/{ErrorResponse,ServerMessages}.java
│           └── handlers/
│               ├── DomainExceptionHttpMapper.java
│               ├── GlobalExceptionMappers.java (21 handlers → mappers)
│               ├── BodyReadExceptionMappers.java  (@ServerExceptionMapper)
│               └── JsonBodyValidationFilter.java  (corpo inválido → INVALID_INPUT)
└── src/main/resources/
    ├── application.properties        (MicroProfile Config; %dev/%test/%prod)
    └── META-INF/resources/ui/        (static/ui servido pelo Quarkus)
```

## Decisões e pendências registradas

- **P8 resolvida**: Quarkus 3.20.3 (LTS) + `quarkus-rest-jackson` (Jackson 2).
- Health: `HealthResource` fixo byte-idêntico; `quarkus-smallrye-health`
  entra na Fase 4 com `quarkus.smallrye-health.root-path=/actuator/health`.
- Erro de JSON malformado: o RESTEasy Reactive embrulha a falha do Jackson
  em `WebApplicationException(cause,400)` (causa conservada). O
  `JsonBodyValidationFilter` valida a sintaxe no stream e o
  `WebApplicationMapper` reconhece a causa Jackson → `INVALID_INPUT`.
  O mapper embutido `BuiltinMismatchedInputExceptionMapper` é removido
  via `quarkus.class-loading.removed-resources`.
- Logging: console no padrão da Fase 0; arquivo `logs/admin/latest.log`
  com rotação por data (90 backups, sufixo `.yyyy-MM-dd`). O sifting de
  jogo por MDC (`gameLogPath`) e o `WebSocketAppender` são handlers
  customizados — Fase 8.
- `spring.config.import=.env` não existe no Quarkus: usar `env_file` do
  Docker ou `smallrye-config-source-dotenv` (Fase 12).

## Validar

```
mvnw.cmd -f api-quarkus/pom.xml clean test   (8 testes de contrato de erro)
mvnw.cmd clean package                        (reactor completo)
```
