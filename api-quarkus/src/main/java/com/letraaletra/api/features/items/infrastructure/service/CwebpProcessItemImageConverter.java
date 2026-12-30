package com.letraaletra.api.features.items.infrastructure.service;

import com.letraaletra.api.features.items.application.port.ItemImageConverter;
import com.letraaletra.api.features.items.domain.exception.ImageConversionException;
import com.letraaletra.api.features.items.domain.exception.ImageTooLargeException;
import com.letraaletra.api.features.items.domain.exception.InvalidItemException;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Conversao WebP via processo externo {@code cwebp} (libwebp), para a
 * variante Native (Fase 12): em imagem nativa o ImageIO exige a extensao
 * {@code quarkus-awt} e o driver do webp-imageio embarca uma {@code .so}
 * glibc incompativel com o binario musl-estatico. O processo roda ao lado
 * da API no mesmo container (stdin/stdout, sem arquivos temporarios).
 * O binario presente na imagem runtime e o {@code webpconv} minimo
 * (stb_image + libwebp estatica, ver {@code docker/phase12/webpconv.c}),
 * com a mesma CLI stdin/stdout de um {@code cwebp} simples. Leituras de
 * stdout/stderr sao concorrentes a escrita do stdin (pipe de 64KB
 * deadlockaria imagens grandes). As validacoes de dominio (tamanho 5MB,
 * tipo {@code image/*}) ficam no roteador — aqui so decode+encode;
 * qualquer falha do processo vira {@link ImageConversionException}
 * (mesmo erro observavel da variante JVM).
 */
@ExternalItemImageConverter
@ApplicationScoped
public class CwebpProcessItemImageConverter implements ItemImageConverter {

    /** Qualidade lossy; equivalente aos defaults do ImageWriter webp atual. */
    static final int QUALITY = 75;

    private static final int OUTPUT_LIMIT = 5_000_000;

    @ConfigProperty(name = "app.items.webp.cwebp-path", defaultValue = "/usr/local/bin/cwebp")
    String cwebpPath;

    @ConfigProperty(name = "app.items.webp.timeout-seconds", defaultValue = "15")
    long timeoutSeconds;

    /** Ponto de montagem p/ testes (construcao manual sem CDI). */
    public CwebpProcessItemImageConverter(String cwebpPath, long timeoutSeconds) {
        this.cwebpPath = cwebpPath;
        this.timeoutSeconds = timeoutSeconds;
    }

    CwebpProcessItemImageConverter() {
    }

    @Override
    public byte[] convertToWebp(byte[] content, String contentType) {
        // Guarda defensiva espelhando o ImageIO (via roteador ja validado).
        if (content == null) {
            throw new ImageTooLargeException();
        }
        if (content.length == 0) {
            throw new InvalidItemException();
        }

        Process process;
        try {
            process = new ProcessBuilder(
                    cwebpPath,
                    "-q", Integer.toString(QUALITY))
                    .redirectErrorStream(false)
                    .start();
        } catch (IOException | SecurityException e) {
            throw new ImageConversionException();
        }

        // stdout/stderr em threads: pipes sao buffers limitados (~64KB);
        // escrever 5MB no stdin antes de ler deadlockaria a conversao.
        BoundedReader stdout = new BoundedReader(process.getInputStream(), OUTPUT_LIMIT);
        BoundedReader stderr = new BoundedReader(process.getErrorStream(), 64 * 1024);
        Thread outThread = startDaemon(stdout);
        Thread errThread = startDaemon(stderr);

        try (OutputStream stdin = process.getOutputStream()) {
            stdin.write(content);
            stdin.flush();
        } catch (IOException e) {
            process.destroyForcibly();
            throw new ImageConversionException();
        }

        boolean finished;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new ImageConversionException();
        }
        if (!finished) {
            process.destroyForcibly();
            throw new ImageConversionException();
        }

        joinQuietly(outThread);
        joinQuietly(errThread);

        byte[] output = stdout.data();
        if (process.exitValue() != 0 || output == null || output.length == 0) {
            throw new ImageConversionException();
        }

        return output;
    }

    private static Thread startDaemon(BoundedReader reader) {
        Thread thread = new Thread(reader, "cwebp-io");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void joinQuietly(Thread thread) {
        try {
            thread.join(Duration.ofSeconds(2).toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Le tudo (limitado) de um stream do processo; {@code null} se estourou o limite. */
    private static final class BoundedReader implements Runnable {

        private final InputStream in;
        private final int limit;
        private byte[] data;

        BoundedReader(InputStream in, int limit) {
            this.in = in;
            this.limit = limit;
        }

        @Override
        public void run() {
            try (in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    if (out.size() > limit) {
                        return;
                    }
                }
                data = out.toByteArray();
            } catch (IOException ignored) {
                data = null;
            }
        }

        byte[] data() {
            return data;
        }
    }

    /** Timeout efetivo da conversao (exposto p/ testes). */
    public Duration timeout() {
        return Duration.ofSeconds(timeoutSeconds);
    }
}
