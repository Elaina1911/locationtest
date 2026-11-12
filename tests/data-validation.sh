#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT}"
: "${JSON_TEST_JAR:?Set JSON_TEST_JAR to JSON-java 20250517 for JVM-only parser tests}"
: "${DEVICE_TEST_REPORT:?Set DEVICE_TEST_REPORT to the original uploaded collector report}"
android_jar="$ANDROID_SDK_ROOT/platforms/android-36/android.jar"
mkdir -p build/data-test
"${JAVAC:-javac}" -encoding UTF-8 -source 8 -target 8 -cp "$JSON_TEST_JAR:$android_jar" -d build/data-test \
    app/src/main/java/dev/pengdeng/locationlab/SessionPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceProfilePolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceRegistrationPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceProfile.java \
    app/src/main/java/dev/pengdeng/locationlab/SnapshotPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/SnapshotStore.java \
    app/src/main/java/dev/pengdeng/locationlab/ReplayPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/SnapshotReplay.java \
    app/src/main/java/dev/pengdeng/locationlab/ReplayBundle.java \
    app/src/main/java/dev/pengdeng/locationlab/ControlProvider.java \
    app/src/main/java/dev/pengdeng/locationlab/CompatPolicy.java \
    app/src/main/java/dev/pengdeng/locationlab/CoordinateTransform.java tests/DataValidationTest.java
java -cp "build/data-test:$JSON_TEST_JAR:$android_jar" dev.pengdeng.locationlab.DataValidationTest \
    "$DEVICE_TEST_REPORT" app/src/main/assets/default-device-profile.json
