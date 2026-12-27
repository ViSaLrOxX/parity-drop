#!/usr/bin/env sh
# PARITY DROP build. Needs a JDK (11 or newer) and JetBrains kotlinc on the PATH. No Gradle, no downloads.
#   ./build.sh          build the jars
#   ./build.sh test     build and run every test
#   ./build.sh docs     tests, then refresh the README checklist and the images in docs/
#   ./build.sh verify   play a full shift through the real window (needs a display)
set -e
cd "$(dirname "$0")"
OPTS="-include-runtime -jvm-target 11 -Xjdk-release=11"
MAIN=src/main/kotlin UI=src/ui/kotlin TEST=src/test/kotlin UITEST=src/uitest/kotlin DEV=src/dev/kotlin
mkdir -p build dist

jars() {
  kotlinc $MAIN $OPTS -d build/parity-drop.jar
  kotlinc $MAIN $UI $OPTS -d dist/parity-drop.jar
  jar --update --file dist/parity-drop.jar --main-class paritydrop.ParityDropSwingKt
  echo "Built dist/parity-drop.jar (window and terminal) and build/parity-drop.jar (terminal only)"
}
tests() {
  kotlinc $MAIN $UI $TEST $UITEST $OPTS -d build/parity-drop-tests.jar
}

case "${1:-jars}" in
  jars) jars ;;
  test) tests; java -cp build/parity-drop-tests.jar paritydrop.AllTestsKt ;;
  docs)
    tests; java -cp build/parity-drop-tests.jar paritydrop.AllTestsKt --checklist README.md
    kotlinc $MAIN $UI $DEV $OPTS -d build/parity-drop-dev.jar
    java -Djava.awt.headless=true -cp build/parity-drop-dev.jar paritydrop.ShotsKt docs ;;
  verify) jars; java -jar dist/parity-drop.jar 5 --verify --shots build/verify ;;
  *) echo "usage: ./build.sh [jars|test|docs|verify]"; exit 1 ;;
esac
