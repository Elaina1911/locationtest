#!/usr/bin/env bash
set -euo pipefail
exec java -m jdk.compiler/com.sun.tools.javac.Main "$@"
