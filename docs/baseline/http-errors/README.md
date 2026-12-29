### 401-sem-token
- URL: /user/me (GET)
- Status: HTTP/0.0 401 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Keep-Alive: timeout=60
Connection: keep-alive
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Length: 0
Expires: 0
```
- Body:
```text

```


---

### 401-token-invalido
- URL: /user/me (GET)
- Status: HTTP/0.0 401 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Length: 0
Expires: 0
```
- Body:
```text

```


---

### 401-rota-admin-sem-token
- URL: /admin (GET)
- Status: HTTP/0.0 401 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Length: 0
Expires: 0
```
- Body:
```text

```


---

### 401-admin-me-sem-token
- URL: /admin/me (GET)
- Status: HTTP/0.0 401 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Length: 0
Expires: 0
```
- Body:
```text

```


---

### 404-rota-inexistente
- URL: /rota-que-nao-existe (GET)
- Status: HTTP/0.0 401 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Length: 0
Expires: 0
```
- Body:
```text

```


---

### 405-metodo-errado
- URL: /user/me (DELETE)
- Status: HTTP/0.0 401 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Length: 0
Expires: 0
```
- Body:
```text

```


---

### 400-body-vazio
- URL: /user/auth (POST)
- Status: HTTP/0.0 400 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Transfer-Encoding: chunked
Connection: close
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Type: application/json
Expires: 0
```
- Body:
```text
{"success":false,"code":"INVALID_REQUEST","message":"Requisição inválida."}
```


---

### 415-media-type-errado
- URL: /user/auth (POST)
- Status: HTTP/0.0 415 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Transfer-Encoding: chunked
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Type: application/json
Expires: 0
```
- Body:
```text
{"success":false,"code":"INVALID_REQUEST","message":"Requisição inválida."}
```


---

### 200-health
- URL: /actuator/health (GET)
- Status: HTTP/0.0 200 
- Headers:
```text
Vary: Origin, Access-Control-Request-Method, Access-Control-Request-Headers
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Pragma: no-cache
Transfer-Encoding: chunked
Cache-Control: no-store, must-revalidate, no-cache, max-age=0
Date: Tue, 29 Dec 2026 14:28:55 GMT
Content-Type: application/vnd.spring-boot.actuator.v3+json
Expires: 0
```
- Body:
```text
{"groups":["liveness","readiness"],"status":"UP"}
```

