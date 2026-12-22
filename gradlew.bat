@echo off
setlocal
set APP_HOME=%~dp0
set WRAPPER_JAR=%APP_HOME%gradle\wrapper\gradle-wrapper.jar
if exist "%WRAPPER_JAR%" (
  java %JAVA_OPTS% %GRADLE_OPTS% -Dorg.gradle.appname=gradlew -classpath "%WRAPPER_JAR%" org.gradle.wrapper.GradleWrapperMain %*
  exit /b %ERRORLEVEL%
)
for /f "tokens=2 delims==" %%A in ('findstr /b distributionUrl= "%APP_HOME%gradle\wrapper\gradle-wrapper.properties"') do set DIST_URL=%%A
set DIST_URL=%DIST_URL:\:=:%
for %%A in (%DIST_URL%) do set DIST_FILE=%%~nxA
set DIST_NAME=%DIST_FILE:.zip=%
set PINNED_VERSION=%DIST_NAME:gradle-=%
where gradle >nul 2>nul
if %ERRORLEVEL%==0 (
  for /f "tokens=2" %%V in ('gradle --version ^| findstr /b "Gradle "') do set INSTALLED_VERSION=%%V
  if "%INSTALLED_VERSION%"=="%PINNED_VERSION%" (
    gradle %*
    exit /b %ERRORLEVEL%
  )
)
set GRADLE_HOME_DIR=%USERPROFILE%\.gradle\dailycheck-wrapper\%DIST_NAME%
if not exist "%GRADLE_HOME_DIR%\bin\gradle.bat" (
  if not exist "%USERPROFILE%\.gradle\dailycheck-wrapper" mkdir "%USERPROFILE%\.gradle\dailycheck-wrapper"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$u='%DIST_URL%'; $z=Join-Path $env:TEMP '%DIST_FILE%'; Invoke-WebRequest -Uri $u -OutFile $z; Expand-Archive -Path $z -DestinationPath '%USERPROFILE%\.gradle\dailycheck-wrapper' -Force; Remove-Item $z"
  if errorlevel 1 exit /b 1
)
call "%GRADLE_HOME_DIR%\bin\gradle.bat" %*
exit /b %ERRORLEVEL%
