#!/bin/sh
# Runs end-to-end scenarios in the packaged application (macOS or Linux, SWT build).
# usage: run.sh <directory of application> <output directory> [scenario...]
# User configuration is not modified: everything is stored in output directory.
set -e
HERE=$(cd "$(dirname "$0")"; pwd)
APP=$(cd "$1"; pwd); mkdir -p "$2"; OUT=$(cd "$2"; pwd); shift 2
CLASSES="$OUT/classes"; mkdir -p "$CLASSES" "$OUT/home" "$OUT/tmp"
CP="$APP/lib/*:$APP/share/plugins/*:$APP/share/:$APP/dist/"
javac -cp "$CP" -d "$CLASSES" "$HERE"/*.java
if [ "$(uname)" = Darwin ]; then
	SWT_ARGS=-XstartOnFirstThread
	javac -cp "$CP" -d "$CLASSES" "$HERE"/cocoa/*.java
fi
[ $# -eq 0 ] && set -- $(cd "$HERE"; ls *Scenario.java | sed 's/\.java//')
cd "$APP"; STATUS=0
for SCENARIO in "$@"; do
	echo "== $SCENARIO"
	SONG="$OUT/$SCENARIO.tg"; cp "$HERE/notation.tg" "$SONG"
	java $SWT_ARGS -cp "$CLASSES:$CP" -Duser.home="$OUT/home" -Djava.io.tmpdir="$OUT/tmp" \
		-Dtuxguitar.home.path="$APP" -Dtuxguitar.share.path=share -Djava.library.path="$APP/lib" -Dtuxguitar.theme=light -De2e.files="$HERE/files" \
		"$SCENARIO" "$SONG" "$OUT/$SCENARIO" || STATUS=1
done
exit $STATUS
