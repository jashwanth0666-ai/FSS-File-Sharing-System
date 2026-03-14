@echo off
color 0b
echo ========================================================
echo     FSS v3.0 Pro Edition - Compilation and Execution
echo ========================================================

echo [+] Compiling Java classes...
if not exist bin mkdir bin
javac -d bin src\com\fss\core\*.java src\com\fss\server\*.java src\com\fss\FssApp.java

if %ERRORLEVEL% NEQ 0 (
    echo.
    color 0c
    echo [-] Compilation Failed. Check errors above.
    pause
    exit /b %ERRORLEVEL%
)

echo [+] Compilation Successful!
echo [+] Starting Application...
echo.
color 0a

java -cp bin com.fss.FssApp

pause
