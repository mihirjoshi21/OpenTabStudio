#!/bin/sh
# Compares the web version with a usual Java machine: opening, saving, editing and playing of all files of a folder.
# test/compare.sh <folder of files>, after: mvn clean package
set -e
FILES=$(cd "$1" && pwd)
cd "$(dirname "$0")/.."
OUT=target/compare
REPO=${MAVEN_REPO:-$HOME/.m2/repository}
rm -rf $OUT && mkdir -p $OUT/source/app/opentabstudio/web $OUT/source/app/tuxguitar/app/ui $OUT/classes
# the libraries of the application instead of the small ones of the page
CP=$(find "$REPO/org/apache/commons/commons-compress" "$REPO/commons-io/commons-io" "$REPO/org/apache/commons/commons-lang3" -name '*.jar' ! -name '*sources*' ! -name '*1.28*' | sort -r | tr '\n' ':')
for c in Editor Json Playback SongFile; do cp src/main/java/app/opentabstudio/web/$c.java $OUT/source/app/opentabstudio/web/; done
cp src/shim/java/app/tuxguitar/app/ui/TGApplication.java $OUT/source/app/tuxguitar/app/ui/
SOURCES=$(sed -n 's#.*<source>${\(common\|desktop\)}\(.*\)</source>.*#../\1\2#p; s#.*<source>${common}\(.*\)</source>.*#../common\1#p; s#.*<source>${desktop}\(.*\)</source>.*#../desktop\1#p' pom.xml | tr '\n' ':')
javac -nowarn -d $OUT/classes -cp "$CP" -sourcepath "$SOURCES$OUT/source" test/Compare.java 2>&1 | grep -v '^Note' || true
node test/engine.mjs target/site "$FILES" $OUT/commands.txt $OUT/web.txt
java -cp "$OUT/classes:$CP" Compare "$FILES" $OUT/commands.txt $OUT/java.txt | sort > $OUT/notes.txt
echo "results: $(wc -l < $OUT/web.txt), different: $(diff $OUT/web.txt $OUT/java.txt | grep -c '^<' || true), notes: $(wc -l < $OUT/notes.txt)"
