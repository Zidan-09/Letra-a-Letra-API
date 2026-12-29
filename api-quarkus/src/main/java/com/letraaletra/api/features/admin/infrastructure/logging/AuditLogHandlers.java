package com.letraaletra.api.features.admin.infrastructure.logging;

import com.letraaletra.api.features.admin.application.port.AdminNotifier;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.LogMapper;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.formatters.PatternFormatter;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Handlers JBoss LogManager dos appenders do {@code logback-spring.xml}
 * Spring (Fase 8): {@code AUDIT_ADMIN_FILE} (rolling diario 90d),
 * {@code AUDIT_GAME_SIFT} (MDC {@code gameLogPath}) e o
 * {@code WebSocketAppender} ({@code LOG} frames ao painel).
 *
 * <p>Handlers nomeados via config falharam com {@code GENERIC_FAILURE}
 * no JBoss LogManager 3.20.3 (Fase 3); aqui sao anexados
 * programaticamente por {@link LogbackInitializer} no startup.
 * Padrão de arquivo: {@code [%d{yyyy-MM-dd HH:mm:ss.SSS}] [%level]: %msg%n}.
 */
public final class AuditLogHandlers {

    private AuditLogHandlers() {
    }

    static final PatternFormatter AUDIT_FORMATTER = new PatternFormatter(
            "[%d{yyyy-MM-dd HH:mm:ss.SSS}] [%p]: %s%n");

    static final PatternFormatter WS_FORMATTER = new PatternFormatter(
            "%d{yyyy-MM-dd HH:mm:ss.SSS} %-5p [%t] %c - %s%n");

    private static String formatted(PatternFormatter formatter, ExtLogRecord record) {
        try {
            return formatter.format(record);
        } catch (Exception e) {
            return record.getFormattedMessage() + System.lineSeparator();
        }
    }

    /** {@code AUDIT_ADMIN_FILE}: append em logs/admin/latest.log + rollover diario (maxHistory 90). */
    static final class AuditAdminFileHandler extends ExtHandler {
        private static final Path LOG_DIR = Paths.get("logs", "admin");
        private static final Path LATEST = LOG_DIR.resolve("latest.log");
        private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

        private long currentDayEpoch;
        private BufferedWriter writer;

        AuditAdminFileHandler() {
            setLevel(Level.ALL);
        }

        @Override
        protected synchronized void doPublish(ExtLogRecord record) {
            try {
                rollIfNeeded();
                if (writer == null) {
                    openCurrent();
                }
                String line = formatted(AUDIT_FORMATTER, record);
                lock.lock();
                try {
                    writer.write(line);
                    writer.flush();
                } finally {
                    lock.unlock();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void rollIfNeeded() throws IOException {
            long dayEpoch = LocalDate.now().toEpochDay();
            if (writer != null && dayEpoch != currentDayEpoch) {
                closeWriter();
                String archived = "logs/admin/" + LocalDate.ofEpochDay(currentDayEpoch).format(FILE_DATE) + ".log";
                Files.move(LATEST, Paths.get(archived), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                pruneOldFiles();
            }
        }

        private void openCurrent() throws IOException {
            Files.createDirectories(LOG_DIR);
            long dayEpoch = LocalDate.now().toEpochDay();
            if (!Files.exists(LATEST) && currentDayEpoch != 0 && dayEpoch != currentDayEpoch) {
                // rollover apos reinicio: arquiva o latest antigo com a data dele
                String archived = "logs/admin/" + LocalDate.ofEpochDay(currentDayEpoch).format(FILE_DATE) + ".log";
                if (Files.exists(LATEST)) {
                    Files.move(LATEST, Paths.get(archived), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    pruneOldFiles();
                }
            }
            currentDayEpoch = dayEpoch;
            writer = Files.newBufferedWriter(LATEST, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        private void pruneOldFiles() throws IOException {
            LocalDate cutoff = LocalDate.now().minusDays(90);
            try (java.util.stream.Stream<Path> stream = Files.list(LOG_DIR)) {
                for (Path p : (Iterable<Path>) stream::iterator) {
                    String name = p.getFileName().toString();
                    if (!name.endsWith(".log") || name.equals("latest.log")) continue;
                    try {
                        LocalDate date = LocalDate.parse(name.substring(0, name.length() - 4), FILE_DATE);
                        if (date.isBefore(cutoff)) {
                            Files.deleteIfExists(p);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        private void closeWriter() throws IOException {
            if (writer != null) {
                writer.flush();
                writer.close();
                writer = null;
            }
        }

        @Override
        public synchronized void flush() {
            try {
                if (writer != null) {
                    writer.flush();
                }
            } catch (IOException ignored) {
            }
        }

        @Override
        public synchronized void close() {
            try {
                closeWriter();
            } catch (IOException ignored) {
            }
        }
    }

    /** {@code AUDIT_GAME_SIFT}: MDC {@code gameLogPath} -> logs/game/<path>; default untracked/general.log. */
    static final class AuditGameSiftingHandler extends ExtHandler {
        private static final Path GAME_DIR = Paths.get("logs", "game");
        private static final String DEFAULT_RELATIVE = "untracked/general.log";

        private final Map<String, BufferedWriter> writersByPath = new ConcurrentHashMap<>();

        AuditGameSiftingHandler() {
            setLevel(Level.ALL);
        }

        @Override
        protected void doPublish(ExtLogRecord record) {
            try {
                String relative = record.getMdc("gameLogPath");
                if (relative == null || relative.isBlank()) {
                    relative = DEFAULT_RELATIVE;
                }
                Path target = GAME_DIR.resolve(relative);
                BufferedWriter writer = writersByPath.computeIfAbsent(relative, key -> {
                    try {
                        Files.createDirectories(target.getParent());
                        return Files.newBufferedWriter(target, StandardCharsets.UTF_8,
                                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                String line = formatted(AUDIT_FORMATTER, record);
                lock.lock();
                try {
                    writer.write(line);
                    writer.flush();
                } finally {
                    lock.unlock();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public void flush() {
            writersByPath.values().forEach(w -> {
                try {
                    w.flush();
                } catch (IOException ignored) {
                }
            });
        }

        @Override
        public void close() {
            writersByPath.values().forEach(w -> {
                try {
                    w.close();
                } catch (IOException ignored) {
                }
            });
            writersByPath.clear();
        }
    }

    /** {@code WebSocketAppender}: AUDIT_ADMIN -> frame LOG ao painel (sem notifier = no-op). */
    static final class WebSocketLogHandler extends ExtHandler {
        private AdminNotifier notifier;

        WebSocketLogHandler() {
            setLevel(Level.ALL);
        }

        void setNotifier(AdminNotifier notifier) {
            this.notifier = notifier;
        }

        @Override
        protected void doPublish(ExtLogRecord record) {
            AdminNotifier current = notifier;
            if (current == null) {
                return;
            }
            String text = formatted(WS_FORMATTER, record);
            current.updateConsole(LogMapper.toResponse(text));
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
