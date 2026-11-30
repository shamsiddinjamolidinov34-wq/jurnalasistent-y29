#!/usr/bin/env sh
DEFAULT_JVM_OPTS='"-Xmx2048m"'
GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
LAUNCHER_JAR=$(find "$GRADLE_USER_HOME/wrapper/dists" -name "gradle-launcher-*.jar" | head -n 1)

if [ -z "$LAUNCHER_JAR" ]; then
  echo "Gradle launcher JAR topilmadi: $GRADLE_USER_HOME/wrapper/dists" >&2
  exit 1
fi

exec java $DEFAULT_JVM_OPTS -classpath "$LAUNCHER_JAR" org.gradle.launcher.GradleMain "$@"
