package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;
import com.letraaletra.api.features.admin.application.port.ApiInfoProvider;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Informacoes estaticas da instancia (nome/versao da API, ambiente,
 * framework, runtime e banco) para {@code GET /admin/info}.
 *
 * <p>Nao duplica a telemetria dinamica (CPU/memoria/disco/usuarios/salas)
 * ja publicada a cada segundo no WebSocket {@code /ws/admin}: tudo aqui
 * muda apenas com reinicializacao/redeploy. A versao do banco e lida uma
 * unica vez via {@link DatabaseMetaData} (primeira requisicao) e cacheada;
 * se indisponivel, {@code null} (fail-soft, nunca derruba o endpoint).
 */
@ApplicationScoped
public class ApiInfoProviderImpl implements ApiInfoProvider {

    private static final Logger LOG = Logger.getLogger(ApiInfoProviderImpl.class);

    private final String applicationName;
    private final String apiVersion;
    private final String quarkusVersion;
    private final String environment;
    private final String databaseEngine;
    private final String operatingSystem;
    private final RuntimeMXBean runtime;
    private final Supplier<String> databaseVersionSupplier;
    private final AtomicReference<String> databaseVersion = new AtomicReference<>();

    @Inject
    public ApiInfoProviderImpl(
            @ConfigProperty(name = "quarkus.application.name", defaultValue = "api") String applicationName,
            @ConfigProperty(name = "quarkus.profile", defaultValue = "prod") String environment,
            @ConfigProperty(name = "quarkus.datasource.db-kind", defaultValue = "postgresql") String databaseEngine,
            DataSource dataSource
    ) {
        this(
                applicationName,
                firstNonBlank(buildProperty("app.api.version")),
                firstNonBlank(buildProperty("app.framework.version")),
                environment,
                databaseEngine,
                System.getProperty("os.name", "unknown"),
                ManagementFactory.getRuntimeMXBean(),
                () -> databaseProductVersion(dataSource));
    }

    ApiInfoProviderImpl(
            String applicationName,
            String apiVersion,
            String quarkusVersion,
            String environment,
            String databaseEngine,
            String operatingSystem,
            RuntimeMXBean runtime,
            Supplier<String> databaseVersionSupplier
    ) {
        this.applicationName = applicationName;
        this.apiVersion = apiVersion;
        this.quarkusVersion = quarkusVersion;
        this.environment = environment;
        this.databaseEngine = databaseEngine;
        this.operatingSystem = operatingSystem;
        this.runtime = runtime;
        this.databaseVersionSupplier = databaseVersionSupplier;
    }

    @Override
    public GetApiInfoOutput handle() {
        return new GetApiInfoOutput(
                applicationName,
                apiVersion,
                environment,
                "Quarkus",
                quarkusVersion,
                Runtime.version().toString(),
                databaseEngine,
                databaseVersion(),
                Instant.ofEpochMilli(runtime.getStartTime()),
                runtime.getUptime() / 1000,
                operatingSystem
        );
    }

    private String databaseVersion() {
        String cached = databaseVersion.get();
        if (cached != null) {
            return cached;
        }
        String resolved = resolveDatabaseVersion();
        if (resolved != null) {
            databaseVersion.compareAndSet(null, resolved);
        }
        return resolved;
    }

    private String resolveDatabaseVersion() {
        try {
            return databaseVersionSupplier.get();
        } catch (Exception ex) {
            LOG.debugf("Nao foi possivel obter a versao do banco: %s", ex.getMessage());
            return null;
        }
    }

    /**
     * Le a versao embutida em build time pelo resource filtering do Maven
     * ({@code api-version.properties} = {@code ${project.version}} /
     * {@code ${quarkus.platform.version}}). Fonte unica, sem duplicar valor
     * em codigo; o recurso entra no binario Native via
     * {@code quarkus.native.resources.includes}. Indisponivel -> {@code null}.
     */
    private static String buildProperty(String key) {
        try (InputStream in = ApiInfoProviderImpl.class.getResourceAsStream("/api-version.properties")) {
            if (in == null) {
                return null;
            }
            Properties properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return properties.getProperty(key);
        } catch (Exception ex) {
            LOG.debugf("Nao foi possivel ler api-version.properties: %s", ex.getMessage());
            return null;
        }
    }

    private static String firstNonBlank(String embedded) {
        return embedded != null && !embedded.isBlank() ? embedded : "unknown";
    }

    private static String databaseProductVersion(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            return metaData != null ? metaData.getDatabaseProductVersion() : null;
        } catch (Exception ex) {
            LOG.debugf("Nao foi possivel obter a versao do banco: %s", ex.getMessage());
            return null;
        }
    }
}
