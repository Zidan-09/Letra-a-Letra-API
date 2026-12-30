package com.letraaletra.api.features.items.infrastructure.service;

import com.letraaletra.api.features.items.application.port.ItemImageConverter;
import com.letraaletra.api.features.items.domain.exception.ImageTooLargeException;
import com.letraaletra.api.features.items.domain.exception.InvalidImageTypeException;
import com.letraaletra.api.features.items.domain.exception.InvalidItemException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.File;

/**
 * Seleciona o {@link ItemImageConverter} em runtime: se o binario
 * {@code cwebp} configurado existe e e executavel, usa o processo externo
 * (variante Native, Fase 12); caso contrario, o conversor ImageIO (JVM).
 * {@code @IfBuildProfile} nao serve aqui: e build-time e nao enxerga o
 * profile/execucao — os beans reais usam qualifiers proprios, deixando
 * este como unico {@code @Default}. As validacoes de dominio (nulo/5MB,
 * tipo {@code image/*}, vazio) rodam antes da delegacao, na mesma ordem do
 * conversor ImageIO, garantindo o mesmo contrato nos dois caminhos.
 */
@ApplicationScoped
public class ItemImageConverterRouter implements ItemImageConverter {

    @Inject
    @ExternalItemImageConverter
    ItemImageConverter external;

    @Inject
    @ImageIoItemImageConverter
    ItemImageConverter imageIo;

    @ConfigProperty(name = "app.items.webp.cwebp-path", defaultValue = "/usr/local/bin/cwebp")
    String cwebpPath;

    /** Ponto de montagem p/ testes (construcao manual sem CDI). */
    public ItemImageConverterRouter(ItemImageConverter external, ItemImageConverter imageIo, String cwebpPath) {
        this.external = external;
        this.imageIo = imageIo;
        this.cwebpPath = cwebpPath;
    }

    ItemImageConverterRouter() {
    }

    @Override
    public byte[] convertToWebp(byte[] content, String contentType) {
        // Mesma ordem do conversor ImageIO (JVM): nulo/oversize antes do tipo;
        // vazio && tipo valido vira InvalidItem (ImageIO.read == null).
        if (content == null || content.length > 5_000_000) {
            throw new ImageTooLargeException();
        }
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new InvalidImageTypeException();
        }
        if (content.length == 0) {
            throw new InvalidItemException();
        }

        return delegate().convertToWebp(content, contentType);
    }

    public ItemImageConverter delegate() {
        File binary = new File(cwebpPath);
        return binary.isFile() && binary.canExecute() ? external : imageIo;
    }
}
