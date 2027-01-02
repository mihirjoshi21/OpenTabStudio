# OpenTabStudio in a browser

The Java code of OpenTabStudio as one JavaScript file: songs are read, written, edited, drawn and prepared for playing by the same classes as on a computer or a phone. [TeaVM](https://teavm.org) translates them. Nothing is sent to a server.

## Build

It needs a JDK 17 and Maven:

	mvn clean package
	python3 -m http.server -d target/site 8080

This makes `target/site/opentabstudio.js`, `target/site/effects-engine.js` (amplifier and pedals, a module for an AudioWorklet, see `EffectsWorklet.java`), and a small example page which opens a song, draws it and saves it. Add `-Dminify=false` for JavaScript which can be read.

A web site which uses `opentabstudio.js` works with your own build of it: replace this file with yours.

## Use

Call `main()` once, then the functions are in `window.OpenTabStudio`: `open`, `save`, `run` (all commands of the editor), `state`, `info`, `show`, `paint`, `click`, `prepare` (notes to play), `print`, `effects` (describes settings of effects) and `checkCabinet`. They are described in `WebPage.java`, commands are in `Editor.java`. See `src/main/page/example.js`.

- Reads Guitar Pro 1 to 8, TuxGuitar, MIDI, MusicXML, Power Tab, TablEdit and text files
- Writes TuxGuitar, Guitar Pro 3, 4, 5 and 7/8, MIDI, MusicXML, text and LilyPond files

## Test

It needs Node.js 22 and Chrome. Opens, plays, saves and edits all songs of a folder in Java and in the browser, and compares the results:

	test/compare.sh <folder with songs>

## Files

- `src/main/java`: song editor, drawing and playing order
- `src/shim/java`: small versions of Java classes which TeaVM does not have (XML, zip)

The licence is the one of OpenTabStudio, LGPL 2.1.
