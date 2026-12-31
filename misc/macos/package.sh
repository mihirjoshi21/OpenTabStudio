#!/bin/sh
# Makes the macOS download (Apple silicon) from an application built with Maven.
# usage: package.sh <application built by Maven> <output directory>
# The result contains a Java runtime, and a sound font whose licence is known. It is not signed by a registered
# Apple developer, so macOS asks for a confirmation the first time it is opened.
set -e
HERE=$(cd "$(dirname "$0")"; pwd); ROOT=$(cd "$HERE/../.."; pwd)
SRC=$(cd "$1"; pwd); mkdir -p "$2"; OUT=$(cd "$2"; pwd)
VERSION=$(sed -n 's/.*String VERSION = "\(.*\)".*/\1/p' "$ROOT/desktop/TuxGuitar/src/app/tuxguitar/app/ui/TGApplication.java")
[ -n "$VERSION" ]
CACHE="$OUT/downloads"; WORK="$OUT/work"; mkdir -p "$CACHE"; rm -rf "$WORK"; mkdir -p "$WORK"

JDK_URL="https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21.1%2B2/OpenJDK17U-jdk_aarch64_mac_hotspot_17.0.21.1_2.tar.gz"
JDK_SHA=2a88ccb044a8fb00957be93245da6357c11b55717511509d147cbcc5d93b2109
FONT_URL="https://deb.debian.org/debian/pool/main/f/fluid-soundfont/fluid-soundfont_3.1.orig.tar.gz"
FONT_SHA=2621acaa1c78e4abdb24bdd163230cc577e61276936d6aa6e3180582142f0343

download() { # url, sha256, file
	[ -f "$CACHE/$3" ] || curl -fsSL -o "$CACHE/$3" "$1"
	echo "$2  $CACHE/$3" | shasum -a 256 -c -
}
download "$JDK_URL" $JDK_SHA jdk.tar.gz
download "$FONT_URL" $FONT_SHA fluid-soundfont.tar.gz

APP="$WORK/OpenTabStudio.app"; CONTENTS="$APP/Contents"; FILES="$CONTENTS/Resources/app"
mkdir -p "$CONTENTS/MacOS"
cp -R "$SRC/Contents/Resources" "$CONTENTS/Resources"
cp -R "$SRC/Contents/MacOS" "$FILES"
cp "$SRC/Contents/Info.plist" "$CONTENTS/Info.plist"

# program started by macOS
cc -O2 -Wall -arch arm64 -mmacosx-version-min=11.0 -o "$CONTENTS/MacOS/OpenTabStudio" "$HERE/launcher.c"
PLIST="$CONTENTS/Info.plist"
plutil -replace CFBundleExecutable -string OpenTabStudio "$PLIST"
plutil -replace CFBundleShortVersionString -string "$VERSION" "$PLIST"
plutil -replace CFBundleVersion -string "$VERSION" "$PLIST"
plutil -replace CFBundleGetInfoString -string "OpenTabStudio $VERSION" "$PLIST"
plutil -replace LSMinimumSystemVersion -string 11.0 "$PLIST"
sed -i '' "s/9\.99-SNAPSHOT/$VERSION/" "$FILES/share/help/init.js"

# Java runtime
mkdir "$WORK/jdk"; tar xzf "$CACHE/jdk.tar.gz" -C "$WORK/jdk"
JDK=$(echo "$WORK"/jdk/*/Contents/Home)
"$JDK/bin/jlink" --add-modules java.desktop,java.logging,java.management,java.naming,java.net.http,java.prefs,java.sql,java.xml,jdk.charsets,jdk.crypto.ec,jdk.localedata,jdk.unsupported \
	--strip-debug --no-man-pages --no-header-files --output "$FILES/jre"

# sound font: the licence of Magic Sound Font is not known
tar xzf "$CACHE/fluid-soundfont.tar.gz" -C "$WORK"
FONT="$FILES/share/soundfont"; rm -rf "$FONT"; mkdir "$FONT"
cp "$WORK/fluid-soundfont-3.1/FluidR3_GM.sf2" "$FONT/"
cp "$WORK/fluid-soundfont-3.1/COPYING" "$FONT/FluidR3-COPYING.txt"
cp "$WORK/fluid-soundfont-3.1/README" "$FONT/FluidR3-README.txt"
chmod 644 "$FONT"/*
sed -i '' 's/MagicSFver2/FluidR3_GM/' "$FILES/dist/tuxguitar-jsa.cfg"
sed -i '' '/^\* Magic Sound Font/d' "$FILES/doc/README.md"
sed -i '' 's/"Magic Sound Font 2\.0"\.</"FluidR3 GM".</' "$FILES/share/help/tools_install_conf.html"
mkdir "$WORK/cfg"; (cd "$WORK/cfg"
	JAR="$FILES/share/plugins/tuxguitar-synth-gervill.jar"
	unzip -q "$JAR" tuxguitar-synth-gervill.cfg
	sed -i '' 's/MagicSFver2/FluidR3_GM/' tuxguitar-synth-gervill.cfg
	"$JDK/bin/jar" uf "$JAR" tuxguitar-synth-gervill.cfg)
if grep -rl MagicSFver2 "$FILES/dist" "$FILES/share/soundfont" "$WORK/cfg"; then echo "former sound font is still used"; exit 1; fi

# licences
unzip -q "$FILES/lib/swt.jar" about.html 'about_files/*' -d "$FILES/doc/swt-license"
cat > "$FILES/doc/JAVA-RUNTIME.txt" <<EOT
The jre directory is a reduced Java runtime, made from Eclipse Temurin (OpenJDK).
License: GNU General Public License version 2, with the Classpath Exception. See jre/legal.
Binary and source code: https://github.com/adoptium/temurin17-binaries/releases/tag/jdk-17.0.21.1%2B2
EOT

# signature without identity: Apple silicon does not start unsigned programs
xattr -cr "$APP"
find "$FILES" -type f \( -name '*.dylib' -o -name '*.jnilib' -o -perm +111 \) | while read -r F; do
	if file -b "$F" | grep -q Mach-O; then codesign --force --sign - "$F"; fi
done
codesign --force --sign - "$APP"
codesign --verify --deep --strict "$APP"

# disk image
NAME="OpenTabStudio-$VERSION-macos-arm64"
mkdir "$WORK/dmg"; mv "$APP" "$WORK/dmg/"; ln -s /Applications "$WORK/dmg/Applications"
rm -f "$OUT/$NAME.dmg"
hdiutil create -quiet -volname "OpenTabStudio $VERSION" -srcfolder "$WORK/dmg" -fs HFS+ -format UDZO "$OUT/$NAME.dmg"
rm -rf "$WORK/jdk" "$WORK/fluid-soundfont-3.1"
(cd "$OUT"; shasum -a 256 "$NAME.dmg" | tee "$NAME.dmg.sha256")
