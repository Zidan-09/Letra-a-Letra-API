/* webpconv — conversor minimo stdin -> stdout p/ a variante mista Native
 * (Fase 12 adendo). Decode PNG/JPEG/GIF/BMP via stb_image.h (single-header,
 * dominio publico); encode WebP lossy q75 via libwebp estatica.
 * Uso: webpconv [-q QUALIDADE] < entrada > saida.webp
 * Exit: 0 ok; 1 erro de decode/encode (a API traduz p/ IMAGE_CONVERSION_FAILED).
 */
#define STB_IMAGE_IMPLEMENTATION
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "stb_image.h"
#include "webp/encode.h"

int main(int argc, char** argv) {
    float quality = 75.0f;
    for (int i = 1; i < argc; i++) {
        if (strcmp(argv[i], "-q") == 0 && i + 1 < argc) {
            quality = strtof(argv[++i], NULL);
        } else if (strcmp(argv[i], "-version") == 0 || strcmp(argv[i], "--version") == 0) {
            printf("webpconv 1.0 (libwebp, stb_image)\n");
            return 0;
        }
    }
    if (quality < 0.0f) quality = 0.0f;
    if (quality > 100.0f) quality = 100.0f;

    /* le tudo da entrada */
    size_t cap = 1 << 20, len = 0;
    unsigned char* in = malloc(cap);
    if (!in) return 1;
    for (;;) {
        if (len == cap) {
            cap *= 2;
            unsigned char* grown = realloc(in, cap);
            if (!grown) { free(in); return 1; }
            in = grown;
        }
        size_t n = fread(in + len, 1, cap - len, stdin);
        if (n == 0) break;
        len += n;
    }
    if (len == 0) { free(in); return 1; }

    int w = 0, h = 0, channels = 0;
    unsigned char* rgba = stbi_load_from_memory(in, (int)len, &w, &h, &channels, 4);
    free(in);
    if (!rgba || w <= 0 || h <= 0) {
        if (rgba) stbi_image_free(rgba);
        return 1;
    }

    uint8_t* out = NULL;
    size_t out_len = WebPEncodeRGBA(rgba, w, h, w * 4, quality, &out);
    stbi_image_free(rgba);
    if (out_len == 0 || !out) return 1;

    size_t written = fwrite(out, 1, out_len, stdout);
    WebPFree(out);
    return written == out_len ? 0 : 1;
}
