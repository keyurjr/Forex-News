#!/bin/sh
# Minimal Gradle wrapper launcher (the full wrapper jar is bundled in gradle/wrapper).
exec java -cp "$(dirname "$0")/gradle/wrapper/gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain "$@"
