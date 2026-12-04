#!/bin/sh
# Gradle wrapper (delegate to system gradle; /storage/emulated/0 is noexec so run via `bash gradlew`)
APP_HOME=$(cd "$(dirname "$0")" && pwd)
exec gradle "$@"
