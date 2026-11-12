#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAR:?Set JSON_JAR to an org.json JVM implementation jar}"
mkdir -p build/attendance-trace-test
rg --files tests/attendance-trace-fixtures -g '*.java' > build/attendance-trace-test/sources.txt
"${JAVAC:-javac}" -encoding UTF-8 -cp "$JSON_JAR" -d build/attendance-trace-test \
    @build/attendance-trace-test/sources.txt tests/AttendanceTraceIntegrationTest.java \
    app/src/main/java/dev/pengdeng/locationlab/AttendanceTraceObserver.java \
    app/src/main/java/dev/pengdeng/locationlab/AttendanceTracePolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/MiniappDeviceIdProxy.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceCompatibilityPolicy.java
java -cp "build/attendance-trace-test:$JSON_JAR" dev.pengdeng.locationlab.AttendanceTraceIntegrationTest
