package com.letraaletra.api.features.admin.infrastructure.logging;

import com.letraaletra.api.features.admin.application.port.AdminNotifier;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.annotations.RegisterForReflection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.jboss.logmanager.Logger;

import java.lang.reflect.Field;
import java.util.logging.Handler;
import java.util.logging.Level;

/**
 * Port Quarkus (Fase 8) do {@code LogbackInitializer} Spring: anexa os
 * handlers de {@link AuditLogHandlers} às categorias {@code AUDIT_ADMIN}
 * (arquivo + websocket) e {@code AUDIT_GAME} (sifting) no startup.
 * Equivalentemente, {@code LogbackInitializer} injeta o
 * {@link AdminNotifier} no handler de websocket (o Spring usava um
 * setter estatico no appender).
 *
 * <p>O logger e obtido atraves do SLF4J ({@link Slf4jAuditService} usa
 * {@code LoggerFactory.getLogger}): {@code LogContext.getLogContext()}
 * resolve um contexto diferente do cache usado pelo adapter SLF4J apos o
 * bootstrap do Quarkus trocar o contexto raiz — handlers anexados ali
 * nunca recebem os registros de auditoria (verificado contra o JAR
 * empacotado: {@code sameInstance=false}). Nos {@code @QuarkusTest} os
 * dois caminhos coincidem, o que mascarava o defeito.
 *
 * <p>Diagnostico (JAR empacotado, Fase 8): duas causas separadas faziam os
 * registros nao chegarem aos handlers fora dos {@code @QuarkusTest} —
 * (1) {@code LogContext.getLogContext()} resolvia outra instancia que a do
 * adapter SLF4J (corrigido obtendo o logger via SLF4J);
 * (2) o {@code headers-end} do {@code SecurityFilters} lia o principal do
 * ThreadLocal antes de o worker de autenticacao gravar, roteando tudo para
 * {@code AUDIT_GAME} como anonymous (corrigido lendo do RoutingContext).
 */
@ApplicationScoped
@RegisterForReflection(classNames = "org.slf4j.impl.Slf4jLogger", fields = true)
public class LogbackInitializer {

    @Inject
    AdminNotifier notifier;

    void onStart(@Observes StartupEvent event) {
        Logger adminLogger = auditLogger("AUDIT_ADMIN");
        adminLogger.setUseParentHandlers(false);
        adminLogger.setLevel(Level.INFO);
        appendIfAbsent(adminLogger, new AuditLogHandlers.AuditAdminFileHandler());
        AuditLogHandlers.WebSocketLogHandler wsHandler = new AuditLogHandlers.WebSocketLogHandler();
        wsHandler.setNotifier(notifier);
        appendIfAbsent(adminLogger, wsHandler);

        Logger gameLogger = auditLogger("AUDIT_GAME");
        gameLogger.setUseParentHandlers(false);
        gameLogger.setLevel(Level.INFO);
        appendIfAbsent(gameLogger, new AuditLogHandlers.AuditGameSiftingHandler());
    }

    /**
     * Logger JBoss LogManager subjacente ao SLF4J de auditoria: exatamente
     * a instancia que recebe os registros de {@link Slf4jAuditService}.
     */
    private static Logger auditLogger(String name) {
        org.slf4j.Logger slf4j = org.slf4j.LoggerFactory.getLogger(name);
        for (Class<?> type = slf4j.getClass(); type != null; type = type.getSuperclass()) {
            Field field = findField(type, "logger");
            if (field != null) {
                field.setAccessible(true);
                try {
                    return (Logger) field.get(slf4j);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("Nao foi possivel acessar o logger de auditoria " + name, e);
                }
            }
        }
        throw new IllegalStateException("Adapter SLF4J sem campo 'logger' para " + name + ": " + slf4j.getClass().getName());
    }

    private static Field findField(Class<?> type, String fieldName) {
        try {
            return type.getDeclaredField(fieldName);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static void appendIfAbsent(Logger logger, Handler handler) {
        for (Handler existing : logger.getHandlers()) {
            if (existing.getClass() == handler.getClass()) {
                return;
            }
        }
        logger.addHandler(handler);
    }
}
