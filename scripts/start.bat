@echo off
rem Fase 13 — sobe a API de produção (Quarkus Native mista).
rem Uso: scripts\start.bat [TAG]  (default: 2.0.0)
setlocal
cd /d "%~dp0.."

set IMAGE=%1
if "%IMAGE%"=="" set IMAGE=2.0.0

echo ==========================
echo Starting Production API (Quarkus Native)
echo Image tag: %IMAGE%
echo ==========================

docker desktop start

docker build -t letra-a-letra-api:%IMAGE% .

if errorlevel 1 (
    echo Falha ao construir a imagem.
    exit /b 1
)

docker run -d ^
    --name letra-a-letra-api ^
    --restart unless-stopped ^
    --env-file .env ^
    -v "%CD%/logs:/app/logs" ^
    -p 8080:8080 ^
    letra-a-letra-api:%IMAGE%

if errorlevel 1 (
    echo Falha ao iniciar o container.
    exit /b 1
)

echo.
echo API de producao iniciada (tag %IMAGE%).
echo Verificar: scripts\smoke.bat
