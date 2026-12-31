package app.tuxguitar.io.ascii;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMarker;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;

/**
 * Builds a song from a text tablature. There is no standard: this reads what is commonly used.
 * Rhythm is read from letters above the strings (w h q e s t x: from whole to 64th). Without them, it is deduced from the space between notes.
 */
public class ASCIITabParser {

	private static final int MIN_STRINGS = 4;
	private static final int MAX_STRINGS = 8;
	private static final int MAX_MEASURES = 5000;
	private static final int MAX_EVENTS = 32;	// in a measure
	private static final int[] SUBDIVISIONS = {1, 2, 3, 4, 6, 8};	// of a quarter
	private static final double MAX_COLUMN_ERROR = 0.6;
	private static final long QUARTER = TGDuration.WHOLE_PRECISE_DURATION / 4;
	private static final String RHYTHM_LETTERS = "whqestx";
	private static final String[] TONICS = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

	private static final int[][] TUNINGS = {
		{43, 38, 33, 28}, {69, 64, 60, 67},
		{43, 38, 33, 28, 23}, {62, 59, 55, 50, 67},
		{64, 59, 55, 50, 45, 40},
		{64, 59, 55, 50, 45, 40, 35},
		{64, 59, 55, 50, 45, 40, 35, 30}
	};

	private static final Pattern INFORMATION = Pattern.compile("^\\s*(title|song|artist|band|album|author|composer|tabbed by|tab by|transcribed by|tempo|bpm|capo|time|time signature)\\s*[:=]\\s*(.*?)\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern TRACK = Pattern.compile("^\\s*track\\s+(\\d+)\\s*:\\s*(.*?)\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern CAPO = Pattern.compile("^\\s*capo\\b\\D{0,12}(\\d{1,2})(?!\\d).*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern SECTION = Pattern.compile("^\\s*(?:\\[([^\\]|]{1,40})\\]|((?:intro|verse|pre-?chorus|chorus|bridge|solo|outro|interlude|riff|refrain|coda|ending)\\b[^|]{0,20}?)):?\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern RHYTHM = Pattern.compile("([" + RHYTHM_LETTERS + "])(\\.{0,2})(\\d{0,2})", Pattern.CASE_INSENSITIVE);
	private static final Pattern CHORD = Pattern.compile("[A-G][#b]?(?:maj|min|m|M|dim|aug|sus|add|\\+|-|\\u00b0|\\d|[#b]\\d|\\(|\\))*(?:/[A-G][#b]?)?");
	private static final Pattern PALM_MUTE = Pattern.compile("P\\.?M\\.?[-.\\s]*(?:\\||(?=P)|$)?");
	private static final Pattern WORD = Pattern.compile("\\S+");

	private static class Part {
		private String name;
		private int[] tuning;
		private final List<Measure> measures = new ArrayList<Measure>();
	}

	private static class Measure {
		private ASCIITabSystem.Bar bar;
		private String section;
		private long length;	// 0: not known
		private final List<Beat> beats = new ArrayList<Beat>();
	}

	private static class Beat {
		private long position;
		private long time;
		private TGDuration duration;	// null if it is deduced from the time
		private boolean palmMute;
		private String chord;
		private List<ASCIITabSystem.Note> notes = new ArrayList<ASCIITabSystem.Note>();
	}

	private final TGFactory factory;
	private final TGSongManager manager;
	private final TGSong song;
	private final String[] lines;
	private final Map<String, Part> parts = new LinkedHashMap<String, Part>();
	private int tempo;
	private int capo;
	private int numerator = 4;
	private int denominator = 4;
	private String trackKey;	// null if tracks are not named in this file
	private String trackName;
	private String section;

	public ASCIITabParser(TGFactory factory, String text) {
		this.factory = factory;
		this.manager = new TGSongManager(factory);
		this.song = factory.newSong();
		this.lines = text.replace("\t", "        ").split("\\r\\n|\\r|\\n");
	}

	/** @return true if there is at least one line of tablature */
	public static boolean isTablature(String text) {
		int count = 0;
		if (text.indexOf('\0') < 0) {
			for (String line : text.split("\\r\\n|\\r|\\n")) {
				count = (ASCIITabSystem.parseLine(line) != null ? count + 1 : 0);
				if (count >= MIN_STRINGS) {
					return true;
				}
			}
		}
		return false;
	}

	public TGSong parse() throws IOException {
		int index = 0;
		int previousEnd = 0;
		while (index < this.lines.length) {
			List<ASCIITabSystem.Line> group = new ArrayList<ASCIITabSystem.Line>();
			while (index + group.size() < this.lines.length && group.size() < MAX_STRINGS) {
				ASCIITabSystem.Line line = ASCIITabSystem.parseLine(this.lines[index + group.size()]);
				if (line == null) {
					break;
				}
				group.add(line);
			}
			if (group.size() < MIN_STRINGS) {
				this.parseText(this.lines[index]);
				index++;
			} else {
				this.addSystem(new ASCIITabSystem(group), previousEnd, index, index + group.size());
				index += group.size();
				previousEnd = index;
			}
		}
		if (this.parts.isEmpty()) {
			throw new IOException("no tablature in this file");
		}
		this.createSong();
		return this.song;
	}

	private void parseText(String line) {
		Matcher track = TRACK.matcher(line);
		Matcher information = INFORMATION.matcher(line);
		Matcher capo = CAPO.matcher(line);
		Matcher section = SECTION.matcher(line);
		if (track.matches()) {
			this.trackKey = track.group(1);
			this.trackName = track.group(2);
		} else if (capo.matches()) {
			this.capo = Math.min(Integer.parseInt(capo.group(1)), TGTrack.MAX_CAPO);
		} else if (information.matches()) {
			this.parseInformation(information.group(1).toLowerCase(), information.group(2));
		} else if (section.matches()) {
			this.section = (section.group(1) != null ? section.group(1) : section.group(2)).trim();
		}
	}

	private void parseInformation(String name, String value) {
		if (name.equals("title") || name.equals("song")) {
			this.song.setName(value);
		} else if (name.equals("artist") || name.equals("band")) {
			this.song.setArtist(value);
		} else if (name.equals("album")) {
			this.song.setAlbum(value);
		} else if (name.equals("author") || name.equals("composer")) {
			this.song.setAuthor(value);
		} else if (name.endsWith("by")) {
			this.song.setTranscriber(value);
		} else if (name.startsWith("time")) {
			Matcher matcher = Pattern.compile("(\\d{1,2})/(1|2|4|8|16|32)\\b.*").matcher(value);
			if (matcher.matches() && Integer.parseInt(matcher.group(1)) > 0) {
				this.numerator = Integer.parseInt(matcher.group(1));
				this.denominator = Integer.parseInt(matcher.group(2));
			}
		} else {
			Matcher matcher = Pattern.compile("(\\d{2,3})\\b").matcher(value);
			if (matcher.find()) {
				this.tempo = Math.min(Math.max(Integer.parseInt(matcher.group(1)), 20), 320);
			}
		}
	}

	private long getDefaultLength() {
		return this.numerator * TGDuration.WHOLE_PRECISE_DURATION / this.denominator;
	}

	// ---- from text to beats

	private void addSystem(ASCIITabSystem system, int previousEnd, int first, int last) throws IOException {
		String key = (this.trackKey != null ? this.trackKey : "") + "/" + system.countStrings();
		Part part = this.parts.get(key);
		if (part == null) {
			part = new Part();
			part.name = this.trackName;
			this.parts.put(key, part);
		}
		if (part.tuning == null) {
			part.tuning = getTuning(system);
		}
		// lines above, up to the first one which is empty
		List<Matcher> rhythm = new ArrayList<Matcher>();
		List<Matcher> chords = new ArrayList<Matcher>();
		List<int[]> palmMutes = new ArrayList<int[]>();
		int events = 0;
		for (ASCIITabSystem.Bar bar : system.getBars()) {
			events += bar.getEvents().size();
		}
		for (int i = first - 1; i >= previousEnd && !this.lines[i].trim().isEmpty(); i--) {
			List<Matcher> found = findAll(RHYTHM, this.lines[i]);
			if (rhythm.isEmpty() && found != null && found.size() >= events) {
				rhythm = found;
			} else if (chords.isEmpty() && (found = findAll(CHORD, this.lines[i])) != null) {
				chords = found;
			}
			addPalmMutes(palmMutes, this.lines[i]);
		}
		if (last < this.lines.length) {
			addPalmMutes(palmMutes, this.lines[last]);
		}

		int padding = getPadding(system);
		for (ASCIITabSystem.Bar bar : system.getBars()) {
			List<Measure> measures = this.createMeasuresFromLetters(bar, rhythm);
			if (measures == null) {
				measures = this.createMeasuresFromSpaces(bar, padding);
			}
			for (Beat beat : beats(measures)) {
				for (ASCIITabSystem.Event event : bar.getEvents()) {
					if (event.getNotes() == beat.notes) {
						for (int[] range : palmMutes) {
							beat.palmMute |= (event.getEnd() > range[0] && event.getColumn() < range[1]);
						}
					}
				}
			}
			this.addChords(bar, measures, chords);
			measures.get(0).section = this.section;
			this.section = null;
			part.measures.addAll(measures);
			if (part.measures.size() > MAX_MEASURES) {
				throw new IOException("too many measures");
			}
		}
	}

	private static List<Beat> beats(List<Measure> measures) {
		List<Beat> beats = new ArrayList<Beat>();
		for (Measure measure : measures) {
			beats.addAll(measure.beats);
		}
		return beats;
	}

	/** @return null if another kind of word is found */
	private static List<Matcher> findAll(Pattern pattern, String line) {
		List<Matcher> list = new ArrayList<Matcher>();
		Matcher words = WORD.matcher(line);
		while (words.find()) {
			Matcher matcher = pattern.matcher(line);
			matcher.region(words.start(), words.end());
			if (!matcher.matches()) {
				return null;
			}
			list.add(matcher);
		}
		return (list.isEmpty() ? null : list);
	}

	private static void addPalmMutes(List<int[]> ranges, String line) {
		Matcher matcher = PALM_MUTE.matcher(line);
		while (matcher.find()) {
			ranges.add(new int[] {matcher.start(), matcher.end() - (matcher.group().endsWith("|") ? 1 : 0)});
		}
	}

	/** usual number of columns between a bar line and the first beat */
	private static int getPadding(ASCIITabSystem system) {
		int padding = Integer.MAX_VALUE;
		for (ASCIITabSystem.Bar bar : system.getBars()) {
			if (!bar.getEvents().isEmpty()) {
				padding = Math.min(padding, bar.getEvents().get(0).getColumn() - bar.getStart());
			}
		}
		return (padding <= 4 ? padding : 1);
	}

	/** @return null if there are no letters for this measure */
	private List<Measure> createMeasuresFromLetters(ASCIITabSystem.Bar bar, List<Matcher> letters) {
		Measure measure = new Measure();
		measure.bar = bar;
		int found = 0;
		for (Matcher letter : letters) {
			if (letter.start() < bar.getStart() || letter.start() >= bar.getEnd()) {
				continue;
			}
			Beat beat = new Beat();
			beat.position = measure.length;
			beat.duration = this.getDuration(letter);
			if (beat.duration == null) {
				return null;
			}
			beat.time = beat.duration.getPreciseTime();
			for (ASCIITabSystem.Event event : bar.getEvents()) {
				if (letter.start() >= event.getColumn() - 1 && letter.start() <= event.getEnd() && beat.notes.isEmpty() && !isUsed(measure, event)) {
					beat.notes = event.getNotes();
					found++;
				}
			}
			measure.beats.add(beat);
			measure.length += beat.time;
		}
		if (measure.beats.isEmpty() || found < bar.getEvents().size()) {
			return null;
		}
		return new ArrayList<Measure>(Arrays.asList(measure));
	}

	private static boolean isUsed(Measure measure, ASCIITabSystem.Event event) {
		for (Beat beat : measure.beats) {
			if (beat.notes == event.getNotes()) {
				return true;
			}
		}
		return false;
	}

	private TGDuration getDuration(Matcher letter) {
		TGDuration duration = this.factory.newDuration();
		duration.setValue(1 << RHYTHM_LETTERS.indexOf(letter.group(1).toLowerCase()));
		duration.setDotted(letter.group(2).length() == 1);
		duration.setDoubleDotted(letter.group(2).length() == 2);
		if (!letter.group(3).isEmpty()) {
			for (TGDivisionType division : TGDivisionType.DIVISION_TYPES) {
				if (division.getEnters() == Integer.parseInt(letter.group(3))) {
					duration.getDivision().copyFrom(division);
					return duration;
				}
			}
			return null;
		}
		return duration;
	}

	private List<Measure> createMeasuresFromSpaces(ASCIITabSystem.Bar bar, int padding) {
		List<Measure> measures = new ArrayList<Measure>();
		int count = bar.getEvents().size();
		if (count > MAX_EVENTS) {
			// there are no bar lines in this tablature. Most usual distance between notes is considered as an eighth
			int[] distances = new int[bar.getEnd() - bar.getStart() + 1];
			int unit = 1;
			for (int i = 1; i < count; i++) {
				int distance = bar.getEvents().get(i).getColumn() - bar.getEvents().get(i - 1).getColumn();
				distances[distance]++;
				unit = (distances[distance] > distances[unit] ? distance : unit);
			}
			int width = Math.max(1, (int) (unit * 2 * this.getDefaultLength() / QUARTER));
			int start = bar.getEvents().get(0).getColumn();
			for (int from = start; from < bar.getEnd(); from += width) {
				measures.add(this.createMeasure(bar, from, from + width));
			}
		} else {
			measures.add(this.createMeasure(bar, bar.getStart() + Math.max(0, padding), bar.getEnd()));
		}
		return measures;
	}

	private Measure createMeasure(ASCIITabSystem.Bar bar, int from, int to) {
		Measure measure = new Measure();
		measure.bar = bar;
		List<ASCIITabSystem.Event> events = new ArrayList<ASCIITabSystem.Event>();
		for (ASCIITabSystem.Event event : bar.getEvents()) {
			if (event.getColumn() >= from && event.getColumn() < to) {
				events.add(event);
			}
		}
		if (events.isEmpty()) {
			return measure;
		}
		long length = this.getDefaultLength();
		long[] positions = null;
		for (int i = 0; i < SUBDIVISIONS.length && positions == null; i++) {
			positions = getPositions(events, from, to, length, QUARTER / SUBDIVISIONS[i], MAX_COLUMN_ERROR);
		}
		for (int i = 0; i < SUBDIVISIONS.length && positions == null; i++) {
			positions = getPositions(events, from, to, length, QUARTER / SUBDIVISIONS[i], 2 * MAX_COLUMN_ERROR);
		}
		if (positions == null) {
			// spaces have no meaning: same duration for all notes
			int divisions = 4;
			while (divisions * length < events.size() * TGDuration.WHOLE_PRECISE_DURATION) {
				divisions *= 2;
			}
			positions = new long[events.size()];
			for (int i = 0; i < positions.length; i++) {
				positions[i] = i * TGDuration.WHOLE_PRECISE_DURATION / divisions;
			}
		}
		for (int i = 0; i < positions.length; i++) {
			Beat beat = new Beat();
			beat.position = positions[i];
			beat.time = (i + 1 < positions.length ? positions[i + 1] : length) - positions[i];
			beat.notes = events.get(i).getNotes();
			measure.beats.add(beat);
		}
		return measure;
	}

	/** @return null if notes do not match this grid */
	private static long[] getPositions(List<ASCIITabSystem.Event> events, int from, int to, long length, long unit, double maxError) {
		long[] positions = new long[events.size()];
		for (int i = 0; i < positions.length; i++) {
			double exact = (double) (events.get(i).getColumn() - from) * length / (to - from);
			long step = Math.round(exact / unit);
			positions[i] = step * unit;
			double error = Math.abs(exact - positions[i]) * (to - from) / length;
			if (error > maxError || positions[i] >= length || (i > 0 && positions[i] <= positions[i - 1])) {
				return null;
			}
		}
		return positions;
	}

	/** name of a chord is above a beat, or before it */
	private void addChords(ASCIITabSystem.Bar bar, List<Measure> measures, List<Matcher> chords) {
		List<Beat> beats = beats(measures);
		for (Matcher chord : chords) {
			if (chord.start() >= bar.getStart() - 1 && chord.start() < bar.getEnd() - 1) {
				Beat nearest = null;
				int distance = Integer.MAX_VALUE;
				for (Beat beat : beats) {
					for (ASCIITabSystem.Event event : bar.getEvents()) {
						int current = Math.abs(event.getColumn() - chord.start());
						if (event.getNotes() == beat.notes && beat.chord == null && current < distance) {
							distance = current;
							nearest = beat;
						}
					}
				}
				if (nearest != null) {
					nearest.chord = chord.group();
				}
			}
		}
	}

	/** names of strings do not tell the octave: each string is as close as possible to a usual tuning */
	private static int[] getTuning(ASCIITabSystem system) {
		int[] usual = null;
		for (int[] tuning : TUNINGS) {
			if (tuning.length == system.countStrings()) {
				boolean same = true;
				for (int i = 0; i < tuning.length; i++) {
					int tonic = getTonic(system.getLabel(i + 1));
					same &= (tonic == tuning[i] % 12);
				}
				if (same) {
					return tuning.clone();
				}
				usual = (usual == null ? tuning : usual);
			}
		}
		int[] result = usual.clone();
		for (int i = 0; i < result.length; i++) {
			int tonic = getTonic(system.getLabel(i + 1));
			if (tonic >= 0) {
				int distance = Math.floorMod(tonic - result[i], 12);
				result[i] += (distance > 5 ? distance - 12 : distance);
			}
		}
		return result;
	}

	private static int getTonic(String label) {
		if (label == null) {
			return -1;
		}
		String name = label.substring(0, 1).toUpperCase().replace("H", "B");
		int alteration = (label.endsWith("#") ? 1 : label.length() > 1 ? -1 : 0);
		return Math.floorMod(Arrays.asList(TONICS).indexOf(name) + alteration, 12);
	}

	// ---- from beats to song

	private void createSong() {
		int count = 0;
		for (Part part : this.parts.values()) {
			count = Math.max(count, part.measures.size());
		}
		long start = TGDuration.getPreciseStartingPoint();
		for (int m = 0; m < count; m++) {
			TGMeasureHeader header = this.factory.newHeader();
			header.setNumber(m + 1);
			header.getTimeSignature().setNumerator(this.numerator);
			header.getTimeSignature().getDenominator().setValue(this.denominator);
			if (this.tempo > 0) {
				header.getTempo().setQuarterValue(this.tempo);
			}
			this.setLength(header, m);
			for (Part part : this.parts.values()) {
				if (m < part.measures.size()) {
					this.setStructure(header, part.measures, m);
				}
			}
			header.setPreciseStart(start);
			header.setStart(TGDuration.toTime(start));
			this.song.addMeasureHeader(header);
			start += header.getPreciseLength();
		}
		for (Part part : this.parts.values()) {
			this.createTrack(part);
		}
	}

	/** letters may give another duration than the time signature */
	private void setLength(TGMeasureHeader header, int index) {
		long length = 0;
		for (Part part : this.parts.values()) {
			length = Math.max(length, index < part.measures.size() ? part.measures.get(index).length : 0);
		}
		if (length > 0 && length != header.getPreciseLength()) {
			for (int unit = 4; unit <= TGDuration.SHORTEST; unit *= 2) {
				long time = TGDuration.WHOLE_PRECISE_DURATION / unit;
				if (length % time == 0 || unit == TGDuration.SHORTEST) {
					header.getTimeSignature().setNumerator((int) ((length + time - 1) / time));
					header.getTimeSignature().getDenominator().setValue(unit);
					return;
				}
			}
		}
	}

	private void setStructure(TGMeasureHeader header, List<Measure> measures, int index) {
		Measure measure = measures.get(index);
		boolean first = (index == 0 || measures.get(index - 1).bar != measure.bar);
		boolean last = (index == measures.size() - 1 || measures.get(index + 1).bar != measure.bar);
		if (measure.bar.isRepeatOpen() && first) {
			header.setRepeatOpen(true);
		}
		if (measure.bar.getRepeatClose() > 0 && last) {
			header.setRepeatClose(measure.bar.getRepeatClose());
		}
		if (measure.section != null && !header.hasMarker()) {
			TGMarker marker = this.factory.newMarker();
			marker.setMeasure(header.getNumber());
			marker.setTitle(measure.section);
			header.setMarker(marker);
		}
	}

	private void createTrack(Part part) {
		TGTrack track = this.factory.newTrack();
		track.setNumber(this.song.countTracks() + 1);
		track.setName(part.name != null && !part.name.isEmpty() ? part.name : "Track " + track.getNumber());
		boolean bass = (part.tuning[0] < 50);
		TGChannel channel = this.manager.addChannel(this.song);
		channel.setProgram((short) (bass ? 33 : 25));	// fingered bass, steel guitar
		channel.setBank(TGChannel.DEFAULT_BANK);
		channel.setName(track.getName());
		track.setChannelId(channel.getChannelId());
		track.setCapo(bass ? 0 : this.capo);
		for (int i = 0; i < part.tuning.length; i++) {
			TGString string = this.factory.newString();
			string.setNumber(i + 1);
			string.setValue(part.tuning[i]);
			track.getStrings().add(string);
		}
		for (int m = 0; m < this.song.countMeasureHeaders(); m++) {
			TGMeasure measure = this.factory.newMeasure(this.song.getMeasureHeader(m));
			if (bass) {
				measure.setClef(TGMeasure.CLEF_BASS);
			}
			track.addMeasure(measure);
		}
		this.song.addTrack(track);
		for (int m = 0; m < track.countMeasures(); m++) {
			this.createBeats(track.getMeasure(m), m < part.measures.size() ? part.measures.get(m).beats : new ArrayList<Beat>());
		}
	}

	private void createBeats(TGMeasure measure, List<Beat> beats) {
		long position = 0;
		long length = measure.getPreciseLength();
		for (Beat beat : beats) {
			if (beat.position < position) {
				continue;
			}
			position = this.addBeats(measure, position, this.split(beat.position - position), null);
			List<TGDuration> durations = (beat.duration != null ? Arrays.asList(beat.duration) : this.split(beat.time));
			position = this.addBeats(measure, position, durations, beat);
		}
		this.addBeats(measure, position, this.split(length - position), null);
	}

	private List<TGDuration> split(long time) {
		List<TGDuration> durations = TGDuration.splitPreciseDuration(time, time, this.factory, null, null);
		return (durations != null ? durations : TGDuration.splitPreciseDurationApproximately(time, time, this.factory, null, null));
	}

	/** @param source null to add rests. @return new position */
	private long addBeats(TGMeasure measure, long from, List<TGDuration> durations, Beat source) {
		long position = from;
		for (TGDuration duration : durations) {
			TGBeat beat = this.factory.newBeat();
			beat.setPreciseStart(measure.getPreciseStart() + position);
			beat.setStart(TGDuration.toTime(beat.getPreciseStart()));
			TGVoice voice = beat.getVoice(0);
			voice.setEmpty(false);
			voice.getDuration().copyFrom(duration);
			if (source != null) {
				for (ASCIITabSystem.Note note : source.notes) {
					voice.addNote(this.createNote(note, source.palmMute, position > from));
				}
				if (source.chord != null && position == from) {
					TGChord chord = this.factory.newChord(measure.getTrack().stringCount());
					chord.setName(source.chord);
					beat.setChord(chord);
				}
			}
			measure.addBeat(beat);
			position += duration.getPreciseTime();
		}
		return position;
	}

	private TGNote createNote(ASCIITabSystem.Note source, boolean palmMute, boolean continued) {
		TGNote note = this.factory.newNote();
		note.setString(source.getString());
		note.setValue(source.getFret());
		note.setTiedNote(continued || source.isTied());
		TGNoteEffect effect = note.getEffect();
		effect.setVibrato(source.isVibrato());
		if (source.isDead()) {
			effect.setDeadNote(true);
		}
		effect.setPalmMute(palmMute);
		if (source.isHammer()) {
			effect.setHammer(true);
		}
		if (source.isSlide()) {
			effect.setSlide(true);
		}
		effect.setArticulation(TGArticulation.SLIDE_OUT_UP, source.isSlideOutUp());
		effect.setArticulation(TGArticulation.SLIDE_OUT_DOWN, source.isSlideOutDown());
		if (!continued) {
			effect.setGhostNote(source.isGhost());
			effect.setArticulation(TGArticulation.SLIDE_IN_BELOW, source.isSlideInBelow());
			effect.setArticulation(TGArticulation.SLIDE_IN_ABOVE, source.isSlideInAbove());
			if (source.isTapping()) {
				effect.setTapping(true);
			}
			if (source.isHarmonic()) {
				TGEffectHarmonic harmonic = this.factory.newEffectHarmonic();
				harmonic.setType(TGEffectHarmonic.TYPE_NATURAL);
				effect.setHarmonic(harmonic);
			}
			if (source.getBend() > 0) {
				effect.setBend(this.createBend(source));
			}
		}
		return note;
	}

	private TGEffectBend createBend(ASCIITabSystem.Note source) {
		int end = TGEffectBend.MAX_POSITION_LENGTH;
		TGEffectBend bend = this.factory.newEffectBend();
		if (source.isPreBend()) {
			bend.addPoint(0, source.getBend());
			bend.addPoint(end / 2, 0);
			bend.addPoint(end, 0);
		} else {
			bend.addPoint(0, 0);
			bend.addPoint(source.isRelease() ? end / 3 : end / 2, source.getBend());
			bend.addPoint(source.isRelease() ? 2 * end / 3 : end, source.getBend());
			if (source.isRelease()) {
				bend.addPoint(end, 0);
			}
		}
		return bend;
	}
}
