#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/system-info-test
find tests/system-info-fixtures -name '*.java' -print > build/system-info-test/sources.txt
"${JAVAC:-javac}" -encoding UTF-8 -d build/system-info-test \
    app/src/main/java/dev/pengdeng/locationlab/SessionPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceProfilePolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceRegistrationPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/MiniappSystemInfoPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/MiniappSystemInfoAdapter.java \
    tests/MiniappSystemInfoPolicyTest.java tests/MiniappSystemInfoAdapterTest.java @build/system-info-test/sources.txt
java -cp build/system-info-test MiniappSystemInfoPolicyTest
java -cp build/system-info-test dev.pengdeng.locationlab.MiniappSystemInfoAdapterTest
