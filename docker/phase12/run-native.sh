#!/bin/bash
# Fase 12: build do binario nativo musl-static (GraalVM CE 21.0.2).
# Executar DENTRO do builder lal-musl-builder:phase12, com o projeto montado
# em /project e o volume lal-m2 em /root/.m2:
#   docker run --rm -v "$PWD:/project" -v lal-m2:/root/.m2 -w /project \
#     -e JAVA_HOME=/opt/graalvm-ce lal-musl-builder:phase12 \
#     bash /project/docker/phase12/run-native.sh
# Mandrel NAO suporta --libc=musl/--static (features excluidas) -> GraalVM CE.
set -u
export GRAALVM_HOME=/opt/graalvm-ce
mvn -pl lal-core,api-quarkus -am install -DskipTests \
  -Dquarkus.native.enabled=true \
  -Dquarkus.native.container-build=false \
  -Dquarkus.native.additional-build-args=--libc=musl,--static,--initialize-at-run-time=org.apache.http.impl.auth.NTLMEngineImpl,--initialize-at-run-time='org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder$SecureRandomHolder',--initialize-at-run-time=io.jsonwebtoken.impl.security.Randoms,-H:NativeLinkerOption=/usr/x86_64-linux-musl/lib64/libfstat64shim.a \
  > /project/api-quarkus/target/native-run2.log 2>&1
echo "EXIT=$?"
grep -n -E 'Error: (Detected|Unsupported)|BUILD (SUCCESS|FAILURE)|Finished generating|Produced artifacts' /project/api-quarkus/target/native-run2.log | head -40
