@echo off
rem The same as Voxelium.bat, but in a console window that shows the launcher's output and any startup error.
title Voxelium (console)
"%~dp0runtime\bin\java.exe" -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED -cp "%~dp0app\*" io.github.voxelium.windows.MainKt
echo.
echo Voxelium exited with code %ERRORLEVEL%.
pause
