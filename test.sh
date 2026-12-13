#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/test
"${JAVAC:-javac}" -encoding UTF-8 -d build/test \
    app/src/main/java/dev/pengdeng/locationlab/SessionPolicy.java tests/SessionPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/DiagnosticPolicy.java tests/DiagnosticPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/CoordinateTransform.java tests/CoordinateTransformTest.java \
    app/src/main/java/dev/pengdeng/locationlab/CacheHookPolicy.java tests/CacheHookPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/CompatPolicy.java tests/CompatPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/InternalLocationAdapter.java tests/InternalLocationAdapterTest.java \
    app/src/main/java/dev/pengdeng/locationlab/WrappedLocationAdapter.java tests/WrappedLocationAdapterTest.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceProfilePolicy.java tests/DeviceProfilePolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/SnapshotPolicy.java tests/SnapshotPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceRegistrationPolicy.java tests/DeviceRegistrationPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/RunStatePolicy.java tests/RunStatePolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/ReplayPolicy.java tests/ReplayPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceConnectionPolicy.java tests/DeviceConnectionPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/MiniappDeviceIdProxy.java tests/MiniappDeviceIdProxyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/AndroidIdPolicy.java tests/AndroidIdPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/MiniappIdPreset.java tests/MiniappIdPresetTest.java \
    app/src/main/java/dev/pengdeng/locationlab/DeviceCompatibilityPolicy.java tests/DeviceCompatibilityPolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/ConnectionCheckPolicy.java tests/DeliveryObservationTest.java \
    app/src/main/java/dev/pengdeng/locationlab/AttendanceTracePolicy.java tests/AttendanceTracePolicyTest.java \
    app/src/main/java/dev/pengdeng/locationlab/LocalRiskPolicy.java tests/LocalRiskPolicyTest.java
java -cp build/test SessionPolicyTest
java -cp build/test DiagnosticPolicyTest
java -cp build/test CoordinateTransformTest
java -cp build/test CacheHookPolicyTest
java -cp build/test CompatPolicyTest
java -cp build/test InternalLocationAdapterTest
java -cp build/test WrappedLocationAdapterTest
java -cp build/test DeviceProfilePolicyTest
java -cp build/test SnapshotPolicyTest
java -cp build/test DeviceRegistrationPolicyTest
java -cp build/test RunStatePolicyTest
java -cp build/test ReplayPolicyTest
java -cp build/test DeviceConnectionPolicyTest

java -cp build/test MiniappDeviceIdProxyTest
java -cp build/test AndroidIdPolicyTest
java -cp build/test MiniappIdPresetTest
java -cp build/test DeviceCompatibilityPolicyTest
java -cp build/test DeliveryObservationTest
java -cp build/test AttendanceTracePolicyTest
java -cp build/test LocalRiskPolicyTest
bash tests/system-info-policy.sh

if [[ -n "${JSON_JAR:-}" ]]; then
    bash tests/attendance-apm.sh
else
    echo 'APM parser regressions require JSON_JAR; run tests/attendance-apm.sh before delivery.' >&2
fi
