@echo off
setlocal
set ZR_AI_PROVIDER=qwen
if "%QWEN_API_KEY%"=="" (
  echo [zr] QWEN_API_KEY is not set. Usage:
  echo   set QWEN_API_KEY=sk-xxxxxxxx
  echo   scripts\run-with-qwen.bat
  exit /b 1
)
cd /d "%~dp0..\backend"
echo [zr] Starting backend with Qwen: model=%QWEN_MODEL%
mvn spring-boot:run
endlocal
