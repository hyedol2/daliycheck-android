#!/usr/bin/env sh
# Lightweight wrapper launcher. Uses the official Gradle Wrapper when its JAR is present;
# otherwise downloads the pinned Gradle distribution, or uses an already installed Gradle.
set -eu
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
WRAPPER_JAR="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
PROPERTIES="$APP_HOME/gradle/wrapper/gradle-wrapper.properties"
if [ -f "$WRAPPER_JAR" ]; then
  exec java ${JAVA_OPTS:-} ${GRADLE_OPTS:-} -Dorg.gradle.appname=gradlew -classpath "$WRAPPER_JAR" org.gradle.wrapper.GradleWrapperMain "$@"
fi
DIST_URL=$(sed -n 's/^distributionUrl=//p' "$PROPERTIES" | sed 's/\\:/:/g')
DIST_NAME=$(basename "$DIST_URL" .zip)
PINNED_VERSION=${DIST_NAME#gradle-}
if command -v gradle >/dev/null 2>&1; then
  INSTALLED_VERSION=$(gradle --version 2>/dev/null | awk '/^Gradle / { print $2; exit }')
  if [ "$INSTALLED_VERSION" = "$PINNED_VERSION" ]; then
    exec gradle "$@"
  fi
fi
GRADLE_HOME_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/dailycheck-wrapper/$DIST_NAME"
if [ ! -x "$GRADLE_HOME_DIR/bin/gradle" ]; then
  mkdir -p "$(dirname "$GRADLE_HOME_DIR")"
  TMP_ZIP="${TMPDIR:-/tmp}/$DIST_NAME.zip"
  echo "Gradle $DIST_NAME 다운로드 중..."
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 "$DIST_URL" -o "$TMP_ZIP"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$TMP_ZIP" "$DIST_URL"
  else
    echo "curl 또는 wget이 필요합니다." >&2
    exit 1
  fi
  unzip -q -o "$TMP_ZIP" -d "$(dirname "$GRADLE_HOME_DIR")"
  rm -f "$TMP_ZIP"
fi
exec "$GRADLE_HOME_DIR/bin/gradle" "$@"
