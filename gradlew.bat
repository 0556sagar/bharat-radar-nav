@echo off
setlocal EnableExtensions
set "APP_HOME=%~dp0"
set "PROPERTIES=%APP_HOME%gradle\wrapper\gradle-wrapper.properties"
for /f "tokens=1,* delims==" %%A in ('findstr /b "distributionUrl=" "%PROPERTIES%"') do set "DIST_URL=%%B"
for /f "tokens=1,* delims==" %%A in ('findstr /b "distributionSha256Sum=" "%PROPERTIES%"') do set "DIST_SHA=%%B"
set "DIST_URL=%DIST_URL:\:=:%"
for %%A in ("%DIST_URL%") do set "DIST_FILE=%%~nxA"
set "DIST_NAME=%DIST_FILE:.zip=%"
if not defined GRADLE_USER_HOME set "GRADLE_USER_HOME=%USERPROFILE%\.gradle"
set "CACHE=%GRADLE_USER_HOME%\wrapper\dists\%DIST_NAME%\bootstrap"
set "GRADLE_BIN=%CACHE%\%DIST_NAME%\bin\gradle.bat"
if not exist "%GRADLE_BIN%" (
  if not exist "%CACHE%" mkdir "%CACHE%"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $zip=Join-Path '%CACHE%' '%DIST_FILE%'; Invoke-WebRequest -Uri '%DIST_URL%' -OutFile $zip; $actual=(Get-FileHash $zip -Algorithm SHA256).Hash.ToLower(); if($actual -ne '%DIST_SHA%'){Remove-Item $zip -Force; throw 'Gradle distribution checksum mismatch'}; Expand-Archive -Path $zip -DestinationPath '%CACHE%' -Force; Remove-Item $zip -Force"
  if errorlevel 1 exit /b 1
)
call "%GRADLE_BIN%" -p "%APP_HOME%" %*
exit /b %ERRORLEVEL%
