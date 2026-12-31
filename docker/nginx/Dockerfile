# nginx LOCAL da API: imagem enxuta so com o server.{}/proxy (sem static).
# `-t` no build falha cedo se a config estiver invalida.
FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
# Valida sintaxe no build trocando o upstream pelo dummy 127.0.0.1
# (o nome real letra-a-letra-api so resolve na network Docker em runtime;
# /etc/hosts e read-only no build). O default.conf final fica intacto.
RUN cp /etc/nginx/conf.d/default.conf /tmp/nginx.conf.bak \
    && sed -i 's/letra-a-letra-api:8080/127.0.0.1:8080/g' /etc/nginx/conf.d/default.conf \
    && nginx -t; code=$?; cp /tmp/nginx.conf.bak /etc/nginx/conf.d/default.conf; exit $code
EXPOSE 80
