# OpenTabStudio

OpenTabStudio is an open source multitrack tablature editor and player written in Java.

It is a fork of [TuxGuitar](https://github.com/helge17/tuxguitar), and is not affiliated with it. Please do not report problems of this version to the TuxGuitar project.

## What is added to TuxGuitar

**Notation**
- Dynamics, crescendo and decrescendo, fermatas, slurs, ottava, sustain pedal, let ring and palm mute lines
- Mordents, turns, slides in and out, tapping, golpe, dead slap, pick scrape, wah, rasgueado, tenuto, wide vibrato, fade-out, volume swell
- Fingering of both hands, capo, cautionary accidentals
- Coda, segno, D.C., D.S. and Fine, followed by the player
- Four voices per track, nested tuplets, slash notation, numbered notation (Jianpu)

**Playback**
- Volume and pan automation, tempo changes inside a measure, gradual and decimal tempo
- Audio track (MP3, Ogg, WAV, AIFF), synchronized with the score, which can be slowed down without changing its pitch

**Files**
- Guitar Pro 7/8 export (`.gp`), and a more complete import
- MusicXML import, and a more complete export
- Text tablature import, and rhythm in exported ones

**Editing**
- Command palette, note entry with a MIDI keyboard or guitar, manual width of measures

## Build and test

There is no installation package yet. To build the application from source code, refer to the [INSTALL.md](INSTALL.md) file: names of files and directories are the ones of TuxGuitar.

Only the macOS version (Apple silicon, SWT) was built and tested with these changes.

```sh
# unit tests, and application
cd desktop/build-scripts/tuxguitar-macosx-swt-cocoa
mvn -e clean verify -P native-modules

# end-to-end tests: they operate the packaged application
desktop/e2e/run.sh <application directory>/Contents/MacOS <output directory>
```

## License

OpenTabStudio is released under the GNU Lesser General Public License.

OpenTabStudio is a modified version of TuxGuitar, whose authors keep their copyright (see [AUTHORS](AUTHORS)):

Copyright (C) 2005-2022 Julián Casadesús
              2023-2025 guiv42, helge17

## Third party products

OpenTabStudio includes the following third party products:

* SWT version: SWT (Standard Widget Toolkit): https://www.eclipse.org/swt/
* JFX version: JavaFX (Java client application platform): https://openjfx.io/
* Gervill (Java Software Synthesizer)
* MP3SPI, JLayer, VorbisSPI, JOrbis, Tritonus (MP3 and Ogg decoding, LGPL): https://github.com/pdudits/soundlibs
* iText (Free Java-PDF library): https://itextpdf.com/
* Magic Sound Font v2.0 - Contributed by Dennis Deutschmann
