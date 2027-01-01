#!/bin/sh
# Makes OpenTabStudio.sf2, the sound font of the application: FluidR3 GM (MIT licence), with the nylon, jazz, clean and
# distorted guitars of FreePats (CC0, public domain). Needs a JDK (17 or later), curl, and 7z or bsdtar.
# usage: make.sh [output directory] [directory of downloads, kept for the next time]
# Without arguments, the font is made where the builds of the application take it from.
set -e
HERE=$(cd "$(dirname "$0")"; pwd)
OUT=${1:-"$HERE/../../desktop/TuxGuitar-resources/resources/soundfont"}; mkdir -p "$OUT"; OUT=$(cd "$OUT"; pwd)
CACHE=${2:-"${XDG_CACHE_HOME:-$HOME/.cache}/opentabstudio/soundfont"}; mkdir -p "$CACHE"; CACHE=$(cd "$CACHE"; pwd)
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
FREEPATS="https://github.com/freepats"

download() { # url, sha256, name
	[ -f "$CACHE/$3" ] || { curl -fsSL -o "$CACHE/$3.part" "$1"; mv "$CACHE/$3.part" "$CACHE/$3"; }
	if command -v sha256sum > /dev/null; then echo "$2  $CACHE/$3" | sha256sum -c -; else echo "$2  $CACHE/$3" | shasum -a 256 -c -; fi
}
guitar() { # url, sha256, name
	download "$1" "$2" "$3.7z"
	mkdir "$WORK/$3"
	if command -v 7z > /dev/null; then 7z x -bd -y -o"$WORK/$3" "$CACHE/$3.7z" > /dev/null
	elif command -v bsdtar > /dev/null; then bsdtar xf "$CACHE/$3.7z" -C "$WORK/$3"
	else tar xf "$CACHE/$3.7z" -C "$WORK/$3"; fi
	find "$WORK/$3" -name '*.sf2' -exec mv {} "$WORK/$3.sf2" \;
	[ -f "$WORK/$3.sf2" ]
}

download "https://deb.debian.org/debian/pool/main/f/fluid-soundfont/fluid-soundfont_3.1.orig.tar.gz" \
	2621acaa1c78e4abdb24bdd163230cc577e61276936d6aa6e3180582142f0343 fluid-soundfont.tar.gz
tar xzf "$CACHE/fluid-soundfont.tar.gz" -C "$WORK"
guitar "https://freepats.zenvoid.org/Guitar/SpanishClassicalGuitar/SpanishClassicalGuitar-SF2-20190618.7z" \
	8c192f1fc640a553199a4a43a17ae12354a6a05e3d6aad79bd43b5d29314ff51 nylon
guitar "$FREEPATS/electric-guitar-FSBS-jazz/releases/download/2026-08-07/EGuitarFSBS-jazz-bridge-small-SF2-20260807.7z" \
	d2090931a0339ba6b60c6713bc6d701393d3a420c20e56ad69a8d50de645135d jazz
guitar "$FREEPATS/electric-guitar-FSBS-clean/releases/download/2026-08-07/EGuitarFSBS-clean-bridge-small-SF2-20260807.7z" \
	bcea7d4c92a1cc6a26e545a218b34e59037d4bab6cf0fce24396428e6934d69c clean
guitar "$FREEPATS/electric-guitar-FSBS-dist2/releases/download/2022-09-11/EGuitarFSBS-dist2-SF2-20220911.7z" \
	0ed99135d955940c1200e09ca9e36e261dfebbe8767ae58da6f298fe29fdd146 distortion

# instrument number (General MIDI, from 0) : change of volume in dB : file
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -Xmx3g --add-exports java.desktop/com.sun.media.sound=ALL-UNNAMED "$HERE/MakeFont.java" \
	"$WORK/fluid-soundfont-3.1/FluidR3_GM.sf2" "$OUT/OpenTabStudio.sf2" \
	"24:0:$WORK/nylon.sf2" "26:-4:$WORK/jazz.sf2" "27:0:$WORK/clean.sf2" "30:0:$WORK/distortion.sf2" 2> "$WORK/errors" || { cat "$WORK/errors"; exit 1; }
cp "$WORK/fluid-soundfont-3.1/COPYING" "$OUT/FluidR3-COPYING.txt"
cp "$WORK/fluid-soundfont-3.1/README" "$OUT/FluidR3-README.txt"
chmod 644 "$OUT"/*
