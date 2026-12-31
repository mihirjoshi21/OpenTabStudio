#!/bin/sh
# Tests the options of the command line, which do not open any window.
# usage: command-line.sh <directory of application> <output directory>
HERE=$(cd "$(dirname "$0")"; pwd)
APP=$(cd "$1"; pwd); mkdir -p "$2"; OUT=$(cd "$2"; pwd)/command-line; rm -rf "$OUT"; mkdir -p "$OUT/home"
CHECKS=0; FAILURES=0

run() {
	(cd "$APP" && java -cp "$APP/lib/*:$APP/share/:$APP/dist/" -Duser.home="$OUT/home" -Djava.io.tmpdir="$OUT" -Dtuxguitar.home.path="$APP" \
		-Dtuxguitar.share.path=share -Djava.library.path="$APP/lib" app.tuxguitar.app.TGMainSingleton "$@") > "$OUT/log.txt" 2>&1
}
check() {
	CHECKS=$((CHECKS + 1)); LABEL=$1; shift
	if "$@"; then echo "ok   $LABEL"; else echo "FAIL $LABEL"; cat "$OUT/log.txt"; FAILURES=$((FAILURES + 1)); fi
}
refused() { ! run "$@"; }

SONG="$OUT/song.tg"; cp "$HERE/notation.tg" "$SONG"
check "help" run --help
check "help describes the options" grep -q -- --transpose "$OUT/log.txt"
check "list of formats" run --list-formats
check "formats" grep -q "^gp5 .*read write" "$OUT/log.txt"
for FORMAT in pdf svg mid musicxml gp gp5 ly mp4 wav tab abc krn mei mscz mscx pae jianpu $EXTRA_FORMATS; do
	check "export $FORMAT" run "$SONG" -o "$OUT/song.$FORMAT"
	check "$FORMAT is not empty" test -s "$OUT/song.$FORMAT"
done
check "PDF" sh -c "head -c 4 '$OUT/song.pdf' | grep -q %PDF"
check "MIDI" sh -c "head -c 4 '$OUT/song.mid' | grep -q MThd"
# without instruments, sound would only contain zeros
check "WAV is not silent" sh -c "test $(tail -c 200000 "$OUT/song.wav" | LC_ALL=C tr -d '\000' | wc -c) -gt 50000"
check "MP4" sh -c "head -c 8 '$OUT/song.mp4' | grep -q ftyp"
check "linear video of one track, with options" run "$SONG" -o "$OUT/linear.mp4" --layout=linear --track 1 --zoom=1.5 --size 640x360 --show-score=false --chord-diagram false --count-in true
check "invalid video option is refused" refused "$SONG" -o "$OUT/a.pdf" -o "$OUT/a.mp4" --layout=round --force
check "video is not written after an error" test ! -e "$OUT/a.mp4"
rm -f "$OUT/a.pdf"
check "several files" run "$SONG" "$OUT/song.gp5" --output-format ly --force
check "existing file is not overwritten" refused "$SONG" -o "$OUT/song.pdf"
check "unknown format is refused" refused "$SONG" -o "$OUT/song.unknown"
check "unknown option is refused" refused "$SONG" -o "$OUT/a.pdf" --unknown
check "missing file is refused" refused "$OUT/missing.tg" -o "$OUT/a.pdf"
check "invalid tuning is refused" refused "$SONG" -o "$OUT/a.pdf" --tuning E2,H3
check "nothing is written after an error" test ! -e "$OUT/a.pdf"

pitches() { tr -d ' \t\n' < "$1" | grep -o '<pitch>.*</pitch>' | sed 's/<\/pitch>.*<pitch>/ /g' | head -c 2000; }
check "transpose up" run "$SONG" -o "$OUT/up.tg" --transpose 2 --tempo 50
check "transpose down" run "$OUT/up.tg" -o "$OUT/down.musicxml" --transpose -2 --tempo 200
check "same notes after both" test "$(pitches "$OUT/song.musicxml")" = "$(pitches "$OUT/down.musicxml")"
check "transposed notes" run "$OUT/up.tg" -o "$OUT/up.musicxml"
check "notes are transposed" sh -c "! cmp -s '$OUT/up.musicxml' '$OUT/song.musicxml'"
for FORMAT in ly abc krn mei mscz mscx pae jianpu; do
	check "import $FORMAT" run "$OUT/song.$FORMAT" -o "$OUT/$FORMAT.musicxml"
	check "same notes in $FORMAT" test "$(pitches "$OUT/song.musicxml")" = "$(pitches "$OUT/$FORMAT.musicxml")"
done
echo "$CHECKS checks, $FAILURES failures"
[ $FAILURES -eq 0 ]
