package com.letraaletra.api.features.items.infrastructure.service;

import com.letraaletra.api.features.items.application.port.ItemImageConverter;
import com.letraaletra.api.features.items.domain.exception.ImageConversionException;
import com.letraaletra.api.features.items.domain.exception.ImageTooLargeException;
import com.letraaletra.api.features.items.domain.exception.InvalidImageTypeException;
import com.letraaletra.api.features.items.domain.exception.InvalidItemException;
import com.letraaletra.api.shared.domain.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * Port Quarkus do {@code WebpItemImageConverter} Spring: conversao para WebP
 * via ImageIO (mesmos limites e excecoes de dominio). Variante JVM atras de
 * {@link ItemImageConverterRouter}; em Native (sem quarkus-awt) o roteador
 * delega ao processo externo {@code cwebp} quando o binario esta presente.
 */
@ImageIoItemImageConverter
@ApplicationScoped
public class WebpItemImageConverter implements ItemImageConverter {
    @Override
    public byte[] convertToWebp(byte[] content, String contentType) {
        if (content == null || content.length > 5_000_000) {
            throw new ImageTooLargeException();
        }

        if (contentType == null || !contentType.startsWith("image/")) {
            throw new InvalidImageTypeException();
        }

        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(content));

            if (original == null) {
                throw new InvalidItemException();
            }

            try (ByteArrayOutputStream output = new ByteArrayOutputStream();
                 ImageOutputStream ios = ImageIO.createImageOutputStream(output)) {
                ImageWriter writer;

                try {
                    writer = ImageIO.getImageWritersByMIMEType("image/webp").next();
                } catch (Exception e) {
                    throw new IllegalStateException("No WebP ImageWriter is available.");
                }

                writer.setOutput(ios);
                writer.write(original);

                writer.dispose();
                ios.flush();

                return output.toByteArray();
            }
        } catch (Exception e) {
            if (e instanceof DomainException domainException) {
                throw domainException;
            }

            throw new ImageConversionException();
        }
    }
}
