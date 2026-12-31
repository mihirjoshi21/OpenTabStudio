package app.tuxguitar.io.musicxml;

import static app.tuxguitar.io.musicxml.MusicXMLDocument.child;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.children;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.integer;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.number;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.w3c.dom.Element;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.helpers.TGFretFinder;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGLyric;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGPickStroke;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGStroke;
import app.tuxguitar.song.models.TGText;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.song.models.effects.TGEffectTremoloPicking;
import app.tuxguitar.song.models.effects.TGEffectTrill;

/**
 * Reads one part. It gives one track per staff.
 * If one of the staves is a tablature, other ones display the same notes: there is only one track.
 */
class MusicXMLPartParser {

	private static final long TOLERANCE = TGDuration.WHOLE_PRECISE_DURATION / 512;
	private static final long SHORTEST = TGDuration.WHOLE_PRECISE_DURATION / TGDuration.SHORTEST;
	private static final int MAX_TIED_NOTES = 4;
	private static final int[] GUITAR = {64, 59, 55, 50, 45, 40};
	private static final int[] GUITAR_7 = {64, 59, 55, 50, 45, 40, 35};
	private static final int[] BASS = {43, 38, 33, 28};
	private static final int USUAL_MAX_FRET = 24;
	private static final String[] STEPS = {"C", "", "D", "", "E", "F", "", "G", "", "A", "", "B"};
	private static final String[] DYNAMICS = {"ppp", "pp", "p", "mp", "mf", "f", "ff", "fff"};

	/** simultaneous notes of one voice */
	private static class Chord {
		private int measure;
		private int staff;
		private String voice;
		private long start;
		private long duration;
		private boolean rest;
		private boolean grace;
		private final List<Note> notes = new ArrayList<Note>();
		private Element element;	// first note, or rest
	}

	private static class Note {
		private int pitch;
		private final List<Element> elements = new ArrayList<Element>();
	}

	/** symbol which is not attached to a note */
	private static class Event {
		private int measure;
		private int staff;
		private long position;
		private Element element;

		private boolean isIn(int trackStaff) {
			return (this.staff == 0 || trackStaff == 0 || this.staff == trackStaff);
		}
	}

	private final TGFactory factory;
	private final TGSongManager manager;
	private final TGSong song;
	private final Element description;
	private final List<Element> measures;

	private final List<Chord> chords = new ArrayList<Chord>();
	private final List<Event> events = new ArrayList<Event>();
	private final TreeSet<Integer> staves = new TreeSet<Integer>();
	private final Map<String, Integer> percussionKeys = new HashMap<String, Integer>();
	private int[] tuning;
	private int capo;
	private int tablatureStaff;	// 0: no tablature
	private boolean percussion;
	private int program;

	MusicXMLPartParser(TGFactory factory, TGSongManager manager, TGSong song, Element description, List<Element> measures) {
		this.factory = factory;
		this.manager = manager;
		this.song = song;
		this.description = description;
		this.measures = measures;
	}

	void parse() {
		this.parseInstruments();
		this.readMeasures();
		this.shiftPickup();
		if (this.tablatureStaff != 0 && this.staves.contains(this.tablatureStaff)) {
			this.mergeStaves();
		}
		if (this.staves.isEmpty()) {
			this.staves.add(1);
		}
		for (int staff : this.staves) {
			this.createTrack(staff);
		}
	}

	private void parseInstruments() {
		boolean first = true;
		for (Element instrument : children(this.description, "midi-instrument")) {
			this.percussion |= (integer(instrument, 0, "midi-channel") == 10);
			if (child(instrument, "midi-unpitched") != null) {
				this.percussionKeys.put(instrument.getAttribute("id"), integer(instrument, 1, "midi-unpitched") - 1);
			}
			if (first) {
				this.program = Math.min(Math.max(integer(instrument, TGChannel.DEFAULT_PROGRAM + 1, "midi-program") - 1, 0), 127);
				first = false;
			}
		}
		if (first) {
			this.program = TGChannel.DEFAULT_PROGRAM;
		}
	}

	// ---- reading

	private void readMeasures() {
		double divisions = (this.measures.isEmpty() ? 1 : MusicXMLParser.getInitialDivisions(this.measures.get(0).getOwnerDocument().getDocumentElement()));
		int transposition = 0;
		for (int m = 0; m < this.measures.size(); m++) {
			long[] position = {0};
			Chord last = null;
			for (Element element : children(this.measures.get(m), null)) {
				String name = element.getNodeName();
				if (name.equals("attributes")) {
					for (Element transpose : children(element, "transpose")) {
						transposition = integer(transpose, 0, "chromatic") + 12 * integer(transpose, 0, "octave-change");
					}
					this.parseStaves(element);
				}
				if (name.equals("note") && child(element, "cue") == null) {
					if (child(element, "chord") == null || last == null) {
						last = this.newChord(element, m, position[0], divisions);
					}
					if (!last.rest) {
						Note note = new Note();
						note.pitch = this.getPitch(element, transposition);
						note.elements.add(element);
						last.notes.add(note);
					}
				} else if (name.equals("direction") || name.equals("harmony") || name.equals("attributes")) {
					Event event = new Event();
					event.measure = m;
					event.staff = integer(element, 0, "staff");
					event.position = Math.max(0, position[0] + Math.round(number(text(element, "offset"), 0) * MusicXMLParser.QUARTER / divisions));
					event.element = element;
					this.events.add(event);
				}
				divisions = MusicXMLParser.move(element, divisions, position);
			}
		}
	}

	private Chord newChord(Element element, int measure, long position, double divisions) {
		Chord chord = new Chord();
		chord.measure = measure;
		chord.staff = integer(element, 1, "staff");
		chord.voice = (text(element, "voice") == null ? "1" : text(element, "voice"));
		chord.start = position;
		chord.duration = MusicXMLParser.getDuration(element, divisions);
		chord.rest = (child(element, "rest") != null);
		chord.grace = (child(element, "grace") != null);
		chord.element = element;
		if (!chord.rest) {
			this.staves.add(chord.staff);
		}
		if (chord.duration > 0 || chord.grace) {
			this.chords.add(chord);
		}
		return chord;
	}

	private void parseStaves(Element attributes) {
		for (Element clef : children(attributes, "clef")) {
			String sign = text(clef, "sign");
			if ("TAB".equals(sign)) {
				this.tablatureStaff = (int) number(clef.getAttribute("number"), 1);
			}
			this.percussion |= "percussion".equals(sign);
		}
		for (Element details : children(attributes, "staff-details")) {
			TreeMap<Integer, Integer> strings = new TreeMap<Integer, Integer>();
			for (Element string : children(details, "staff-tuning")) {
				// first line is the lowest one
				strings.put(-(int) number(string.getAttribute("line"), strings.size() + 1), getPitch(string, "tuning-"));
			}
			if (this.tuning == null && !strings.isEmpty() && strings.size() <= TGTrack.MAX_STRINGS) {
				this.tuning = strings.values().stream().mapToInt(Integer::intValue).toArray();
			}
			this.capo = Math.min(Math.max(integer(details, this.capo, "capo"), 0), TGTrack.MAX_CAPO);
		}
	}

	private static int getPitch(Element element, String prefix) {
		int step = Math.max(0, Arrays.asList(STEPS).indexOf(String.valueOf(text(element, prefix + "step"))));
		return Math.min(Math.max(12 * (integer(element, 4, prefix + "octave") + 1) + step + integer(element, 0, prefix + "alter"), 0), 127);
	}

	private int getPitch(Element element, int transposition) {
		if (child(element, "pitch") != null) {
			return Math.min(Math.max(getPitch(child(element, "pitch"), "") + transposition, 0), 127);
		}
		this.percussion = true;
		Element instrument = child(element, "instrument");
		Integer key = (instrument == null ? null : this.percussionKeys.get(instrument.getAttribute("id")));
		if (key == null && this.percussionKeys.size() == 1) {
			key = this.percussionKeys.values().iterator().next();
		}
		// sound is unknown, it can only be guessed from position on staff
		return (key != null ? key : getPitch(child(element, "unpitched") == null ? element : child(element, "unpitched"), "display-") < 67 ? 36 : 38);
	}

	/** first measure is often shorter than the other ones: rests have to be added before notes */
	private void shiftPickup() {
		if (this.measures.isEmpty()) {
			return;
		}
		Element first = this.measures.get(0);
		if (first.getAttribute("implicit").equals("yes") || first.getAttribute("number").equals("0")) {
			long end = 0;
			for (Chord chord : this.chords) {
				if (chord.measure == 0) end = Math.max(end, chord.start + chord.duration);
			}
			long shift = this.song.getMeasureHeader(0).getPreciseLength() - end;
			if (end > 0 && shift > 0) {
				for (Chord chord : this.chords) {
					if (chord.measure == 0) chord.start += shift;
				}
				for (Event event : this.events) {
					if (event.measure == 0) event.position += shift;
				}
			}
		}
	}

	/** some symbols are only written on the staff, other ones on the tablature: keep all of them, but only one instance of notes */
	private void mergeStaves() {
		for (Chord tabChord : this.chords) {
			for (Chord chord : this.chords) {
				if (tabChord.staff == this.tablatureStaff && chord.staff != this.tablatureStaff && chord.measure == tabChord.measure
						&& chord.start == tabChord.start && chord.grace == tabChord.grace) {
					for (Note tabNote : tabChord.notes) {
						for (Note note : chord.notes) {
							// pitch of harmonics can be different
							if (note.pitch == tabNote.pitch || (chord.notes.size() == 1 && tabChord.notes.size() == 1)) {
								tabNote.elements.addAll(note.elements);
							}
						}
					}
				}
			}
		}
		this.chords.removeIf(chord -> chord.staff != this.tablatureStaff);
		for (Event event : this.events) {
			event.staff = 0;
		}
		this.staves.clear();
		this.staves.add(this.tablatureStaff);
	}

	// ---- creation of the track

	private void createTrack(int staff) {
		TGTrack track = this.factory.newTrack();
		track.setNumber(this.song.countTracks() + 1);
		String name = text(this.description, "part-name");
		track.setName((name == null || name.isEmpty() ? "Track " + track.getNumber() : name) + (this.staves.size() > 1 ? " (" + (this.staves.headSet(staff).size() + 1) + ")" : ""));
		TGChannel channel = this.manager.addChannel(this.song);
		channel.setProgram((short) (this.percussion ? TGChannel.DEFAULT_PERCUSSION_PROGRAM : this.program));
		channel.setBank(this.percussion ? TGChannel.DEFAULT_PERCUSSION_BANK : TGChannel.DEFAULT_BANK);
		channel.setName(track.getName());
		track.setChannelId(channel.getChannelId());

		int[] strings = this.getTuning(staff);
		for (int i = 0; i < strings.length; i++) {
			TGString string = this.factory.newString();
			string.setNumber(i + 1);
			string.setValue(strings[i]);
			track.getStrings().add(string);
		}
		if (!this.percussion) {
			track.setCapo(this.capo);
		}
		int key = 0;
		int clef = TGMeasure.DEFAULT_CLEF;
		int clefShift = 0;
		for (int m = 0; m < this.song.countMeasureHeaders(); m++) {
			TGMeasure measure = this.factory.newMeasure(this.song.getMeasureHeader(m));
			for (Event event : this.events) {
				if (event.measure == m && event.element.getNodeName().equals("attributes")) {
					if (child(event.element, "key", "fifths") != null) {
						int fifths = Math.min(Math.max(integer(event.element, 0, "key", "fifths"), -7), 7);
						key = (fifths < 0 ? 7 - fifths : fifths);
					}
					for (Element element : children(event.element, "clef")) {
						// only one per measure
						if ((int) number(element.getAttribute("number"), 1) == staff || this.tablatureStaff != 0) {
							if (event.position < measure.getPreciseLength()) {
								clef = getClef(element, clef);
								clefShift = getClefShift(element, clef);
							}
						}
					}
				}
			}
			measure.setKeySignature(key);
			measure.setClef(clef);
			measure.setClefShift(clefShift);
			track.addMeasure(measure);
		}
		this.song.addTrack(track);

		TGFretFinder finder = new TGFretFinder(track.getStrings(), this.percussion ? 127 : track.getMaxFret());
		Map<Element, TGBeat> beats = new HashMap<Element, TGBeat>();
		Map<Integer, Integer> tiedStrings = new HashMap<Integer, Integer>();	// string of the last note, for each pitch
		for (int m = 0; m < track.countMeasures(); m++) {
			this.createBeats(track.getMeasure(m), staff, finder, beats, tiedStrings);
		}
		this.addSlurs(track, staff, beats);
		this.addEvents(track, staff);
		this.addLyrics(track, staff, beats);
	}

	/** a clef may be on another line than the usual one */
	private static int getClefShift(Element element, int clef) {
		int usualLine = (clef == TGMeasure.CLEF_TREBLE ? 2 : clef == TGMeasure.CLEF_ALTO ? 3 : 4);
		int shift = 2 * (integer(element, usualLine, "line") - usualLine);
		return (text(element, "sign").matches("[GFC]") && Math.abs(shift) <= TGMeasure.MAX_CLEF_SHIFT ? shift : 0);
	}

	private static int getClef(Element clef, int defaultValue) {
		String sign = text(clef, "sign");
		if ("G".equals(sign)) return TGMeasure.CLEF_TREBLE;
		if ("F".equals(sign)) return TGMeasure.CLEF_BASS;
		if ("C".equals(sign)) return (integer(clef, 3, "line") == 4 ? TGMeasure.CLEF_TENOR : TGMeasure.CLEF_ALTO);
		return defaultValue;
	}

	private int[] getTuning(int staff) {
		if (this.percussion) {
			return new int[6];
		}
		if (this.tuning != null) {
			return this.tuning;
		}
		int min = 127;
		int max = 0;
		int count = 1;
		Map<String, Integer> simultaneous = new HashMap<String, Integer>();
		for (Chord chord : this.chords) {
			if (chord.staff == staff) {
				count = Math.max(count, simultaneous.merge(chord.measure + "/" + chord.start, chord.notes.size(), Integer::sum));
				for (Note note : chord.notes) {
					min = Math.min(min, note.pitch);
					max = Math.max(max, note.pitch);
				}
			}
		}
		boolean bass = (this.program >= 32 && this.program <= 39);
		for (int[] candidate : (bass ? new int[][] {BASS, GUITAR, GUITAR_7} : new int[][] {GUITAR, BASS, GUITAR_7})) {
			if (min >= candidate[candidate.length - 1] && max <= candidate[0] + USUAL_MAX_FRET && count <= candidate.length) {
				return candidate;
			}
		}
		if (min > max) {
			return GUITAR;
		}
		// not an instrument with frets: any tuning which is able to play all notes
		int[] strings = new int[Math.min(Math.max(count + 3, 6), TGTrack.MAX_STRINGS)];
		int high = Math.max(min, max - USUAL_MAX_FRET / 2);
		for (int i = 0; i < strings.length; i++) {
			strings[i] = high - (high - min) * i / (strings.length - 1);
		}
		return strings;
	}

	/** more voices than available ones: notes are moved to another voice if possible */
	private List<List<Chord>> getVoices(int measure, int staff) {
		TreeMap<String, List<Chord>> source = new TreeMap<String, List<Chord>>((a, b) -> {
			int difference = Double.compare(number(a, 100), number(b, 100));
			return (difference != 0 ? difference : a.compareTo(b));
		});
		for (Chord chord : this.chords) {
			if (chord.measure == measure && chord.staff == staff) {
				source.computeIfAbsent(chord.voice, voice -> new ArrayList<Chord>()).add(chord);
			}
		}
		source.values().removeIf(list -> list.stream().allMatch(chord -> chord.rest));
		List<List<Chord>> voices = new ArrayList<List<Chord>>();
		// number of voices is kept if possible. When there are several staves, the first voice of the second one is often 5
		TreeMap<Integer, List<Chord>> numbered = new TreeMap<Integer, List<Chord>>();
		source.forEach((name, list) -> numbered.put(Math.floorMod((int) number(name, 1) - 1, TGBeat.MAX_VOICES), list));
		if (numbered.size() == source.size() && numbered.containsKey(0)) {
			for (int v = 0; v <= numbered.lastKey(); v++) {
				voices.add(numbered.getOrDefault(v, new ArrayList<Chord>()));
			}
			source.clear();
		}
		for (List<Chord> list : source.values()) {
			if (voices.size() < TGBeat.MAX_VOICES) {
				voices.add(list);
			} else {
				list.stream().filter(chord -> !chord.rest && !chord.grace).forEach(chord -> addToAnyVoice(voices, chord));
			}
		}
		// order of grace notes is kept
		voices.forEach(list -> list.sort((a, b) -> Long.compare(a.start, b.start)));
		return voices;
	}

	private static void addToAnyVoice(List<List<Chord>> voices, Chord added) {
		for (List<Chord> voice : voices) {
			for (Chord chord : voice) {
				if (!chord.rest && !chord.grace && chord.start == added.start && chord.duration == added.duration) {
					chord.notes.addAll(added.notes);
					return;
				}
			}
		}
		for (List<Chord> voice : voices) {
			boolean free = voice.stream().noneMatch(chord -> !chord.rest && chord.start < added.start + added.duration && added.start < chord.start + chord.duration);
			if (free) {
				voice.removeIf(chord -> chord.rest);
				voice.add(added);
				return;
			}
		}
	}

	private void createBeats(TGMeasure measure, int staff, TGFretFinder finder, Map<Element, TGBeat> beats, Map<Integer, Integer> tiedStrings) {
		List<List<Chord>> voices = this.getVoices(measure.getNumber() - 1, staff);
		long length = measure.getPreciseLength();
		for (int v = 0; v < Math.max(1, voices.size()); v++) {
			long position = 0;
			List<Chord> graces = new ArrayList<Chord>();
			for (Chord chord : (v < voices.size() ? voices.get(v) : new ArrayList<Chord>())) {
				if (chord.grace) {
					graces.add(chord);
					continue;
				}
				if (chord.rest || chord.start < position - SHORTEST || chord.start >= length - TOLERANCE) {
					continue;	// gaps are filled with rests
				}
				position = this.addRests(measure, v, position, chord.start);
				boolean first = true;
				for (TGDuration duration : this.getDurations(chord, position, length - position)) {
					TGBeat beat = this.getBeat(measure, position);
					TGVoice voice = beat.getVoice(v);
					voice.setEmpty(false);
					voice.getDuration().copyFrom(duration);
					this.addNotes(chord, voice, finder, tiedStrings, !first);
					if (first) {
						for (Note note : chord.notes) {
							for (Element element : note.elements) beats.put(element, beat);
						}
						this.addGrace(graces, voice);
						graces.clear();
					}
					first = false;
					position += duration.getPreciseTime();
				}
			}
			if (v == 0 || position > 0) {
				this.addRests(measure, v, position, length);
			}
		}
	}

	private TGBeat getBeat(TGMeasure measure, long position) {
		long start = measure.getPreciseStart() + position;
		for (TGBeat beat : measure.getBeats()) {
			if (Math.abs(beat.getPreciseStart() - start) <= TOLERANCE) {
				return beat;
			}
		}
		TGBeat beat = this.factory.newBeat();
		beat.setStart(TGDuration.toTime(start));
		beat.setPreciseStart(start);
		measure.addBeat(beat);
		return beat;
	}

	/** @return new position */
	private long addRests(TGMeasure measure, int voice, long from, long to) {
		long position = from;
		if (to - from > TOLERANCE) {
			for (TGDuration duration : this.split(to - from)) {
				TGBeat beat = this.getBeat(measure, position);
				beat.getVoice(voice).setEmpty(false);
				beat.getVoice(voice).getDuration().copyFrom(duration);
				position += duration.getPreciseTime();
			}
		}
		return position;
	}

	private List<TGDuration> split(long time) {
		List<TGDuration> durations = TGDuration.splitPreciseDuration(time, time, this.factory);
		return (durations != null ? durations : TGDuration.splitPreciseDurationApproximately(time, time, this.factory, null, null));
	}

	/** several ones if there is no symbol for this duration: notes will be tied */
	private List<TGDuration> getDurations(Chord chord, long position, long max) {
		TGDuration duration = getNotatedDuration(chord.element);
		if (duration != null && Math.abs(duration.getPreciseTime() - chord.duration) <= TOLERANCE && duration.getPreciseTime() <= max + TOLERANCE) {
			List<TGDuration> list = new ArrayList<TGDuration>();
			list.add(duration);
			return list;
		}
		long time = Math.min(chord.duration, max);
		List<TGDuration> durations = TGDuration.splitPreciseDuration(time, time, this.factory, null, null);
		if (durations == null || durations.size() > MAX_TIED_NOTES) {
			// unusual tuplets: end of note is moved to the nearest 64th
			time = Math.min(Math.max(Math.round((double) (position + time) / SHORTEST) * SHORTEST - position, SHORTEST), max);
			durations = this.split(time);
		}
		return durations;
	}

	private TGDuration getNotatedDuration(Element element) {
		int value = MusicXMLParser.getTypeValue(text(element, "type"));
		if (value == 0) {
			return null;
		}
		TGDuration duration = this.factory.newDuration();
		duration.setValue(value);
		int dots = children(element, "dot").size();
		duration.setDotted(dots == 1);
		duration.setDoubleDotted(dots == 2);
		int enters = integer(element, 1, "time-modification", "actual-notes");
		int times = integer(element, 1, "time-modification", "normal-notes");
		if (enters != times) {
			for (TGDivisionType type : TGDivisionType.DIVISION_TYPES) {
				if (type.getEnters() == enters && type.getTimes() == times) {
					duration.getDivision().copyFrom(type);
					return duration;
				}
			}
			// one tuplet inside another one
			for (TGDivisionType type : TGDivisionType.DIVISION_TYPES) {
				for (TGDivisionType nested : TGDivisionType.NESTED_DIVISION_TYPES) {
					if (type.getEnters() * nested.getEnters() == enters && type.getTimes() * nested.getTimes() == times) {
						duration.getDivision().copyFrom(type);
						duration.getNestedDivision().copyFrom(nested);
						return duration;
					}
				}
			}
			return null;
		}
		return duration;
	}

	private void addNotes(Chord chord, TGVoice voice, TGFretFinder finder, Map<Integer, Integer> tiedStrings, boolean continued) {
		TGTrack track = voice.getBeat().getMeasure().getTrack();
		List<Integer> usedStrings = new ArrayList<Integer>();
		for (int v = 0; v < voice.getBeat().countVoices(); v++) {
			for (TGNote note : voice.getBeat().getVoice(v).getNotes()) usedStrings.add(note.getString());
		}
		int[] strings = new int[chord.notes.size()];
		int[] frets = new int[chord.notes.size()];
		boolean[] tied = new boolean[chord.notes.size()];
		List<Integer> unknown = new ArrayList<Integer>();
		List<Integer> pitches = new ArrayList<Integer>();
		for (int i = 0; i < strings.length; i++) {
			Note note = chord.notes.get(i);
			Element technical = child(note.elements.get(0), "notations", "technical");
			tied[i] = continued;
			for (Element tie : children(note.elements.get(0), "tie")) {
				tied[i] |= tie.getAttribute("type").equals("stop");
			}
			int string = integer(technical, 0, "string");
			frets[i] = integer(technical, -1, "fret");
			if (string < 1 || string > track.stringCount() || frets[i] < 0) {
				string = (tied[i] ? tiedStrings.getOrDefault(note.pitch, 0) : 0);
				frets[i] = (string == 0 ? 0 : note.pitch - track.getString(string).getValue());
			}
			if (string != 0 && !usedStrings.contains(string)) {
				strings[i] = string;
				usedStrings.add(string);
			} else {
				unknown.add(i);
				pitches.add(note.pitch);
			}
		}
		int[] found = finder.find(pitches, usedStrings);
		for (int i = 0; i < found.length; i++) {
			int index = unknown.get(i);
			strings[index] = found[i];
			if (found[i] > 0) {
				frets[index] = pitches.get(i) - track.getString(found[i]).getValue();
			}
		}
		int velocity = this.getVelocity(chord);
		for (int i = 0; i < strings.length; i++) {
			if (strings[i] > 0) {
				Note note = chord.notes.get(i);
				TGNote tgNote = this.factory.newNote();
				tgNote.setString(strings[i]);
				tgNote.setValue(frets[i]);
				tgNote.setTiedNote(tied[i]);
				tgNote.setVelocity(velocity);
				voice.addNote(tgNote);
				tiedStrings.put(note.pitch, strings[i]);
				for (Element element : note.elements) {
					this.parseEffects(element, tgNote, continued);
				}
			}
		}
	}

	private int getVelocity(Chord chord) {
		int velocity = TGVelocities.DEFAULT;
		for (Event event : this.events) {
			if (event.isIn(chord.staff) && (event.measure < chord.measure || (event.measure == chord.measure && event.position <= chord.start))) {
				for (Element type : children(event.element, "direction-type")) {
					for (Element dynamics : children(type, "dynamics")) {
						for (Element dynamic : children(dynamics, null)) {
							int index = Arrays.asList(DYNAMICS).indexOf(dynamic.getNodeName());
							velocity = (index >= 0 ? TGVelocities.MIN_VELOCITY + index * TGVelocities.VELOCITY_INCREMENT : velocity);
						}
					}
				}
			}
		}
		double percentage = number(chord.element.getAttribute("dynamics"), -1);
		if (percentage > 0) {
			// nearest level
			long index = Math.round((percentage * TGVelocities.DEFAULT / 100 - TGVelocities.MIN_VELOCITY) / TGVelocities.VELOCITY_INCREMENT);
			velocity = TGVelocities.MIN_VELOCITY + (int) Math.min(Math.max(index, 0), DYNAMICS.length - 1) * TGVelocities.VELOCITY_INCREMENT;
		}
		return velocity;
	}

	private void parseEffects(Element element, TGNote note, boolean continued) {
		TGNoteEffect effect = note.getEffect();
		TGBeat beat = note.getVoice().getBeat();
		Element notehead = child(element, "notehead");
		if (notehead != null) {
			if ("x".equals(notehead.getTextContent().trim()) && !this.percussion) effect.setDeadNote(true);
			if ("slash".equals(notehead.getTextContent().trim())) beat.setMark(TGBeatMark.SLASH, true);
			if (notehead.getAttribute("parentheses").equals("yes")) effect.setGhostNote(true);
		}
		String mute = text(element, "play", "mute");
		if ("palm".equals(mute)) effect.setPalmMute(true);
		if ("straight".equals(mute)) effect.setDeadNote(true);
		for (Element tied : children(element, "tied")) {
			// not a valid position, but it is used by our export
			if (tied.getAttribute("type").equals("let-ring")) effect.setLetRing(true);
		}
		if (continued) {
			return;	// second part of a long note
		}
		for (Element notations : children(element, "notations")) {
			for (Element item : children(notations, null)) {
				switch (item.getNodeName()) {
					case "tied":
						if (item.getAttribute("type").equals("let-ring")) effect.setLetRing(true);
						break;
					case "slide":
					case "glissando":
						if (item.getAttribute("type").equals("start")) effect.setSlide(true);
						break;
					case "fermata":
						String shape = item.getTextContent().trim();
						beat.setMark(shape.equals("angled") ? TGBeatMark.FERMATA_SHORT : shape.equals("square") ? TGBeatMark.FERMATA_LONG : TGBeatMark.FERMATA, true);
						break;
					case "arpeggiate":
						// direction is the one of the hand: from low to high notes
						beat.getStroke().setDirection(item.getAttribute("direction").equals("down") ? TGStroke.STROKE_UP : TGStroke.STROKE_DOWN);
						beat.getStroke().setValue(TGDuration.SIXTEENTH);
						break;
					case "articulations":
						children(item, null).forEach(articulation -> this.parseArticulation(articulation.getNodeName(), effect));
						break;
					case "ornaments":
						children(item, null).forEach(ornament -> this.parseOrnament(ornament, note));
						break;
					case "technical":
						children(item, null).forEach(technical -> this.parseTechnical(technical, note));
						this.parseBend(item, effect);
						break;
					default:
						break;
				}
			}
		}
	}

	private void parseArticulation(String name, TGNoteEffect effect) {
		switch (name) {
			case "accent": effect.setAccentuatedNote(true); break;
			case "strong-accent": effect.setHeavyAccentuatedNote(true); break;
			case "staccato":
			case "staccatissimo": effect.setStaccato(true); break;
			case "tenuto": effect.setArticulation(TGArticulation.TENUTO, true); break;
			case "scoop": effect.setArticulation(TGArticulation.SLIDE_IN_BELOW, true); break;
			case "plop": effect.setArticulation(TGArticulation.SLIDE_IN_ABOVE, true); break;
			case "doit": effect.setArticulation(TGArticulation.SLIDE_OUT_UP, true); break;
			case "falloff": effect.setArticulation(TGArticulation.SLIDE_OUT_DOWN, true); break;
			default: break;
		}
	}

	private void parseOrnament(Element ornament, TGNote note) {
		TGNoteEffect effect = note.getEffect();
		switch (ornament.getNodeName()) {
			case "mordent": effect.setArticulation(TGArticulation.LOWER_MORDENT, true); break;
			case "inverted-mordent": effect.setArticulation(TGArticulation.UPPER_MORDENT, true); break;
			case "turn": effect.setArticulation(TGArticulation.TURN, true); break;
			case "inverted-turn": effect.setArticulation(TGArticulation.INVERTED_TURN, true); break;
			case "wavy-line": effect.setVibrato(effect.getTrill() == null); break;
			case "trill-mark":
				TGEffectTrill trill = this.factory.newEffectTrill();
				trill.setFret(note.getValue() + (ornament.getAttribute("trill-step").equals("half") ? 1 : 2));
				trill.getDuration().setValue(TGDuration.THIRTY_SECOND);
				effect.setTrill(trill);
				effect.setVibrato(false);
				break;
			case "tremolo":
				int marks = (int) number(ornament.getTextContent(), 0);
				if (marks >= 1 && !ornament.getAttribute("type").equals("start") && !ornament.getAttribute("type").equals("stop")) {
					TGEffectTremoloPicking tremolo = this.factory.newEffectTremoloPicking();
					tremolo.getDuration().setValue(TGDuration.EIGHTH << (Math.min(marks, 3) - 1));
					effect.setTremoloPicking(tremolo);
				}
				break;
			default: break;
		}
	}

	private void parseTechnical(Element technical, TGNote note) {
		TGNoteEffect effect = note.getEffect();
		TGBeat beat = note.getVoice().getBeat();
		switch (technical.getNodeName()) {
			case "hammer-on":
			case "pull-off":
				if (technical.getAttribute("type").equals("start")) effect.setHammer(true);
				break;
			case "tap":
				if (technical.getAttribute("hand").equals("left")) effect.setArticulation(TGArticulation.LEFT_HAND_TAPPING, true);
				else effect.setTapping(true);
				break;
			case "up-bow": beat.getPickStroke().setDirection(TGPickStroke.PICK_STROKE_UP); break;
			case "down-bow": beat.getPickStroke().setDirection(TGPickStroke.PICK_STROKE_DOWN); break;
			case "golpe": beat.setMark(TGBeatMark.GOLPE_FINGER, true); break;
			case "fingering":
				int finger = "t1234".indexOf(technical.getTextContent().trim().toLowerCase());
				if (technical.getTextContent().trim().length() == 1 && finger >= 0) {
					note.setFinger(true, TGFingering.values()[TGFingering.LEFT_THUMB.ordinal() + finger]);
				}
				break;
			case "pluck":
				int plucked = "pimac".indexOf(technical.getTextContent().trim().toLowerCase());
				if (technical.getTextContent().trim().length() == 1 && plucked >= 0) {
					note.setFinger(false, TGFingering.values()[TGFingering.RIGHT_THUMB.ordinal() + plucked]);
				}
				break;
			case "harmonic":
				if (effect.getHarmonic() == null) {
					TGEffectHarmonic harmonic = this.factory.newEffectHarmonic();
					harmonic.setType(child(technical, "artificial") != null ? TGEffectHarmonic.TYPE_ARTIFICIAL : TGEffectHarmonic.TYPE_NATURAL);
					for (int i = 0; harmonic.isNatural() && i < TGEffectHarmonic.NATURAL_FREQUENCIES.length; i++) {
						if (note.getValue() % 12 == TGEffectHarmonic.NATURAL_FREQUENCIES[i][0] % 12) {
							harmonic.setData(i);
							break;
						}
					}
					effect.setHarmonic(harmonic);
				}
				break;
			default: break;
		}
	}

	/** each element is a step: bend, pre-bend, or release */
	private void parseBend(Element technical, TGNoteEffect effect) {
		List<Element> steps = children(technical, "bend");
		if (steps.isEmpty() || effect.isBend()) {
			return;
		}
		TGEffectBend bend = this.factory.newEffectBend();
		int count = steps.size() - (child(steps.get(0), "pre-bend") != null ? 1 : 0);
		int value = 0;
		int index = 0;
		if (count == steps.size()) {
			bend.addPoint(0, 0);
		}
		for (Element step : steps) {
			// quarters of tone here, semitones in the file
			int amplitude = (int) Math.min(Math.round(Math.abs(number(text(step, "bend-alter"), 0)) * 2), TGEffectBend.MAX_VALUE_LENGTH);
			if (child(step, "pre-bend") != null && index == 0) {
				bend.addPoint(0, amplitude);
			} else {
				index++;
				// a release goes back to 0, whatever the value is
				amplitude = (child(step, "release") != null && amplitude >= value ? 0 : amplitude);
				bend.addPoint(TGEffectBend.MAX_POSITION_LENGTH * index / (count + (count == 1 ? 1 : 0)), amplitude);
			}
			value = amplitude;
		}
		if (count <= 1) {
			bend.addPoint(TGEffectBend.MAX_POSITION_LENGTH, value);
		}
		effect.setBend(bend);
	}

	private void addGrace(List<Chord> graces, TGVoice voice) {
		if (graces.isEmpty()) {
			return;
		}
		// only one is supported: the nearest one
		Chord chord = graces.get(graces.size() - 1);
		TGTrack track = voice.getBeat().getMeasure().getTrack();
		for (TGNote tgNote : voice.getNotes()) {
			for (Note note : chord.notes) {
				Element technical = child(note.elements.get(0), "notations", "technical");
				int fret = note.pitch - track.getString(tgNote.getString()).getValue();
				boolean sameString = (technical == null || integer(technical, tgNote.getString(), "string") == tgNote.getString());
				if (sameString && fret >= 0 && fret <= track.getMaxFret() && tgNote.getEffect().getGrace() == null) {
					TGEffectGrace grace = this.factory.newEffectGrace();
					int type = MusicXMLParser.getTypeValue(text(chord.element, "type"));
					grace.setFret(fret);
					grace.setDuration(type == TGDuration.SIXTY_FOURTH ? TGEffectGrace.DURATION_SIXTY_FOURTH : type == TGDuration.THIRTY_SECOND ? TGEffectGrace.DURATION_THIRTY_SECOND : TGEffectGrace.DURATION_SIXTEENTH);
					grace.setDynamic(tgNote.getVelocity());
					grace.setOnBeat(child(chord.element, "grace").hasAttribute("steal-time-following"));
					grace.setTransition(child(chord.element, "notations", "slide") != null ? TGEffectGrace.TRANSITION_SLIDE : child(chord.element, "notations", "slur") != null ? TGEffectGrace.TRANSITION_HAMMER : TGEffectGrace.TRANSITION_NONE);
					tgNote.getEffect().setGrace(grace);
					break;
				}
			}
		}
	}

	// ---- symbols which concern several beats

	private void addSlurs(TGTrack track, int staff, Map<Element, TGBeat> beats) {
		Map<String, TGBeat> starts = new HashMap<String, TGBeat>();
		for (Chord chord : this.chords) {
			for (Note note : chord.notes) {
				for (Element element : note.elements) {
					TGBeat beat = beats.get(element);
					// stop first: a slur can start where another one ends
					for (String type : new String[] {"stop", "start"}) {
						for (Element notations : children(chord.staff == staff && beat != null ? element : null, "notations")) {
							for (Element slur : children(notations, "slur")) {
								String key = chord.voice + "/" + slur.getAttribute("number");
								if (slur.getAttribute("type").equals(type)) {
									if (type.equals("start")) {
										starts.putIfAbsent(key, beat);
									} else if (starts.containsKey(key)) {
										addSpan(track, TGSpan.SLUR, starts.remove(key).getPreciseStart(), beat.getPreciseStart() + 2 * TOLERANCE);
									}
								}
							}
						}
					}
				}
			}
		}
	}

	private static void addSpan(TGTrack track, TGSpan span, long from, long to) {
		boolean start = true;
		for (int m = 0; m < track.countMeasures(); m++) {
			TGMeasure measure = track.getMeasure(m);
			if (measure.getPreciseStart() + measure.getPreciseLength() > from && measure.getPreciseStart() < to) {
				List<TGBeat> beats = new ArrayList<TGBeat>(measure.getBeats());
				beats.sort((a, b) -> Long.compare(a.getPreciseStart(), b.getPreciseStart()));
				for (TGBeat beat : beats) {
					if (beat.getPreciseStart() >= from - TOLERANCE && beat.getPreciseStart() < to - (to - from > TOLERANCE ? TOLERANCE : 0)) {
						if (start || !beat.isInSpan(span)) {
							beat.addSpan(span, start);
						}
						start = false;
					}
				}
			}
		}
	}

	private void addEvents(TGTrack track, int staff) {
		Map<String, Long> starts = new HashMap<String, Long>();
		Map<String, TGSpan> spans = new HashMap<String, TGSpan>();
		for (Event event : this.events) {
			if (!event.isIn(staff)) {
				continue;
			}
			TGMeasureHeader header = this.song.getMeasureHeader(event.measure);
			long time = header.getPreciseStart() + Math.min(event.position, header.getPreciseLength());
			if (event.element.getNodeName().equals("harmony")) {
				this.addChord(track, event);
			}
			for (Element type : children(event.element, "direction-type")) {
				for (Element item : children(type, null)) {
					String name = item.getNodeName();
					String value = item.getAttribute("type");
					if (name.equals("words")) {
						this.addText(track, event, item.getTextContent().trim());
					} else if (name.equals("wedge") || name.equals("octave-shift") || name.equals("pedal")) {
						String key = name + item.getAttribute("number");
						if (starts.containsKey(key) && !value.equals("continue")) {
							addSpan(track, spans.get(key), starts.remove(key), time);
						}
						TGSpan span = getSpan(name, value, (int) number(item.getAttribute("size"), 8));
						if (span != null) {
							starts.put(key, time);
							spans.put(key, span);
						}
					}
				}
			}
		}
		TGMeasureHeader last = this.song.getMeasureHeader(this.song.countMeasureHeaders() - 1);
		for (Map.Entry<String, Long> start : starts.entrySet()) {
			addSpan(track, spans.get(start.getKey()), start.getValue(), last.getPreciseStart() + last.getPreciseLength());
		}
	}

	private static TGSpan getSpan(String name, String type, int size) {
		if (name.equals("wedge")) {
			return (type.equals("crescendo") ? TGSpan.CRESCENDO : type.equals("diminuendo") ? TGSpan.DECRESCENDO : null);
		}
		if (name.equals("pedal")) {
			return (type.equals("start") || type.equals("change") ? TGSpan.SUSTAIN_PEDAL : null);
		}
		// "down": written notes are lower than played ones
		if (type.equals("down")) return (size == 15 ? TGSpan.QUINDICESIMA_ALTA : TGSpan.OTTAVA_ALTA);
		if (type.equals("up")) return (size == 15 ? TGSpan.QUINDICESIMA_BASSA : TGSpan.OTTAVA_BASSA);
		return null;
	}

	/** first beat which is not before this event */
	private static TGBeat findBeat(TGTrack track, Event event) {
		TGMeasure measure = track.getMeasure(event.measure);
		TGBeat found = null;
		for (TGBeat beat : measure.getBeats()) {
			if (beat.getPreciseStart() >= measure.getPreciseStart() + event.position - TOLERANCE && (found == null || beat.getPreciseStart() < found.getPreciseStart())) {
				found = beat;
			}
		}
		return found;
	}

	private void addText(TGTrack track, Event event, String value) {
		TGBeat beat = findBeat(track, event);
		if (beat != null && !value.isEmpty() && !value.equals("P.M.") && MusicXMLParser.getDirection(value) == null) {
			TGText text = this.factory.newText();
			text.setValue(beat.getText() == null ? value : beat.getText().getValue() + " " + value);
			beat.setText(text);
		}
	}

	private void addChord(TGTrack track, Event event) {
		TGBeat beat = findBeat(track, event);
		String root = text(event.element, "root", "root-step");
		if (beat == null || root == null || this.percussion) {
			return;
		}
		Element kind = child(event.element, "kind");
		String name = root + getAlteration(integer(event.element, 0, "root", "root-alter"));
		name += (kind != null && kind.hasAttribute("text") ? kind.getAttribute("text") : getChordSuffix(text(event.element, "kind")));
		if (child(event.element, "bass", "bass-step") != null) {
			name += "/" + text(event.element, "bass", "bass-step") + getAlteration(integer(event.element, 0, "bass", "bass-alter"));
		}
		TGChord chord = this.factory.newChord(track.stringCount());
		chord.setName(name);
		Element frame = child(event.element, "frame");
		chord.setFirstFret(integer(frame, 1, "first-fret"));
		for (Element note : children(frame, "frame-note")) {
			int string = integer(note, 0, "string");
			if (string >= 1 && string <= track.stringCount()) {
				chord.addFretValue(string - 1, integer(note, 0, "fret"));
			}
		}
		beat.setChord(chord);
	}

	private static String getAlteration(int alter) {
		return (alter > 0 ? "#" : alter < 0 ? "b" : "");
	}

	private static String getChordSuffix(String kind) {
		switch (kind == null ? "" : kind) {
			case "minor": return "m";
			case "augmented": return "aug";
			case "diminished": return "dim";
			case "dominant": return "7";
			case "major-seventh": return "maj7";
			case "minor-seventh": return "m7";
			case "diminished-seventh": return "dim7";
			case "augmented-seventh": return "aug7";
			case "half-diminished": return "m7b5";
			case "major-minor": return "m(maj7)";
			case "major-sixth": return "6";
			case "minor-sixth": return "m6";
			case "dominant-ninth": return "9";
			case "major-ninth": return "maj9";
			case "minor-ninth": return "m9";
			case "suspended-second": return "sus2";
			case "suspended-fourth": return "sus4";
			case "power": return "5";
			default: return "";
		}
	}

	/** only first verse. There is one item for each beat which has notes */
	private void addLyrics(TGTrack track, int staff, Map<Element, TGBeat> beats) {
		Map<TGBeat, String> syllables = new HashMap<TGBeat, String>();
		for (Chord chord : this.chords) {
			for (Note note : chord.notes) {
				for (Element element : note.elements) {
					Element lyric = child(element, "lyric");
					if (chord.staff == staff && lyric != null && text(lyric, "text") != null && beats.containsKey(element)) {
						String syllabic = text(lyric, "syllabic");
						boolean continues = ("begin".equals(syllabic) || "middle".equals(syllabic));
						syllables.putIfAbsent(beats.get(element), text(lyric, "text").replaceAll("\\s+", "_") + (continues ? "-" : ""));
					}
				}
			}
		}
		StringBuilder text = new StringBuilder();
		int from = 0;
		int empty = 0;
		for (int m = 0; m < track.countMeasures(); m++) {
			TGMeasure measure = track.getMeasure(m);
			boolean used = measure.getBeats().stream().anyMatch(syllables::containsKey);
			from = (from == 0 && used ? m + 1 : from);
			for (TGBeat beat : measure.getBeats()) {
				if (from != 0 && !beat.isRestBeat()) {
					if (syllables.containsKey(beat)) {
						for (; empty > 0; empty--) text.append(" ");
						text.append(syllables.get(beat));
					}
					empty++;
				}
			}
		}
		if (from != 0) {
			TGLyric lyric = this.factory.newLyric();
			lyric.setFrom(from);
			lyric.setLyrics(text.toString());
			track.setLyrics(lyric);
		}
	}
}
