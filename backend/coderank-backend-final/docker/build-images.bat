@echo off
REM One-time setup: pull / build every image CodeRank uses so runs never download anything.
cd /d "%~dp0"
docker pull eclipse-temurin:21-jdk || exit /b 1
docker pull node:20-alpine || exit /b 1
docker build -t coderank/python:3.11 python || exit /b 1
echo CodeRank execution images are ready.
