package com.letraaletra.api.features.items;

import com.letraaletra.api.features.items.application.port.ItemImageConverter;
import com.letraaletra.api.features.items.domain.exception.ImageConversionException;
import com.letraaletra.api.features.items.domain.exception.ImageTooLargeException;
import com.letraaletra.api.features.items.domain.exception.InvalidImageTypeException;
import com.letraaletra.api.features.items.domain.exception.InvalidItemException;
import com.letraaletra.api.features.items.infrastructure.service.CwebpProcessItemImageConverter;
import com.letraaletra.api.features.items.infrastructure.service.ItemImageConverterRouter;
import com.letraaletra.api.features.items.infrastructure.service.WebpItemImageConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fase 12 (variante mista): sem {@code cwebp} presente o roteador cai para
 * o ImageIO (comportamento atual em JVM); conteudo invalido ou processo
 * ausente viram {@link ImageConversionException}. O caminho com processo
 * real e validado no E2E dentro do container Native (audita/user).
 */
class CwebpProcessItemImageConverterTest {

    private CwebpProcessItemImageConverter external;
    private WebpItemImageConverter imageIo;
    private ItemImageConverterRouter router;

    @BeforeEach
    void setUp() {
        external = new CwebpProcessItemImageConverter("/nonexistent/cwebp", 15);
        imageIo = new WebpItemImageConverter();
        router = new ItemImageConverterRouter(external, imageIo, "/nonexistent/cwebp");
    }

    @Test
    @DisplayName("sem cwebp presente o roteador usa o ImageIO e converte PNG 1x1 p/ WebP")
    void routerFallsBackToImageIoWhenBinaryMissing() throws Exception {
        assertSame(imageIo, router.delegate());

        byte[] webp = router.convertToWebp(png1x1(), "image/png");

        assertTrue(webp.length > 4);
        assertEquals("RIFF", new String(webp, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals("WEBP", new String(webp, 8, 4, java.nio.charset.StandardCharsets.US_ASCII));
    }

    @Test
    @DisplayName("com executavel presente o roteador delega ao conversor externo")
    void routerUsesExternalWhenBinaryExecutable() throws Exception {
        Path fake = Files.createTempFile("cwebp-fake", ".bin");
        fake.toFile().setExecutable(true);
        try {
            ItemImageConverterRouter withBinary = new ItemImageConverterRouter(external, imageIo, fake.toString());
            assertSame(external, withBinary.delegate());
        } finally {
            Files.deleteIfExists(fake);
        }
    }

    @Test
    @DisplayName("processo ausente no conversor externo vira ImageConversionException")
    void externalMissingProcessThrowsImageConversion() {
        assertThrows(ImageConversionException.class,
                () -> external.convertToWebp(png1x1Unchecked(), "image/png"));
    }

    @Test
    @DisplayName("validacoes de dominio do roteador: tamanho e tipo")
    void routerValidatesBeforeDelegating() {
        assertThrows(ImageTooLargeException.class,
                () -> router.convertToWebp(new byte[5_000_001], "image/png"));
        assertThrows(InvalidImageTypeException.class,
                () -> router.convertToWebp(png1x1Unchecked(), "text/plain"));
        assertThrows(InvalidImageTypeException.class,
                () -> router.convertToWebp(png1x1Unchecked(), null));
    }

    @Test
    @DisplayName("nulo vira ImageTooLarge e vazio+tipo valido vira InvalidItem (ordem JVM)")
    void nullAndEmptyFollowJvmOrder() {
        assertThrows(ImageTooLargeException.class,
                () -> router.convertToWebp(null, "image/png"));
        assertThrows(InvalidItemException.class,
                () -> router.convertToWebp(new byte[0], "image/png"));
        // tipo invalido vence o vazio (mesma ordem do ImageIO)
        assertThrows(InvalidImageTypeException.class,
                () -> router.convertToWebp(new byte[0], "text/plain"));
    }

    private byte[] png1x1() throws Exception {
        BufferedImage img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, 0x336699);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(img, "png", out)) {
            throw new IllegalStateException("no png writer");
        }
        return out.toByteArray();
    }

    private byte[] png1x1Unchecked() {
        try {
            return png1x1();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
