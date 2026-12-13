#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/vector-log-test
"${JAVAC:-javac}" -encoding UTF-8 -d build/vector-log-test \
 app/src/main/java/dev/pengdeng/locationlab/VectorLogJob.java tests/VectorLogJobTest.java
java -cp build/vector-log-test dev.pengdeng.locationlab.VectorLogJobTest
if [[ -n "${JSON_JAVA_SOURCES:-}" ]]; then
    "${JAVAC:-javac}" -encoding UTF-8 -d build/vector-log-test \
      app/src/main/java/dev/pengdeng/locationlab/LocalRiskPolicy.java \
      app/src/main/java/dev/pengdeng/locationlab/AttendanceTimeline.java \
      app/src/main/java/dev/pengdeng/locationlab/AttendanceLogDecoder.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskLogReader.java \
      app/src/main/java/dev/pengdeng/locationlab/LocalRiskReport.java \
      tests/LocalRiskReportTest.java "$JSON_JAVA_SOURCES"/*.java
    java -cp build/vector-log-test dev.pengdeng.locationlab.LocalRiskReportTest "$@"
fi

