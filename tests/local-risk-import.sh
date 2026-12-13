#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/local-risk-test
sources=(app/src/main/java/dev/pengdeng/locationlab/LocalRiskPolicy.java
    app/src/main/java/dev/pengdeng/locationlab/AttendanceTimeline.java \
      app/src/main/java/dev/pengdeng/locationlab/AttendanceLogDecoder.java \
 app/src/main/java/dev/pengdeng/locationlab/LocalRiskLogReader.java
    tests/LocalRiskPolicyTest.java tests/LocalRiskLogReaderTest.java)
test_classpath="build/local-risk-test"
if [[ -n "${JSON_JAR:-}" ]]; then
    test -f "$JSON_JAR"
    "${JAVAC:-javac}" -encoding UTF-8 -cp "$JSON_JAR" -d build/local-risk-test "${sources[@]}"
    test_classpath="$test_classpath:$JSON_JAR"
elif [[ -n "${JSON_JAVA_SOURCES:-}" ]]; then
    json_sources=("$JSON_JAVA_SOURCES"/*.java)
    test -f "${json_sources[0]}"
    "${JAVAC:-javac}" -encoding UTF-8 -d build/local-risk-test "${sources[@]}" "${json_sources[@]}"
else
    echo 'Set JSON_JAR or JSON_JAVA_SOURCES to a JVM org.json dependency (validated with JSON-java 20240303).' >&2
    exit 1
fi
java -cp "$test_classpath" LocalRiskPolicyTest
java -cp "$test_classpath" LocalRiskLogReaderTest "$@"

