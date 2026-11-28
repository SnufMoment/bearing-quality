#!/bin/sh
# Сборка и запуск тестов без Maven (JDK 21, JUnit 4.13.2 и Hamcrest 1.3 в lib/).
set -e
cd "$(dirname "$0")"
CP=lib/junit-4.13.2.jar:lib/hamcrest-core-1.3.jar
rm -rf out && mkdir -p out/main out/test
javac -Xlint:all -encoding UTF-8 -d out/main $(find src/main -name "*.java")
javac -Xlint:all -encoding UTF-8 -cp out/main:$CP -d out/test $(find src/test -name "*.java")
java -cp out/main:out/test:$CP org.junit.runner.JUnitCore \
  ru.mirea.bearing.PlanningAndSamplingTest \
  ru.mirea.bearing.InspectionAndDecisionTest \
  ru.mirea.bearing.AnalyticsTest
java -Dstdout.encoding=UTF-8 -cp out/main ru.mirea.bearing.Main
