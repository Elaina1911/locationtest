#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAVA_SOURCES:?Set JSON_JAVA_SOURCES to org.json sources}"
mkdir -p build/attendance-test
"${JAVAC:-javac}" -encoding UTF-8 -d build/attendance-test \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskPolicy.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendanceLogDecoder.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskLogReader.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskReport.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendanceTimeline.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendancePayload.java \
 tests/AttendanceTimelineTest.java "$JSON_JAVA_SOURCES"/*.java
java -cp build/attendance-test dev.pengdeng.locationlab.AttendanceTimelineTest "$@"

