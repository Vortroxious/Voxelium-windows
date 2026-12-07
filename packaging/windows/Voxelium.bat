@echo off
rem Voxelium for Windows, portable test build: starts the launcher with the Java in the runtime folder.
start "" "%~dp0runtime\bin\javaw.exe" -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED -cp "%~dp0app\*" io.github.voxelium.windows.MainKt
