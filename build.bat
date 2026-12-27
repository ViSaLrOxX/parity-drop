@echo off
rem PARITY DROP build for Windows. Needs a JDK (11 or newer) and JetBrains kotlinc on the PATH.
rem   build.bat        build the jars
rem   build.bat test   build and run every test
setlocal
cd /d "%~dp0"
set OPTS=-include-runtime -jvm-target 11 -Xjdk-release=11
if not exist build mkdir build
if not exist dist mkdir dist
if "%1"=="test" goto test
call kotlinc src/main/kotlin %OPTS% -d build/parity-drop.jar || exit /b 1
call kotlinc src/main/kotlin src/ui/kotlin %OPTS% -d dist/parity-drop.jar || exit /b 1
jar --update --file dist/parity-drop.jar --main-class paritydrop.ParityDropSwingKt || exit /b 1
echo Built dist\parity-drop.jar
exit /b 0
:test
call kotlinc src/main/kotlin src/ui/kotlin src/test/kotlin src/uitest/kotlin %OPTS% -d build/parity-drop-tests.jar || exit /b 1
java -cp build/parity-drop-tests.jar paritydrop.AllTestsKt
