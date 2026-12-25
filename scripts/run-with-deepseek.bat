@echo off
setlocal
set ZR_AI_PROVIDER=deepseek
if "%DEEPSEEK_API_KEY%"=="" (
  echo [zr] DEEPSEEK_API_KEY is not set. Usage:
  echo   set DEEPSEEK_API_KEY=sk-xxxxxxxx
  echo   scripts\run-with-deepseek.bat
  exit /b 1
)
cd /d "%~dp0..\backend"
echo [zr] Starting backend with DeepSeek: model=%DEEPSEEK_MODEL%
mvn spring-boot:run
endlocal
