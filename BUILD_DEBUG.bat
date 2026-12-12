@echo off
setlocal
cd /d "%~dp0"
if not exist "settings.gradle" (
  echo ERROR: Run this file from the extracted WorkBalance project root.
  exit /b 1
)
call gradlew.bat :app:processDebugResources :app:assembleDebug
if errorlevel 1 (
  echo Build did not complete. Check Android SDK 34, Gradle JDK 17/21, and internet access.
  exit /b 1
)
echo Build succeeded: app\build\outputs\apk\debug\app-debug.apk
exit /b 0
