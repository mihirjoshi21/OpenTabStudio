#!/bin/sh
# Runs the scenario of the JavaFX version. JAVA_HOME has to be a JDK 21 or later.
# usage: run-jfx.sh <directory of application> <output directory> [directory with JavaFX libraries of this computer]
set -e
HERE=$(cd "$(dirname "$0")"; pwd)
APP=$(cd "$1"; pwd); mkdir -p "$2"; OUT=$(cd "$2"; pwd)
[ -n "$3" ] && JFX="$(cd "$3"; pwd)/*:"
CLASSES="$OUT/classes-jfx"; mkdir -p "$CLASSES" "$OUT/home-jfx" "$OUT/tmp-jfx"
CP="$JFX$APP/lib/*:$APP/share/plugins/*:$APP/share/:$APP/dist/"
"$JAVA_HOME/bin/javac" -nowarn -cp "$CP" -d "$CLASSES" "$HERE"/jfx/*.java
cp "$HERE/notation.tg" "$OUT/jfx.tg"; cd "$APP"
"$JAVA_HOME/bin/java" -cp "$CLASSES:$CP" -Duser.home="$OUT/home-jfx" -Djava.io.tmpdir="$OUT/tmp-jfx" -Dtuxguitar.home.path="$APP" \
	-Dtuxguitar.share.path=share -Djava.library.path="$APP/lib" -Dtuxguitar.theme=light JfxScenario "$OUT/jfx.tg" "$OUT/JfxScenario"
