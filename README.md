<img src="misc/brand/logo.svg" width="112" alt="OpenTabStudio logo">

# OpenTabStudio

OpenTabStudio is an open source multitrack tablature editor and player written in Java.

It is a fork of [TuxGuitar](https://github.com/helge17/tuxguitar), and is not affiliated with it. Please do not report problems of this version to the TuxGuitar project.

## Why use it

OpenTabStudio does everything TuxGuitar does, and adds what many users were asking for:

- **It solves 67 open issues of TuxGuitar**: bugs and feature requests, [listed below](#tuxguitar-issues-solved-here).
- **It saves Guitar Pro 7/8 files** (`.gp`), and opens or saves MusicXML, MuseScore, ABC, MEI and more.
- **It plays along with a recording**: add an MP3 to a song, synchronize it with the score, slow it down without changing its pitch.
- **It has an amp and pedals for each track**: distortion, speaker cabinets, chorus, delay, reverb and more, with 18 presets from clean to metal.
- **It exports songs as videos** (`.mp4`), with score, tablature, fretboard, chords and sound.
- **It is free and open source**.

## Use it online

**[opentabstudio.pages.dev](https://opentabstudio.pages.dev)**: nothing to install, free, no account and no ads. It opens, edits, plays and saves tablature in the browser, and songs stay on your device. It does not have all the functions of the application.

## Download

**macOS (Apple silicon: M1 or later, macOS 11 or later)**: [download the latest version](https://github.com/mihirjoshi21/OpenTabStudio/releases/latest)

1. Open the `.dmg` file, and drag OpenTabStudio to Applications.
2. Open OpenTabStudio. macOS says that it cannot check the application, because it is not signed by a registered Apple developer. Close this message.
3. Open System Settings > Privacy & Security, scroll down, and click Open Anyway. This is only needed once.

Java is included. There is no download for Intel Macs, Windows, Linux and Android yet: [build it](#build-and-test) from source code.

## What is added to TuxGuitar

**Notation**
- Dynamics, crescendo and decrescendo, fermatas, slurs, ottava, sustain pedal, let ring and palm mute lines
- Mordents, turns, slides in and out, tapping, golpe, dead slap, pick scrape, wah, rasgueado, tenuto, wide vibrato, fade-out, volume swell
- Light and medium palm mute, fingering of both hands, capo, cautionary accidentals
- Coda, segno, D.C., D.S. and Fine, followed by the player
- Four voices per track, nested tuplets, slash notation, numbered notation (Jianpu)

**Display**
- Score or tablature hidden for each track, real pitch on the score when a capo is used, clef at any position
- First string at the bottom, a color for each string, letters for drums, colors of notes and backgrounds
- Dark sheet for dark skins, sharp icons on Retina screens

**Playback and practice**
- Loop button, playback of the selected beats only, tempo in percent, tempo tapper
- Master volume, metronome volume, audio or MIDI output for each instrument
- Volume and pan automation, tempo changes inside a measure, gradual and decimal tempo
- Audio track (MP3, Ogg, WAV, AIFF), synchronized with the score

**Amp and pedal effects** (menu Track > Amp and Pedal Effects, or the FX button of a track)
- Noise gate, compressor, distortion and fuzz, amp tone, speaker cabinet, phaser, chorus, tremolo, delay and reverb
- 18 presets: clean, funk, blues, rock, metal, surf, ambient and others. Each value can be changed while the song is played
- Your own speaker cabinet (impulse response, WAV), and your own amp capture (`.nam`, only in the application)
- Saved in `.tg` files, heard in exported sounds, and the same in the application and online

**Files**
- Guitar Pro 7/8 export (`.gp`), and a more complete import
- MusicXML import, and a more complete export
- MuseScore, ABC, MEI, Humdrum, Plaine & Easie and Jianpu import and export, LilyPond import
- Text tablature import, and rhythm in exported ones
- Video export (`.mp4`), metronome and count in in audio exports
- MIDI export with one track for each effect or for each drum
- Command line: convert, transpose, change tuning or tempo, export audio and video without opening a window

**Editing**
- Command palette, note entry with a MIDI keyboard or guitar, notes written on the score with the keyboard
- Half time and double time, clean up of ties, new tuning for all tracks at once, manual width of measures

**Android**
- Score without tablature, notes added with a tap on the score, pick and brush strokes in 3 taps

## TuxGuitar issues solved here

These issues were open in TuxGuitar on 31 December 2026.

<details>
<summary><b>Playback</b> (12)</summary>

- [#77](https://github.com/helge17/tuxguitar/issues/77) First note of a measure is not played when playback starts on it
- [#441](https://github.com/helge17/tuxguitar/issues/441) Simple loop button
- [#446](https://github.com/helge17/tuxguitar/issues/446) Metronome in exported audio files
- [#510](https://github.com/helge17/tuxguitar/issues/510) Audio output for some tracks, MIDI output for others
- [#631](https://github.com/helge17/tuxguitar/issues/631) Play only the selected notes
- [#633](https://github.com/helge17/tuxguitar/issues/633) Master volume
- [#658](https://github.com/helge17/tuxguitar/issues/658) Playback line across all tracks
- [#726](https://github.com/helge17/tuxguitar/issues/726) Tempo tapper
- [#735](https://github.com/helge17/tuxguitar/issues/735) Audio recording in a song (one per song)
- [#839](https://github.com/helge17/tuxguitar/issues/839) Tempo in percent
- [#1095](https://github.com/helge17/tuxguitar/issues/1095) Grace notes sound strange
- [#1151](https://github.com/helge17/tuxguitar/issues/1151) Volume of the metronome

</details>

<details>
<summary><b>Notation and display</b> (27)</summary>

- [#202](https://github.com/helge17/tuxguitar/issues/202) Line breaks, print of all tracks
- [#212](https://github.com/helge17/tuxguitar/issues/212) Clef at any position
- [#249](https://github.com/helge17/tuxguitar/issues/249) More than two voices
- [#255](https://github.com/helge17/tuxguitar/issues/255) Levels of palm mute
- [#268](https://github.com/helge17/tuxguitar/issues/268) Fermatas
- [#340](https://github.com/helge17/tuxguitar/issues/340) Grace note on another string
- [#440](https://github.com/helge17/tuxguitar/issues/440) Colors of notes and backgrounds
- [#461](https://github.com/helge17/tuxguitar/issues/461) Fretboard: fret numbers and bends
- [#466](https://github.com/helge17/tuxguitar/issues/466) Length of fade in and fade out
- [#588](https://github.com/helge17/tuxguitar/issues/588) Dynamics on the score
- [#640](https://github.com/helge17/tuxguitar/issues/640) Bend held from a string already bent
- [#651](https://github.com/helge17/tuxguitar/issues/651) Slurs
- [#687](https://github.com/helge17/tuxguitar/issues/687) Hammer-on and pull-off on the score
- [#713](https://github.com/helge17/tuxguitar/issues/713) Glissando: legato slides, lines across bar lines
- [#752](https://github.com/helge17/tuxguitar/issues/752) Articulations applied to the whole chord
- [#818](https://github.com/helge17/tuxguitar/issues/818) Letters for drums in the tablature
- [#874](https://github.com/helge17/tuxguitar/issues/874) First string at the bottom, color of each string
- [#915](https://github.com/helge17/tuxguitar/issues/915) Stems drawn over notes in the tablature
- [#925](https://github.com/helge17/tuxguitar/issues/925) Numbered notation (Jianpu)
- [#1032](https://github.com/helge17/tuxguitar/issues/1032) Palm mute and staccato on the same note
- [#1065](https://github.com/helge17/tuxguitar/issues/1065) Capo
- [#1153](https://github.com/helge17/tuxguitar/issues/1153) Overlapping and truncated texts
- [#1190](https://github.com/helge17/tuxguitar/issues/1190) Slash notation
- [#1212](https://github.com/helge17/tuxguitar/issues/1212) Dark sheet
- [#1254](https://github.com/helge17/tuxguitar/issues/1254) Real pitch on the score with a capo
- [#1256](https://github.com/helge17/tuxguitar/issues/1256) Tablature hidden for each track
- [#1276](https://github.com/helge17/tuxguitar/issues/1276) Notation rendering: score or tablature for each track

</details>

<details>
<summary><b>Editing</b> (9)</summary>

- [#188](https://github.com/helge17/tuxguitar/issues/188) New tuning for all tracks at once
- [#485](https://github.com/helge17/tuxguitar/issues/485) Clean up of ties
- [#541](https://github.com/helge17/tuxguitar/issues/541) Notes written on the score with the keyboard
- [#589](https://github.com/helge17/tuxguitar/issues/589) New track with its instrument in one step
- [#650](https://github.com/helge17/tuxguitar/issues/650) Fingering, also in .gp4 and .gp5 files
- [#691](https://github.com/helge17/tuxguitar/issues/691) Colors of new tracks
- [#1020](https://github.com/helge17/tuxguitar/issues/1020) More shortcuts to move the cursor
- [#1158](https://github.com/helge17/tuxguitar/issues/1158) Time signature of new measures
- [#1171](https://github.com/helge17/tuxguitar/issues/1171) Half time and double time

</details>

<details>
<summary><b>Files</b> (8)</summary>

- [#145](https://github.com/helge17/tuxguitar/issues/145) Video export
- [#205](https://github.com/helge17/tuxguitar/issues/205) MIDI files of type 0: one track for each channel
- [#289](https://github.com/helge17/tuxguitar/issues/289) Symbols missing in MusicXML export
- [#472](https://github.com/helge17/tuxguitar/issues/472) Repeat endings of TablEdit files
- [#617](https://github.com/helge17/tuxguitar/issues/617) Command line
- [#620](https://github.com/helge17/tuxguitar/issues/620) More file formats
- [#843](https://github.com/helge17/tuxguitar/issues/843) MIDI export: one track for each effect
- [#844](https://github.com/helge17/tuxguitar/issues/844) MIDI export: one track for each drum

</details>

<details>
<summary><b>macOS and user interface</b> (9)</summary>

- [#116](https://github.com/helge17/tuxguitar/issues/116) Recent files cannot be opened again on macOS
- [#121](https://github.com/helge17/tuxguitar/issues/121) JavaFX: only triplets were available
- [#336](https://github.com/helge17/tuxguitar/issues/336) JavaFX: files opened from the Finder
- [#353](https://github.com/helge17/tuxguitar/issues/353) Scrolling with the middle button
- [#610](https://github.com/helge17/tuxguitar/issues/610) Settings in the application menu
- [#611](https://github.com/helge17/tuxguitar/issues/611) JavaFX: shortcut moved a note by several strings
- [#836](https://github.com/helge17/tuxguitar/issues/836) PDF printing failed without a message
- [#878](https://github.com/helge17/tuxguitar/issues/878) Blurry icons on Retina screens
- [#1104](https://github.com/helge17/tuxguitar/issues/1104) Missing mute and solo icons

</details>

<details>
<summary><b>Android</b> (2)</summary>

- [#1149](https://github.com/helge17/tuxguitar/issues/1149) Pick strokes in fewer taps
- [#1206](https://github.com/helge17/tuxguitar/issues/1206) Editing on the score, tablature hidden

</details>

## Build and test

To build the application from source code, refer to the [INSTALL.md](INSTALL.md) file: names of files and directories are the ones of TuxGuitar.

The macOS version (Apple silicon, SWT) is the one tested in full with these changes. The JavaFX version had a shorter test, and the Android app was tried by hand in an emulator. Windows and Linux versions were not tested.

```sh
# sound font: downloads about 260 MB the first time. Without it, the application has very simple sounds
misc/soundfont/make.sh

# unit tests, and application
cd desktop/build-scripts/tuxguitar-macosx-swt-cocoa
mvn -e clean verify -P native-modules

# end-to-end tests: they operate the packaged application
desktop/e2e/run.sh <application directory>/Contents/MacOS <output directory>

# macOS download, with Java included
misc/macos/package.sh <application directory> <output directory>
```

## License

OpenTabStudio is released under the GNU Lesser General Public License.

OpenTabStudio is a modified version of TuxGuitar, whose authors keep their copyright (see [AUTHORS](AUTHORS)):

Copyright (C) 2005-2022 Julián Casadesús
              2023-2025 guiv42, helge17

Modifications: Copyright (C) 2026 OpenTabStudio contributors. Modified files have a notice with the date, or are listed in [CHANGES](CHANGES).

## Third party products

OpenTabStudio includes the following third party products:

* SWT version: SWT (Standard Widget Toolkit): https://www.eclipse.org/swt/
* JFX version: JavaFX (Java client application platform): https://openjfx.io/
* Gervill (Java Software Synthesizer)
* MP3SPI, JLayer, VorbisSPI, JOrbis, Tritonus (MP3 and Ogg decoding, LGPL): https://github.com/pdudits/soundlibs
* iText (Free Java-PDF library): https://itextpdf.com/
* FluidR3 GM sound font, by Frank Wen (MIT license)
* Guitars of the FreePats project (public domain, CC0): https://freepats.zenvoid.org/
* Eclipse Temurin Java runtime (macOS download, GPL version 2 with Classpath Exception): https://adoptium.net/
