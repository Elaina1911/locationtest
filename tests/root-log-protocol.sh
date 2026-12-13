#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAVA_SOURCES:?Set JSON_JAVA_SOURCES to JVM org.json source directory}"
mkdir -p build/root-log-test
"${JAVAC:-javac}" -encoding UTF-8 -d build/root-log-test \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskPolicy.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendanceTimeline.java \
      app/src/main/java/dev/pengdeng/locationlab/AttendanceLogDecoder.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskLogReader.java \
 app/src/main/java/dev/pengdeng/locationlab/RootLogProtocol.java \
 tests/RootLogProtocolTest.java "$JSON_JAVA_SOURCES"/*.java
java -cp build/root-log-test dev.pengdeng.locationlab.RootLogProtocolTest "$@"

