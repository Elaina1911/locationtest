#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAR:?Set JSON_JAR to JSON-java 20240303 jar}"
mkdir -p build/attendance-apm
"${JAVAC:-javac}" -encoding UTF-8 -cp "$JSON_JAR" -d build/attendance-apm \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskPolicy.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendanceLogDecoder.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendanceTimeline.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskLogReader.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskReport.java \
 app/src/main/java/dev/pengdeng/locationlab/AttendancePayload.java \
 app/src/main/java/dev/pengdeng/locationlab/FeishuLogPaths.java \
 app/src/main/java/dev/pengdeng/locationlab/RootLogProtocol.java \
 tests/AttendanceApmTest.java tests/AttendanceTimelineTest.java \
 tests/LocalRiskLogReaderTest.java tests/LocalRiskReportTest.java tests/LocalRiskPolicyTest.java tests/RootLogProtocolTest.java
for test in dev.pengdeng.locationlab.AttendanceTimelineTest LocalRiskLogReaderTest dev.pengdeng.locationlab.LocalRiskReportTest LocalRiskPolicyTest dev.pengdeng.locationlab.RootLogProtocolTest; do
 java -cp "build/attendance-apm:$JSON_JAR" "$test"
done
java -cp "build/attendance-apm:$JSON_JAR" dev.pengdeng.locationlab.AttendanceApmTest "$@"
