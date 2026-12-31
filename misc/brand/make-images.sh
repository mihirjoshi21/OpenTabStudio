#!/bin/sh
# Makes all images of the brand from the SVG files of this directory, and copies them where they are used (macOS only).
set -e
HERE=$(cd "$(dirname "$0")"; pwd); cd "$HERE/../.."
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
swiftc -O -o "$TMP/render" "$HERE/render.swift"
draw() { "$TMP/render" "$HERE/$1.svg" "$2" "$3" "${4:-$3}" $5; }
RES=desktop/build-scripts/common-resources

draw logo "$TMP/icon.png" 96
draw splash "$TMP/splash.png" 500 300
for DIR in desktop/TuxGuitar/share/skins/* desktop/TuxGuitar/src-skins/Breeze/TuxGuitar desktop/TuxGuitar/src-skins/Symbolic/TuxGuitar \
	desktop/TuxGuitar/src-skins/Oxygen/Oxygen/copy desktop/TuxGuitar/src-skins/Oxygen/Oxygen-dark/copy; do
	cp "$TMP/icon.png" "$TMP/splash.png" "$DIR/"
done
for DIR in share/skins/Oxygen share/skins/Oxygen-dark src-skins/Oxygen/Oxygen/copy src-skins/Oxygen/Oxygen-dark/copy; do
	draw logo "desktop/TuxGuitar/$DIR/about_description.png" 64
done
cp "$TMP/icon.png" $RES/common-linux/share/pixmaps/tuxguitar.png
cp "$TMP/icon.png" desktop/TuxGuitar-synth-lv2/src/main/cxx/tuxguitar-synth-lv2.png

# Android
draw logo-small android/TuxGuitar-android/res/drawable-mdpi/ic_launcher.png 48
draw logo android/TuxGuitar-android/res/drawable-hdpi/ic_launcher.png 72
draw logo android/TuxGuitar-android/res/drawable-xhdpi/ic_launcher.png 96
draw logo android/TuxGuitar-android/res/drawable-xxhdpi/ic_launcher.png 144
draw logo fastlane/metadata/android/en-US/images/icon.png 512

# macOS
for NAME in icon tgdoc; do
	SET="$TMP/$NAME.iconset"; mkdir "$SET"
	for SIZE in 16 32 128 256 512; do for SCALE in 1 2; do
		PIXELS=$((SIZE * SCALE)); FILE="$SET/icon_${SIZE}x$SIZE.png"; [ $SCALE = 2 ] && FILE="$SET/icon_${SIZE}x$SIZE@2x.png"
		if [ $NAME = tgdoc ]; then draw document "$FILE" $PIXELS
		elif [ $PIXELS -le 32 ]; then draw logo-small "$FILE" $PIXELS $PIXELS "$(echo "$PIXELS / 16" | bc -l)"
		else draw logo "$FILE" $PIXELS $PIXELS "$(echo "$PIXELS * 100 / 1024" | bc -l)"; fi
	done; done
	iconutil -c icns -o $RES/common-macosx/Contents/Resources/$NAME.icns "$SET"
done

# Windows
WIN=$RES/common-windows-installer-icons
draw logo-small $WIN/TG_logo_48x48.png 48
cp "$TMP/splash.png" $WIN/TG_splash_500x300.png
draw side $WIN/TG_logo_163x314.png 163 314
for SIZE in 16 24 32 48; do draw logo-small "$TMP/ico_$SIZE.png" $SIZE; draw uninstall "$TMP/un_$SIZE.png" $SIZE; done
for SIZE in 64 96; do draw logo "$TMP/ico_$SIZE.png" $SIZE; draw uninstall "$TMP/un_$SIZE.png" $SIZE; done
python3 - "$TMP" $WIN/TG_icon_install.ico $WIN/TG_icon_uninstall.ico $RES/common-windows/dist/tuxguitar.ico <<'EOT'
import struct, sys
def ico(prefix, output):
	sizes = [96, 64, 48, 32, 24, 16]
	images = [open(f"{sys.argv[1]}/{prefix}_{size}.png", "rb").read() for size in sizes]
	header = struct.pack("<HHH", 0, 1, len(sizes)); position = 6 + 16 * len(sizes)
	for size, image in zip(sizes, images):
		header += struct.pack("<BBBBHHII", size, size, 0, 0, 1, 32, len(image), position); position += len(image)
	open(output, "wb").write(header + b"".join(images))
ico("ico", sys.argv[2]); ico("un", sys.argv[3]); ico("ico", sys.argv[4])
EOT
