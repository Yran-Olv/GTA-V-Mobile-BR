@echo off
chcp 65001 >nul
echo ============================================================
echo   GTA V Android Port - Ativador de Legendas/Menus PT-BR
echo ============================================================
echo.
echo Conecte o celular no PC via USB com "Depuracao USB" ativada.
echo Feche o GTA V Launcher no celular antes de continuar.
echo.
pause

where adb >nul 2>nul
if errorlevel 1 (
    echo [ERRO] ADB nao encontrado no PATH do Windows.
    echo Baixe o "Android SDK Platform-Tools" oficial do Google e coloque adb.exe nesta pasta.
    pause
    exit /b 1
)

echo Enviando e executando script no celular via ADB...
adb push "%~dp0ativar_ptbr.sh" /data/local/tmp/ativar_ptbr.sh
if errorlevel 1 (
    echo [ERRO] Celular nao detectado via ADB. Verifique o cabo e aceite a autorizacao na tela do celular.
    pause
    exit /b 1
)

adb shell "sh /data/local/tmp/ativar_ptbr.sh && rm -f /data/local/tmp/ativar_ptbr.sh"
echo.
pause
