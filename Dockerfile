# Fase 13 — imagem de PRODUÇÃO (variante Native mista, decisão registrada no
# relatório da Fase 12 §9.1): binário Quarkus Native musl-static + processo
# externo webpconv p/ conversão de imagens (ImageIO não roda em Native).
#
# Build:
#   docker build -t letra-a-letra-api:2.0.0 .
#
# Os três estágios abaixo espelham os artefatos já validados localmente
# (docker/phase12/): o builder GraalVM+musl compila o binário nativo E o
# webpconv estático; o runtime é Alpine mínimo (ca-certificates p/ TLS
# google/R2), usuário não-root, logs em /app/logs (mesmos paths do Spring).
#
# ---------------------------------------------------------------------------
# Estágio 1 — builder musl (GraalVM CE 21.0.2 + toolchain musl)
# ---------------------------------------------------------------------------
FROM fedora:39 AS musl-builder

RUN dnf -y install gcc gcc-c++ musl-gcc musl-devel zlib-devel zlib-static freetype-devel maven git \
    && dnf clean all

RUN curl -fsSL -o /tmp/graalvm.tar.gz \
      https://github.com/graalvm/graalvm-ce-builds/releases/download/jdk-21.0.2/graalvm-community-jdk-21.0.2_linux-x64_bin.tar.gz \
 && mkdir -p /opt && tar -xzf /tmp/graalvm.tar.gz -C /opt && rm /tmp/graalvm.tar.gz \
 && ln -sfn /opt/graalvm-community-openjdk-21.0.2+13.1 /opt/graalvm-ce

# O GraalVM procura o compilador musl com o nome do triple; o Fedora so
# expoe musl-gcc — symlink bakeado (sem ele: "x86_64-linux-musl-gcc not found").
RUN ln -sf /usr/bin/musl-gcc /usr/local/bin/x86_64-linux-musl-gcc \
 && ln -sf /usr/bin/musl-gcc /usr/local/bin/musl-gcc

# zlib MUSL real: o -lz do native-image resolvia para o /usr/lib64/libz.a
# GLIBC (LFS: U lseek64@@GLIBC_2.2.5), contaminando o link musl com
# referencias @@GLIBC_* (fstat64@@GLIBC_2.33) inexistentes no musl.
# Compilamos o zlib 1.3.1 com musl-gcc e o colocamos no path de busca musl;
# LIBRARY_PATH garante que ele vença o glibc no -lz (sem ele: link falha).
RUN cd /tmp \
 && curl -fsSL -o zlib.tar.gz https://github.com/madler/zlib/releases/download/v1.3.1/zlib-1.3.1.tar.gz \
 && tar -xzf zlib.tar.gz && cd zlib-1.3.1 \
 && CC=x86_64-linux-musl-gcc ./configure --static \
 && make -j4 libz.a \
 && cp libz.a /usr/x86_64-linux-musl/lib64/libz.a \
 && mkdir -p /usr/x86_64-linux-musl/include && cp zlib.h zconf.h /usr/x86_64-linux-musl/include/ \
 && cd /tmp && rm -rf zlib-1.3.1 zlib.tar.gz

# Shim fstat64: o backend do GraalVM CE (compilado p/ glibc) emite a
# referencia fstat64 (LFS glibc) no runner.o mesmo com --libc=musl
# (relocacao na tabela JNI de UnixNativeDispatcher). O musl expoe apenas
# fstat, cuja struct stat x86_64 tem layout identico ao stat64 glibc (144B).
# Shim compilado com musl-gcc, injetado no link via -H:NativeLinkerOption.
RUN printf '#include <sys/stat.h>\nint fstat64(int fd, struct stat *buf) { return fstat(fd, buf); }\n' > /tmp/fstat64shim.c \
 && x86_64-linux-musl-gcc -c /tmp/fstat64shim.c -o /tmp/fstat64shim.o \
 && ar rcs /usr/x86_64-linux-musl/lib64/libfstat64shim.a /tmp/fstat64shim.o \
 && rm /tmp/fstat64shim.c /tmp/fstat64shim.o

# webpconv MUSL estatico (variante mista): o conversor WebP nao roda dentro
# do binario nativo (ImageIO exige quarkus-awt e o driver webp-imageio e .so
# glibc). O cwebp do autotools sai dinamico-musl (o libtool relinka sem
# -static: INTERP ld-musl) e com deps dinamicas ("Error relocating ...
# png_read_info: symbol not found"). Solucao robusta: main.c minimo
# (stdin -> decode PNG/JPEG via stb_image.h -> encode WebP lossy q75 via
# libwebp estatica). O binario final vai p/ a imagem runtime em
# /usr/local/bin/cwebp e e invocado via ProcessBuilder (stdin/stdout).
COPY docker/phase12/webpconv.c /tmp/webpconv.c
RUN cd /tmp \
 && curl -fsSL -o libwebp.tar.gz https://storage.googleapis.com/downloads.webmproject.org/releases/webp/libwebp-1.6.0.tar.gz \
 && tar -xzf libwebp.tar.gz && cd libwebp-1.6.0 \
 && CC=x86_64-linux-musl-gcc ./configure --disable-shared --enable-static --disable-gl --disable-sdl >/dev/null \
 && make -j4 >/dev/null \
 && curl -fsSL -o /tmp/stb_image.h https://raw.githubusercontent.com/nothings/stb/master/stb_image.h \
 && x86_64-linux-musl-gcc -static -O2 -I/tmp -I/tmp/libwebp-1.6.0/src \
    -o /usr/local/bin/cwebp /tmp/webpconv.c \
    src/.libs/libwebp.a sharpyuv/.libs/libsharpyuv.a \
    src/.libs/libwebp.a sharpyuv/.libs/libsharpyuv.a -lm \
 && cd /tmp && rm -rf libwebp-1.6.0 libwebp.tar.gz stb_image.h webpconv.c
RUN /usr/local/bin/cwebp -version && ! readelf -l /usr/local/bin/cwebp | grep -qi interp && ls -la /usr/local/bin/cwebp

ENV LIBRARY_PATH=/usr/x86_64-linux-musl/lib64:$LIBRARY_PATH
RUN x86_64-linux-musl-gcc -print-file-name=libz.a
ENV GRAALVM_HOME=/opt/graalvm-ce
ENV JAVA_HOME=/opt/graalvm-ce
ENV PATH=/opt/graalvm-ce/bin:$PATH
RUN native-image --version

# ---------------------------------------------------------------------------
# Estágio 2 — binário nativo Quarkus (build dentro do container, host-side)
# ---------------------------------------------------------------------------
FROM musl-builder AS native-builder

WORKDIR /src
COPY . .
# Mesmos flags validados em docker/phase12/run-native.sh: musl-static +
# inicialização runtime das classes que travavam a points-to analysis.
RUN mvn -pl lal-core,api-quarkus -am install -DskipTests \
      -Dquarkus.native.enabled=true \
      -Dquarkus.native.container-build=false \
      -Dquarkus.native.additional-build-args=--libc=musl,--static,--initialize-at-run-time=org.apache.http.impl.auth.NTLMEngineImpl,--initialize-at-run-time='org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder$SecureRandomHolder',--initialize-at-run-time=io.jsonwebtoken.impl.security.Randoms,-H:NativeLinkerOption=/usr/x86_64-linux-musl/lib64/libfstat64shim.a,-H:ReflectionConfigurationFiles=/src/docker/phase12/google-reflect-config.json \
      2>&1 | tail -5 \
 && ls -la api-quarkus/target/api-quarkus-2.3.4-runner

# ---------------------------------------------------------------------------
# Estágio 3 — runtime mínimo Alpine (binário 100% estático, sem loader)
# ---------------------------------------------------------------------------
FROM alpine:3.19

RUN apk add --no-cache ca-certificates busybox-extras \
 && addgroup -S appgroup && adduser -S appuser -G appgroup \
 && mkdir -p /app/logs/admin /app/logs/game
WORKDIR /app
COPY --from=native-builder /src/api-quarkus/target/api-quarkus-2.3.4-runner /app/api
# webpconv compilado no estágio 1 (libwebp estatica, sem INTERP).
COPY --from=musl-builder /usr/local/bin/cwebp /usr/local/bin/cwebp
RUN chown -R appuser:appgroup /app && chmod +x /app/api /usr/local/bin/cwebp \
 && /usr/local/bin/cwebp -version
USER appuser
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=20s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health >/dev/null 2>&1 || exit 1
ENTRYPOINT ["/app/api"]
