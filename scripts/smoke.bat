@echo off
rem Fase 13 — smoke pos-cutover (health + login quando SMOKE_USER/PASS definidos).
rem Uso: scripts\smoke.bat
setlocal
set BASE=%BASE_URL%
if "%BASE%"=="" set BASE=http://localhost:8080

echo [health] %BASE%/actuator/health
powershell -NoProfile -Command "try { $r = Invoke-WebRequest -Uri '%BASE%/actuator/health' -UseBasicParsing -TimeoutSec 10; Write-Output ('OK status=' + $r.StatusCode + ' body=' + $r.Content) } catch { Write-Output ('FAIL ' + $_.Exception.Message); exit 1 }"
if errorlevel 1 exit /b 1

if not defined SMOKE_USER (
    echo SKIP login (defina SMOKE_USER/SMOKE_PASS)
    exit /b 0
)

echo [login] POST /user/auth
powershell -NoProfile -Command "$body = '{\"email\":\"%SMOKE_USER%\",\"password\":\"%SMOKE_PASS%\"}'; try { $r = Invoke-WebRequest -Uri '%BASE%/user/auth' -Method POST -ContentType 'application/json' -Body $body -UseBasicParsing -TimeoutSec 10; Write-Output ('OK status=' + $r.StatusCode) } catch { Write-Output ('FAIL ' + $_.Exception.Message); exit 1 }"
exit /b %errorlevel%
