#!/usr/bin/env sh
# One-time setup: pull / build every image CodeRank uses so runs never download anything.
set -e
cd "$(dirname "$0")"
docker pull eclipse-temurin:21-jdk
docker pull node:20-alpine
docker build -t coderank/python:3.11 ./python
echo "CodeRank execution images are ready."
