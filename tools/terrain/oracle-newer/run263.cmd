@echo off
rem Runs a 26.3 oracle class (build\oracle263, JDK 25) on the E-cores. JVM options: set ORACLE_OPTS.
cd /d %~dp0..\..\..
start /b /wait /affinity FFFF0000 "" "C:\Program Files\Eclipse Adoptium\jdk-25.0.3.9-hotspot\bin\java.exe" -Xmx10G %ORACLE_OPTS% -cp "build\oracle263;build\terrain-tools;G:\MCDownloads\minecraft-26.3\client-unsigned.jar;G:\MCDownloads\minecraft-26.3\libs\*" %1 %2 %3 %4 %5 %6 %7 %8 %9
