# Fase 12 — Avaliação de Quarkus Native (musl-static) × JVM Alpine

## 1. Objetivo e critério

Avaliar Quarkus Native **sem torná-lo requisito** da migração (plano §11.2 / Fase 12).
Critério de conclusão do plano: *E2E 100% verde no binário nativo Alpine **ou** registro
formal de inviabilidade com fallback para JVM aprovado*.

- **Veredito**: o binário musl-static é **funcionalmente viável** para todo o núcleo da
  API (HTTP, WS de jogo/admin, auth jjwt, filas, schedulers), mas **não** para a
  conversão de imagens WebP. Como o critério estrito ("100% E2E") não é atingido por
  causa dessa única feature, o desfecho formal é o **segundo ramo do critério**:
  registro de inviabilidade parcial + **fallback JVM (Fase 11, já aprovado)** como
  recomendação de produção. A imagem nativa fica disponível e testada para uma
  eventual variante "sem upload de imagem" — decisão final na Fase 13 (§12).
  **Adendo (§9)**: a variante **mista** (Native + `webpconv` externo) fecha o gate
  WebP e atinge **14/14** — recomendação revisada na §9.1.

## 2. Builder (por que não Mandrel)

O Mandrel oficial **não suporta** `--libc=musl`/`--static` (README oficial: features
excluídas). O binário musl-static exige **GraalVM Community 21.0.2** com toolchain musl
num host glibc. Builder customizado `lal-musl-builder:phase12` (2,56 GB):

- Fedora 39 + `gcc gcc-c++ musl-gcc musl-devel zlib-devel freetype-devel maven git`
- GraalVM CE 21.0.2 (`graalvm-community-jdk-21.0.2_linux-x64_bin.tar.gz`, já inclui
  `native-image`) em `/opt/graalvm-ce`
- **zlib 1.3.1 compilado com musl** em `/usr/x86_64-linux-musl/lib64/libz.a` + `LIBRARY_PATH`
  priorizado (o `-lz` glibc contaminava o link com símbolos `*64@@GLIBC_*`)
- **shim `fstat64`** (`libfstat64shim.a`, injetado via `-H:NativeLinkerOption=`): o backend
  do GraalVM CE emite referência a `fstat64` mesmo com `--libc=musl`
- symlink `x86_64-linux-musl-gcc` (nome exato que o GraalVM procura)

Dockerfile persistido em `docker/phase12/Dockerfile.musl-native-builder`; script de
build reproduzível em `docker/phase12/run-native.sh`; imagem runtime em
`docker/phase12/Dockerfile.native-alpine-runtime` (Alpine 3.19 + ca-certificates +
usuário não-root).

Invocação (o `-Dnative` do host **não** dispara native porque `api-quarkus/pom.xml`
não tem profile/execution nativa — o build precisa ser explícito, dentro do container):

```
mvn -pl lal-core,api-quarkus -am install -DskipTests \
  -Dquarkus.native.enabled=true -Dquarkus.native.container-build=false \
  -Dquarkus.native.additional-build-args=--libc=musl,--static,...
```

## 3. Resultados medidos (binário final, container `--memory=1g --cpus=2`)

| Métrica | Fase 11 (JVM Alpine) | Fase 12 (Native musl-static) | Δ |
|---|---|---|---|
| Startup | 2,455 s | **0,203 s** | −92% |
| Memória ociosa | 193,4 MiB (`docker stats`) | **68,1 MiB** pós-restart (82,5 MiB sob E2E) | −65% |
| Imagem runtime | 557 MB | **430 MB** | −23% |
| Binário | — | 159.741.544 B, ELF64 EXEC estático (sem INTERP/NEEDED) | — |

## 4. E2E no binário (14 módulos, exceto `turn`)

Banco pristine recriado do schema dump da Fase 9 antes de cada rodada; container em
rede privada `lal-alpine`, porta apenas em loopback, DB `lal_native`.

| Módulo | Resultado |
|---|---|
| profile | ✅ OK (assert benigno `UV_HANDLE_CLOSING` no shutdown do cliente, conhecido) |
| admin | ✅ OK (incl. `/ws/admin` METRICS) |
| admin-routes | ✅ OK |
| audit | ❌ `400 IMAGE_CONVERSION_FAILED` (upload com asset → conversão WebP) |
| user | ❌ `400 IMAGE_CONVERSION_FAILED` (idem) |
| friends | ✅ OK |
| matchmaking | ✅ OK |
| matchmaking-exit | ✅ OK |
| game-lobby | ✅ OK |
| room | ✅ OK |
| game-match | ✅ OK |
| casual | ✅ OK |
| ranking | ✅ OK |
| ranking-exit | ✅ OK |

**12/14 verdes; os 2 vermelhos são um único fluxo** (criar item com imagem).

### 4.1 Causa-raiz do WebP (estrutural, não é bug de config)

1. Em Native, ImageIO/Java2D exige a extensão **`quarkus-awt`** — log do container:
   *"Add AWT Quarkus extension to enable Java2D/ImageIO"*.
2. Mesmo com `quarkus-awt`, o driver `org.sejda.imageio:webp-imageio:0.1.6` embarca
   `native/linux/64/libwebp-imageio.so` **glibc**, incompatível com binário
   musl-static (não há loader dinâmico no processo estático).

É exatamente o risco previsto no plano §11.2 ("webp-imageio → provável incompatível →
gate: WebP só em JVM"). **Gate recomendado**: manter a conversão WebP apenas na
variante JVM; na variante Native, upload com asset deve falhar com
`IMAGE_CONVERSION_FAILED` (comportamento atual observado) — ou ser removido do
runtime nativo. Não há correção de configuração que resolva: falta o driver musl.

### 4.2 Validações adicionais no binário

- Restart limpo → health 200 → login de usuário e admin OK (`docker restart`).
- jjwt: register 201, login 200 (token HS256), `/user/me` 200 — ServiceLoader resolvido
  via `quarkus.native.resources.includes` + cópias `META-INF/services` no fonte.
- Sem warnings de config no boot (ver §6); único WARN remanescente é o de profile
  `prod`×`test` (esperado: binário compilado em `prod`, executado com
  `QUARKUS_PROFILE=test` + envs completas `APP_*`/`QUARKUS_MAILER_*`).

## 5. Correções aplicadas (todas JVM-neutras; reator 696+434+143 verde)

### 5.1 Points-to analysis (`Random` em image heap)

`CellFactory.random` (estático), `Theme.random` e `SelectNicknameService.random`
(instâncias congeladas), `NTLMEngineImpl.RND_GEN`,
`BCryptPasswordEncoder$SecureRandomHolder.INSTANCE` e
`io.jsonwebtoken.impl.security.Randoms.DEFAULT_SECURE_RANDOM` →
`ThreadLocalRandom`/`SecureRandom` por chamada em `lal-core`/`api-quarkus` +
`--initialize-at-run-time=` nos três casos de terceiros (em `docker/phase12/run-native.sh`
e `native-image.properties`).

### 5.2 Reflection/ServiceLoader/resources (iterativo, por log do container)

Nova classe central `NativeReflectionRegistration` (`@RegisterForReflection`
methods+fields) com ~180 tipos: DTOs de apresentação copiados, `UserStats` (domínio
exposto em `UserResponse`), outputs do `/ws/admin` METRICS, `ThemeJson`,
`FriendRequestEvent`, `TurnExpired`, `Event` + 15 `EventData` + `Position` aninhado,
`RankedMatchResult` e as impls do jjwt carregadas por nome/SPI.
`quarkus.native.resources.includes` inclui os 3 `META-INF/services/*` do jjwt e
`data/themes.json` (recurso excluído da imagem por padrão; `ThemeLoader` falhava com
"File /data/themes.json not found!").
`WsJacksonConfig` registra `JavaTimeModule` explicitamente (em Native,
`findAndRegisterModules()` via ServiceLoader não enxerga o módulo).
`LogbackInitializer` registra `org.slf4j.impl.Slf4jLogger` por reflexão (unwrap do
adapter SLF4J no boot).
**Não** usar `quarkus.native.auto-service-loader-registration=true`: quebra o build
via provider joda-time do Hibernate Validator.

## 6. Limpeza de config (chaves mortas da Fase 3)

Investigação a pedido do usuário: os 5 warnings de boot eram **chaves inexistentes**
em 3.20.3 (herdadas da nomenclatura Spring), ignoradas em JVM e Native — sem relação
com nenhum erro de runtime do Native (todos de reflection/ServiceLoader/recurso,
corrigidos em §5.2). Corrigidas em `application.properties`:

- removidas `quarkus.swagger-ui.*` e `quarkus.openapi.*` (não há
  `quarkus-swagger-ui`/`quarkus-smallrye-openapi` no pom) e
  `quarkus.hibernate-orm.schema-management.strategy` (o válido é
  `database.generation`, já setado);
- mailer: `quarkus.mailer.smtp.*` → chaves válidas (`%dev`/`%test`:
  `start-tls=DISABLED` + `login=DISABLED`; `%prod`: `tls=false` +
  `start-tls=REQUIRED` + `auth-methods=PLAIN LOGIN` — sem isso, produção cairia nos
  defaults e poderia tentar XOAUTH2 em vez de senha no Gmail).

## 7. Recomendação (P12)

**Permanecer em Quarkus JVM Alpine (Fase 11, aprovado)** para produção (Fase 13):
única variante que cobre 100% das features (incl. upload/conversão de imagem).
A variante Native entrega startup ~12× mais rápido e ~⅓ da memória, mas às custas da
conversão WebP e de uma superfície de reflection a manter a cada feature nova.
Se a Fase 13 aceitar o gate "WebP só em JVM", a imagem nativa está pronta e medida.
Resíduo inalterado: S3/R2 com credenciais reais só é confirmável em staging.

## 8. Reexecução

1. `docker build -f docker/phase12/Dockerfile.musl-native-builder -t lal-musl-builder:phase12 docker/phase12`
2. `docker run --rm -v "$PWD:/project" -v lal-m2:/root/.m2 -w /project -e JAVA_HOME=/opt/graalvm-ce lal-musl-builder:phase12 bash /project/docker/phase12/run-native.sh`
3. `docker build -f docker/phase12/Dockerfile.native-alpine-runtime -t lal-native-quarkus:phase12 .`
4. Container na rede `lal-alpine` com DB do dump da Fase 9 + envs completas (ver
   relatório da Fase 11), `QUARKUS_PROFILE=test`.

## 9. Adendo — variante mista (Native + conversor WebP externo)

Decisão do usuário ("sim, implemente" à opção mista): manter o binário nativo
para a API e converter imagens num **processo externo** `cwebp` ao lado dele, no
mesmo container — eliminando o gate WebP da §4.1 sem tocar no núcleo.

**Implementação Java** (`api-quarkus`, feature `items/service`, porta de domínio
`ItemImageConverter` intacta):

- `@ImageIoItemImageConverter` no conversor atual (JVM) e
  `@ExternalItemImageConverter` no novo `CwebpProcessItemImageConverter`
  (`ProcessBuilder(cwebpPath, "-q", "75")`, stdin→stdout, leitura concorrente
  de stdout/stderr limitada, timeout 15s por `waitFor`; falha/timeout →
  `ImageConversionException`). Mesmo pattern de qualifiers da Fase 7 onda 3.
- `ItemImageConverterRouter` como único `@Default`: valida nulo/5MB
  (`ImageTooLarge`), tipo `image/*` (`InvalidImageType`) e vazio
  (`InvalidItem`) **antes** de delegar, na mesma ordem do conversor ImageIO
  (null antes do tipo; tipo antes do vazio) — contrato idêntico nos dois
  caminhos. Delega ao externo somente se `app.items.webp.cwebp-path` (default
  `/usr/local/bin/cwebp`) for arquivo executável; senão, ImageIO. Decisão em
  **runtime** (nunca `@IfBuildProfile`).
- Config: `app.items.webp.cwebp-path=${CWEBP_PATH:/usr/local/bin/cwebp}` e
  `app.items.webp.timeout-seconds=${CWEBP_TIMEOUT_SECONDS:15}`.
- Teste unitário `CwebpProcessItemImageConverterTest` (5 testes): fallback
  ImageIO converte PNG 1x1→WebP (RIFF/WEBP), delegação com executável presente,
  processo ausente → `ImageConversionException`, ordenação das validações.

**Binário externo** (`docker/phase12/webpconv.c`): `main.c` mínimo compilado com
musl-gcc estático — decode PNG/JPEG/GIF/BMP via `stb_image.h` single-header,
encode WebP lossy q75 via **libwebp 1.6.0 estática** (`WebPEncodeRGBA`), linkado
com `libsharpyuv.a` 2× (ordem de resolução do ld). 2.985.512 B, sem INTERP
(verificado no builder: PNG 1x1 → WebP válido 44 B `RIFF…WEBP…VP8 `; entrada
inválida → exit 1).

**Becos sem saída documentados** (não repetir):

- `cwebp` do autotools sai **dinâmico-musl** (INTERP `ld-musl`) mesmo com
  `CC="musl-gcc -static"`/`LDFLAGS=-static` — o libtool das `examples` relinka
  sem a flag.
- Replay manual da linha de link do libtool falha com `cannot find -lpng16`:
  não há libpng musl `.a` no builder (só a `.so` glibc do sistema).
- Build do libpng musl falha com `zlib.h: No such file or directory` até os
  headers do zlib musl serem copiados para `/usr/x86_64-linux-musl/include`
  (feito na etapa do zlib; a etapa do libpng foi removida com a solução final).
- `--static` **não existe** no `configure` do libwebp/libpng (só `--disable-shared
  --enable-static`) — erro clássico copiado do ritual do zlib.

**Resultado (rebuldado e medido):**

- E2E no binário misto: **14/14** (exceto `turn`) — `audit`/`user` verdes agora
  via conversão externa; demais módulos verdes sem regressão.
- Startup 0,127 s (restart), memória 103 MiB sob E2E rodando, imagem 434 MB
  (+~3 MB do `webpconv` sobre os 430 MB anteriores).
- JVM revalidada: `api-quarkus` **148/148** (143 + 5 novos), reator completo
  `clean package` verde.

### 9.1 Recomendação revisada (P12)

Com a variante mista, o binário nativo cobre **100% das features** (critério
estrito da §1 atendido), mantendo startup ~12× mais rápido e ~⅓ da memória da
Fase 11. A decisão final produção (mista vs JVM Alpine) cabe à **Fase 13** com
staging real (incl. S3/R2 com credenciais): a mista adiciona um processo filho
por conversão (fork/exec + pipes, ~ms) e uma superfície de reflection a manter;
a JVM é mais simples de operar. Resíduo inalterado: S3/R2 real só em staging.
