package app.tuxguitar.io.notation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;

/** ABC notation, version 2.1. Only the first tune of a file is read */
public class AbcFormat extends NotationFormat {

	private static final Pattern FIELD = Pattern.compile("^([A-Za-z+]):(.*)$");
	private static final Pattern ATTRIBUTE = Pattern.compile("(\\w+)=(\"[^\"]*\"|\\S+)");
	private static final Pattern NOTE = Pattern.compile("(\\^\\^|\\^|__|_|=)?([A-Ga-g])([,']*)");
	private static final Pattern LENGTH = Pattern.compile("(\\d*)(/*)(\\d*)");
	private static final Pattern TUPLET = Pattern.compile("\\((\\d+)(?::(\\d*))?(?::(\\d*))?");
	private static final Pattern KEY = Pattern.compile("^([A-G])([#b]?)\\s*([A-Za-z]*)");

	public AbcFormat() {
		super("ABC", "text/vnd.abc", "abc");
	}

	private static class RawEvent {
		private final Event event = new Event();
		private long duration;
	}

	private static class Voice {
		private Part part;
		private Measure measure;
		private final List<List<RawEvent>> layers = new ArrayList<List<RawEvent>>();
		private int layer;
		private int key;
		private Integer newKey;
		private int[] newTime;
		private double newTempo;
		private String clef;
		private int clefOctave;
		private boolean clefChanged = true;
		private long defaultLength;
		private int ending;
		private boolean repeatStart;
		private final Map<Integer, Integer> accidentals = new HashMap<Integer, Integer>();
		private int tupletActual;
		private int tupletNormal;
		private int tupletCount;
		private double broken = 1;
		private String chord;
		// for lyrics: notes, and null for bar lines
		private final List<Event> lineNotes = new ArrayList<Event>();

		private List<RawEvent> events() {
			while (this.layers.size() <= this.layer) {
				this.layers.add(new ArrayList<RawEvent>());
			}
			return this.layers.get(this.layer);
		}

		private boolean isEmpty() {
			return this.layers.stream().allMatch(List::isEmpty);
		}
	}

	private Score score;
	private Map<String, Voice> voices;
	private Voice voice;
	private long defaultLength;
	private int beats;
	private int beatType;
	private int key;
	private double tempo;

	// ---- reading

	@Override
	public synchronized Score read(byte[] content) throws IOException {
		this.score = new Score();
		this.voices = new LinkedHashMap<String, Voice>();
		this.voice = null;
		this.defaultLength = 0;
		this.beats = 4;
		this.beatType = 4;
		this.key = 0;
		this.tempo = 0;
		boolean body = false;
		int program = -1;
		for (String source : toText(content).split("\n")) {
			if (source.startsWith("%%MIDI program")) {
				String[] words = source.trim().split("\\s+");
				program = Math.min(127, Integer.parseInt("0" + words[words.length - 1].replaceAll("\\D", "")));
				if (this.voice != null) {
					this.voice.part.program = program;
				}
				continue;
			}
			int comment = source.indexOf('%');
			while (comment > 0 && source.charAt(comment - 1) == '\\') {
				comment = source.indexOf('%', comment + 1);
			}
			String line = (comment >= 0 ? source.substring(0, comment) : source).trim();
			if (line.isEmpty()) {
				if (body && comment < 0) {
					break;
				}
				continue;
			}
			Matcher field = FIELD.matcher(line);
			if (field.matches()) {
				char name = field.group(1).charAt(0);
				String value = field.group(2).trim();
				if (name == 'X' && body) {
					break;
				}
				if (name == 'w') {
					this.readLyrics(value);
				} else {
					this.readField(name, value, body);
				}
				body |= (name == 'K');
			} else if (body) {
				if (this.voice == null) {
					this.selectVoice("1", "");
				}
				this.voice.lineNotes.clear();
				this.readMusic(line);
			}
		}
		for (Voice each : this.voices.values()) {
			if (!each.isEmpty()) {
				this.closeMeasure(each);
			}
			if (program >= 0 && this.voices.size() == 1) {
				each.part.program = program;
			}
			if (!each.part.measures.isEmpty() && each.part.measures.size() > 1) {
				// upbeat
				Measure first = each.part.measures.get(0);
				first.pickup = (first.beats > 0 && first.getDuration() > 0 && first.getDuration() < Score.WHOLE * first.beats / first.beatType);
			}
			each.part.measures.removeIf(measure -> measure.voices.isEmpty() && each.part.measures.indexOf(measure) == each.part.measures.size() - 1);
		}
		this.score.parts.removeIf(part -> part.measures.isEmpty());
		return this.score;
	}

	private void readField(char name, String value, boolean body) {
		switch (name) {
			case 'T':
				this.score.title = (this.score.title.isEmpty() ? value : this.score.title);
				break;
			case 'C':
				this.score.composer = (this.score.composer.isEmpty() ? value : this.score.composer);
				break;
			case 'L': {
				String[] fraction = value.split("/");
				long length = Score.WHOLE * parse(fraction[0], 1) / (fraction.length > 1 ? parse(fraction[1], 8) : 1);
				if (body && this.voice != null) {
					this.voice.defaultLength = length;
				} else {
					this.defaultLength = length;
				}
				break;
			}
			case 'M':
				this.readMeter(value);
				break;
			case 'Q':
				this.readTempo(value);
				break;
			case 'V': {
				String[] words = value.split("\\s+", 2);
				this.selectVoice(words[0], words.length > 1 ? words[1] : "");
				break;
			}
			case 'K':
				this.readKey(value, body);
				break;
			default:
				break;
		}
	}

	private static int parse(String text, int defaultValue) {
		try {
			return Integer.parseInt(text.trim());
		} catch (NumberFormatException e) {
			return defaultValue;
		}
	}

	private void readMeter(String value) {
		int numerator = 4;
		int denominator = 4;
		if (value.startsWith("C|")) {
			numerator = 2;
			denominator = 2;
		} else if (!value.startsWith("C")) {
			String[] fraction = value.replaceAll("[()\\s]", "").split("/");
			numerator = 0;
			for (String term : fraction[0].split("\\+")) {
				numerator += parse(term, 0);
			}
			denominator = (fraction.length > 1 ? parse(fraction[1], 4) : 4);
			if (numerator <= 0 || denominator <= 0) {
				return;	// free meter
			}
		}
		if (this.voice != null) {
			this.voice.newTime = new int[] {numerator, denominator};
		} else {
			this.beats = numerator;
			this.beatType = denominator;
		}
	}

	private void readTempo(String value) {
		Matcher matcher = Pattern.compile("(?:(\\d+)/(\\d+)[\\s\\d/]*=\\s*)?(\\d+(?:\\.\\d+)?)").matcher(value.replaceAll("\"[^\"]*\"", ""));
		if (matcher.find()) {
			double quarters = Double.parseDouble(matcher.group(3)) * (matcher.group(1) != null ? 4.0 * parse(matcher.group(1), 1) / parse(matcher.group(2), 4) : 1);
			if (this.voice != null && !this.voice.part.measures.isEmpty()) {
				this.voice.newTempo = quarters;
			} else {
				this.tempo = quarters;
			}
		}
	}

	private void readKey(String value, boolean body) {
		Matcher matcher = KEY.matcher(value);
		Integer found = null;
		if (matcher.find()) {
			String mode = matcher.group(3).toLowerCase();
			mode = (mode.length() > 3 ? mode.substring(0, 3) : mode);
			int shift = 0;
			if (mode.equals("m") || mode.equals("min") || mode.equals("aeo")) shift = -3;
			else if (mode.equals("mix")) shift = -1;
			else if (mode.equals("dor")) shift = -2;
			else if (mode.equals("phr")) shift = -4;
			else if (mode.equals("lyd")) shift = 1;
			else if (mode.equals("loc")) shift = -5;
			found = Math.max(-7, Math.min(7, Score.getMajorKey(matcher.group(1).charAt(0), matcher.group(2).equals("#") ? 1 : matcher.group(2).equals("b") ? -1 : 0) + shift));
		} else if (value.isEmpty() || value.startsWith("none")) {
			found = 0;
		}
		if (found != null) {
			if (body && this.voice != null) {
				this.voice.newKey = found;
			} else {
				this.key = found;
				for (Voice each : this.voices.values()) {
					each.key = found;
				}
			}
		}
		if (body && this.voice != null) {
			this.readClef(this.voice, value);
		} else if (!body && this.voices.isEmpty() && value.contains("clef=")) {
			this.selectVoice("1", value);
		}
	}

	private void readClef(Voice target, String attributes) {
		Matcher matcher = ATTRIBUTE.matcher(attributes);
		while (matcher.find()) {
			String value = matcher.group(2).replace("\"", "");
			if (matcher.group(1).equals("clef")) {
				String previous = target.clef;
				target.clef = (value.startsWith("bass") ? "F4" : value.startsWith("alto") ? "C3" : value.startsWith("tenor") ? "C4" : "G2");
				target.clefOctave = (value.endsWith("-8") ? -1 : value.endsWith("+8") ? 1 : 0);
				target.clefChanged |= !target.clef.equals(previous);
				target.part.percussion |= value.startsWith("perc");
			} else if (matcher.group(1).equals("name") || (matcher.group(1).equals("nm") && target.part.name.isEmpty())) {
				target.part.name = value;
			}
		}
	}

	private void selectVoice(String id, String attributes) {
		this.voice = this.voices.get(id);
		if (this.voice == null) {
			this.voice = new Voice();
			this.voice.part = new Part("");
			this.voice.key = this.key;
			this.voices.put(id, this.voice);
			this.score.parts.add(this.voice.part);
		}
		this.readClef(this.voice, attributes);
	}

	private Measure getMeasure(Voice target) {
		if (target.measure == null) {
			boolean first = target.part.measures.isEmpty();
			target.measure = target.part.addMeasure();
			if (first) {
				target.measure.key = target.key = (target.newKey != null ? target.newKey : this.key);
				target.measure.beats = (target.newTime != null ? target.newTime[0] : this.beats);
				target.measure.beatType = (target.newTime != null ? target.newTime[1] : this.beatType);
				target.measure.tempo = this.tempo;
				if (target.defaultLength == 0) {
					target.defaultLength = (this.defaultLength != 0 ? this.defaultLength : 4 * this.beats < 3 * this.beatType ? Score.WHOLE / 16 : Score.WHOLE / 8);
				}
			} else {
				if (target.newKey != null) {
					target.measure.key = target.key = target.newKey;
				}
				if (target.newTime != null) {
					target.measure.beats = target.newTime[0];
					target.measure.beatType = target.newTime[1];
				}
				target.measure.tempo = target.newTempo;
			}
			target.newKey = null;
			target.newTime = null;
			target.newTempo = 0;
			if (target.clef != null && target.clefChanged) {
				target.measure.clef = target.clef;
				target.measure.clefOctave = target.clefOctave;
				target.clefChanged = false;
			}
			target.measure.repeatStart = target.repeatStart;
			target.repeatStart = false;
			target.measure.ending = target.ending;
		}
		return target.measure;
	}

	private void closeMeasure(Voice target) {
		if (target.isEmpty()) {
			return;
		}
		Measure measure = this.getMeasure(target);
		for (List<RawEvent> layer : target.layers) {
			List<Event> events = new ArrayList<Event>();
			for (RawEvent raw : layer) {
				Score.add(events, raw.event, raw.duration);
			}
			if (!events.isEmpty()) {
				measure.voices.add(events);
			}
		}
		target.layers.clear();
		target.layer = 0;
		target.measure = null;
		target.accidentals.clear();
		target.lineNotes.add(null);
	}

	private void readMusic(String line) {
		int i = 0;
		while (i < line.length()) {
			char c = line.charAt(i);
			String rest = line.substring(i);
			if (c == '[' && rest.matches("^\\[[A-Za-z]:.*")) {
				int end = line.indexOf(']', i);
				end = (end < 0 ? line.length() : end);
				this.readField(line.charAt(i + 1), line.substring(i + 3, end).trim(), true);
				i = end + 1;
			} else if (c == '|' || c == ':' || rest.startsWith("[|") || rest.matches("^\\[\\d.*")) {
				i += this.readBarLine(rest);
			} else if (c == '"') {
				int end = line.indexOf('"', i + 1);
				end = (end < 0 ? line.length() : end);
				String text = line.substring(Math.min(i + 1, end), end).trim();
				if (text.matches("[A-G].*")) {
					this.voice.chord = text;
				}
				i = end + 1;
			} else if ((c == '!' || c == '+') && line.indexOf(c, i + 1) > 0) {
				i = line.indexOf(c, i + 1) + 1;
			} else if (c == '(' && i + 1 < line.length() && Character.isDigit(line.charAt(i + 1))) {
				Matcher matcher = TUPLET.matcher(rest);
				matcher.find();
				int actual = parse(matcher.group(1), 3);
				Measure measure = this.getMeasure(this.voice);
				boolean compound = ((measure.beats > 0 ? measure.beats : this.beats) % 3 == 0 && (measure.beatType > 0 ? measure.beatType : this.beatType) == 8);
				int normal = (actual == 2 || actual == 4 || actual == 8 ? 3 : actual == 3 || actual == 6 ? 2 : compound ? 3 : 2);
				this.voice.tupletActual = actual;
				this.voice.tupletNormal = parse(String.valueOf(matcher.group(2)), normal);
				this.voice.tupletCount = parse(String.valueOf(matcher.group(3)), actual);
				i += matcher.end();
			} else if (c == '{') {
				int end = line.indexOf('}', i);
				end = (end < 0 ? line.length() : end);
				Matcher matcher = NOTE.matcher(line.substring(i, end));
				while (matcher.find()) {
					RawEvent raw = new RawEvent();
					raw.event.grace = true;
					raw.event.type = 8;
					raw.event.pitches.add(this.getPitch(matcher));
					this.voice.events().add(raw);
				}
				i = end + 1;
			} else if (c == '>' || c == '<') {
				int count = 1;
				while (i + count < line.length() && line.charAt(i + count) == c) {
					count ++;
				}
				double shorter = 1.0 / (1 << count);
				List<RawEvent> events = this.voice.events();
				if (!events.isEmpty()) {
					RawEvent last = events.get(events.size() - 1);
					last.duration = Math.round(last.duration * (c == '>' ? 2 - shorter : shorter));
					this.voice.broken = (c == '>' ? shorter : 2 - shorter);
				}
				i += count;
			} else if (c == '&') {
				this.voice.layer ++;
				i ++;
			} else if (c == '-') {
				List<RawEvent> events = this.voice.events();
				if (!events.isEmpty()) {
					events.get(events.size() - 1).event.pitches.forEach(pitch -> pitch.tieStart = true);
				}
				i ++;
			} else if (c == '[' || c == 'z' || c == 'x' || c == 'Z' || c == 'X' || NOTE.matcher(rest).lookingAt()) {
				i += this.readEvent(rest);
			} else {
				// decorations, slurs, spaces
				i ++;
			}
		}
	}

	private int readBarLine(String text) {
		int length = 0;
		while (length < text.length() && ("|:]".indexOf(text.charAt(length)) >= 0 || (text.charAt(length) == '[' && text.startsWith("[|", length)))) {
			length ++;
		}
		String bar = text.substring(0, length);
		int before = 0;
		int after = 0;
		if (bar.matches(":+") && bar.length() > 1) {
			before = bar.length() / 2;
			after = before;
		} else {
			while (before < bar.length() && bar.charAt(before) == ':') {
				before ++;
			}
			while (after < bar.length() - before && bar.charAt(bar.length() - 1 - after) == ':') {
				after ++;
			}
		}
		Voice target = this.voice;
		boolean closed = !target.isEmpty();
		if (closed) {
			Measure measure = this.getMeasure(target);
			if (before > 0) {
				measure.repeatEnd = before + 1;
			}
			this.closeMeasure(target);
		} else if (before > 0 && !target.part.measures.isEmpty()) {
			target.part.measures.get(target.part.measures.size() - 1).repeatEnd = before + 1;
		}
		if (after > 0) {
			target.repeatStart = true;
		}
		if (before > 0 || after > 0 || bar.contains("||") || bar.contains("]")) {
			target.ending = 0;
		}
		// 1, 2 or [1, [2
		Matcher ending = Pattern.compile("^\\s*\\[?(\\d[\\d,\\-]*)").matcher(text.substring(length));
		if (ending.find()) {
			target.ending = ScoreConverter.getEnding(ending.group(1));
			length += ending.end();
		}
		return Math.max(1, length);
	}

	private Pitch getPitch(Matcher matcher) {
		char letter = matcher.group(2).charAt(0);
		int octave = (Character.isUpperCase(letter) ? 4 : 5);
		for (char mark : matcher.group(3).toCharArray()) {
			octave += (mark == '\'' ? 1 : -1);
		}
		Pitch pitch = new Pitch(Character.toUpperCase(letter), 0, octave);
		String accidental = matcher.group(1);
		if (accidental != null) {
			pitch.alter = (accidental.equals("=") ? 0 : (accidental.charAt(0) == '^' ? 1 : -1) * accidental.length());
			this.voice.accidentals.put(pitch.getPosition(), pitch.alter);
		} else {
			this.getMeasure(this.voice);	// key may be modified by a new measure
			pitch.alter = this.voice.accidentals.getOrDefault(pitch.getPosition(), Score.getKeyAlter(this.voice.key, pitch.step));
		}
		return pitch;
	}

	/** @return multiplier of default length */
	private static double getLength(Matcher matcher) {
		double length = (matcher.group(1).isEmpty() ? 1 : parse(matcher.group(1), 1));
		int slashes = matcher.group(2).length();
		if (!matcher.group(3).isEmpty()) {
			return length / Math.max(1, parse(matcher.group(3), 1));
		}
		return length / (1 << slashes);
	}

	private int readEvent(String text) {
		Voice target = this.voice;
		this.getMeasure(target);
		RawEvent raw = new RawEvent();
		double length = 1;
		int position = 0;
		char c = text.charAt(0);
		if (c == '[') {
			position = 1;
			boolean first = true;
			while (position < text.length() && text.charAt(position) != ']') {
				Matcher note = NOTE.matcher(text).region(position, text.length());
				if (note.lookingAt()) {
					Pitch pitch = this.getPitch(note);
					raw.event.pitches.add(pitch);
					Matcher noteLength = LENGTH.matcher(text).region(note.end(), text.length());
					noteLength.lookingAt();
					length = (first ? getLength(noteLength) : length);
					first = false;
					position = noteLength.end();
					if (position < text.length() && text.charAt(position) == '-') {
						pitch.tieStart = true;
						position ++;
					}
				} else {
					position ++;
				}
			}
			position ++;
		} else if (c == 'z' || c == 'x' || c == 'Z' || c == 'X') {
			raw.event.hidden = Character.toLowerCase(c) == 'x';
			position = 1;
		} else {
			Matcher note = NOTE.matcher(text);
			note.lookingAt();
			raw.event.pitches.add(this.getPitch(note));
			position = note.end();
		}
		Matcher matcher = LENGTH.matcher(text).region(Math.min(position, text.length()), text.length());
		matcher.lookingAt();
		length *= getLength(matcher);
		position = matcher.end();

		if (c == 'Z' || c == 'X') {
			// complete measures
			int[] time = this.getCurrentTime(target);
			for (int i = 0; i < Math.max(1, (int) length); i++) {
				RawEvent rest = new RawEvent();
				rest.duration = Score.WHOLE * time[0] / time[1];
				this.getMeasure(target);
				target.events().add(rest);
				if (i + 1 < (int) length) {
					this.closeMeasure(target);
				}
			}
			return position;
		}
		raw.duration = Math.round(target.defaultLength * length * target.broken);
		target.broken = 1;
		if (target.tupletCount > 0) {
			int actual = target.tupletActual;
			int normal = target.tupletNormal;
			// usual notation: 5 in the time of 4 shorter notes, instead of 2
			while (normal * 2 < actual) {
				normal *= 2;
			}
			raw.event.actual = actual;
			raw.event.normal = normal;
			raw.duration = raw.duration * target.tupletNormal / actual;
			target.tupletCount --;
		}
		raw.event.chord = target.chord;
		target.chord = null;
		target.events().add(raw);
		if (!raw.event.isRest() && target.layer == 0) {
			target.lineNotes.add(raw.event);
		}
		return position;
	}

	private int[] getCurrentTime(Voice target) {
		this.getMeasure(target);
		for (int m = target.part.measures.size() - 1; m >= 0; m--) {
			if (target.part.measures.get(m).beats > 0) {
				return new int[] {target.part.measures.get(m).beats, target.part.measures.get(m).beatType};
			}
		}
		return new int[] {this.beats, this.beatType};
	}

	private void readLyrics(String text) {
		if (this.voice == null) {
			return;
		}
		List<Event> notes = this.voice.lineNotes;
		int note = 0;
		Matcher matcher = Pattern.compile("\\||\\*|_|-|(?:\\\\-|[^\\s|*_\\-])+").matcher(text);
		Event last = null;
		boolean used = false;
		while (matcher.find()) {
			String token = matcher.group();
			if (token.equals("|")) {
				while (note < notes.size() && notes.get(note) != null) {
					note ++;
				}
				note ++;
				continue;
			}
			if (token.equals("-")) {
				if (last != null) {
					if (last.lyricContinues) {
						note = next(notes, note) + 1;	// 2 notes on the same syllable
					}
					last.lyricContinues = true;
				}
				continue;
			}
			note = next(notes, note);
			if (note >= notes.size()) {
				break;
			}
			if (!token.equals("*") && !token.equals("_")) {
				last = notes.get(note);
				used = true;
				if (last.lyric == null) {
					last.lyric = token.replace("\\-", "-").replace('~', ' ');
				}
			}
			note ++;
		}
		if (used && last != null && !text.endsWith("-")) {
			last.lyricContinues = false;
		}
	}

	private static int next(List<Event> notes, int index) {
		int next = index;
		while (next < notes.size() && notes.get(next) == null) {
			next ++;
		}
		return next;
	}

	// ---- writing

	private static final int MEASURES_PER_LINE = 4;

	@Override
	public byte[] write(Score source) {
		StringBuilder text = new StringBuilder("%abc-2.1\nX:1\n");
		text.append("T:" + line(source.title) + "\n");
		text.append(source.composer.isEmpty() ? "" : "C:" + line(source.composer) + "\n");
		List<Part> parts = source.getPitchedParts();
		Measure first = (parts.isEmpty() ? new Measure() : parts.get(0).measures.get(0));
		text.append("M:" + Math.max(1, first.beats) + "/" + Math.max(1, first.beatType) + "\nL:1/8\n");
		if (first.tempo > 0) {
			text.append("Q:1/4=" + format(first.tempo) + "\n");
		}
		text.append("K:" + Score.getMajorKeyName(first.key == null ? 0 : first.key) + "\n");
		for (int p = 0; p < parts.size(); p++) {
			Part part = parts.get(p);
			text.append("V:" + (p + 1) + " name=\"" + line(part.name).replace('"', '\'') + "\"" + getClefName(part.measures.get(0)) + "\n");
			text.append("%%MIDI program " + part.program + "\n");
			int key = 0;
			StringBuilder lyrics = new StringBuilder();
			boolean hasLyrics = false;
			for (int m = 0; m < part.measures.size(); m++) {
				Measure measure = part.measures.get(m);
				key = (measure.key != null ? measure.key : key);
				if (m > 0) {
					text.append(measure.key != null ? "[K:" + Score.getMajorKeyName(measure.key) + "]" : "");
					text.append(measure.beats > 0 ? "[M:" + measure.beats + "/" + measure.beatType + "]" : "");
					text.append(measure.tempo > 0 ? "[Q:1/4=" + format(measure.tempo) + "]" : "");
					text.append(measure.clef != null ? "[K:" + getClefName(measure).trim() + "]" : "");
				}
				Measure previous = (m > 0 ? part.measures.get(m - 1) : null);
				if (measure.repeatStart) {
					text.append("|:");
				}
				if (measure.ending != 0 && (previous == null || previous.ending != measure.ending || previous.repeatEnd > 0)) {
					text.append("[" + ScoreConverter.getEndingNumbers(measure.ending) + " ");
				}
				for (int v = 0; v < measure.voices.size(); v++) {
					text.append(v > 0 ? " & " : "");
					this.writeVoice(text, measure.voices.get(v), key);
				}
				if (measure.voices.isEmpty()) {
					text.append("Z");
				}
				if (!measure.voices.isEmpty()) {
					for (Event event : measure.voices.get(0)) {
						if (!event.isRest() && !event.grace) {
							hasLyrics |= (event.lyric != null);
							lyrics.append(event.lyric == null ? "* " : event.lyric.replace("-", "\\-").replace(' ', '~') + (event.lyricContinues ? "- " : " "));
						}
					}
				}
				Measure next = (m + 1 < part.measures.size() ? part.measures.get(m + 1) : null);
				if (measure.repeatEnd > 0) {
					text.append(" " + ":::::::::".substring(0, Math.min(9, Math.max(1, measure.repeatEnd - 1))) + "|");
				} else {
					text.append(next == null ? " |]" : measure.ending != 0 && next.ending == 0 ? " ||" : " |");
				}
				if (next == null || (m + 1) % MEASURES_PER_LINE == 0) {
					text.append("\n" + (hasLyrics ? "w: " + lyrics.toString().trim() + "\n" : ""));
					lyrics.setLength(0);
					hasLyrics = false;
				} else {
					text.append(" ");
				}
			}
		}
		return toBytes(text);
	}

	private static String format(double value) {
		return (value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value));
	}

	private static String getClefName(Measure measure) {
		String clef = (measure.clef == null ? "G2" : measure.clef);
		return " clef=" + (clef.startsWith("F") ? "bass" : clef.equals("C4") ? "tenor" : clef.startsWith("C") ? "alto" : "treble");
	}

	private void writeVoice(StringBuilder text, List<Event> events, int key) {
		Map<Integer, Integer> accidentals = new HashMap<Integer, Integer>();
		int tuplet = 0;
		for (int i = 0; i < events.size(); i++) {
			Event event = events.get(i);
			text.append(i > 0 && !events.get(i - 1).grace && tuplet == 0 ? " " : "");
			if (event.grace) {
				text.append("{");
				appendPitches(text, event, key, accidentals);
				text.append("}");
				continue;
			}
			if (event.actual != event.normal && tuplet == 0) {
				tuplet = Score.getTupletSize(events, i);
				text.append("(" + event.actual + ":" + event.normal + ":" + tuplet);
			}
			tuplet = Math.max(0, tuplet - 1);
			text.append(event.chord != null ? "\"" + event.chord + "\"" : "");
			if (event.isRest()) {
				text.append(event.hidden ? "x" : "z");
			} else {
				appendPitches(text, event, key, accidentals);
			}
			// number of 64th, or 256th with dots
			long numerator = event.getDuration() * event.actual / event.normal;
			long denominator = Score.WHOLE / 8;
			while (numerator % 2 == 0 && denominator % 2 == 0) {
				numerator /= 2;
				denominator /= 2;
			}
			long divisor = gcd(numerator, denominator);
			numerator /= divisor;
			denominator /= divisor;
			text.append(numerator == 1 ? "" : String.valueOf(numerator)).append(denominator == 1 ? "" : "/" + denominator);
			if (event.pitches.stream().anyMatch(pitch -> pitch.tieStart)) {
				text.append("-");
			}
		}
	}

	private static long gcd(long a, long b) {
		return (b == 0 ? a : gcd(b, a % b));
	}

	private static void appendPitches(StringBuilder text, Event event, int key, Map<Integer, Integer> accidentals) {
		text.append(event.pitches.size() > 1 ? "[" : "");
		for (Pitch pitch : event.pitches) {
			if (accidentals.getOrDefault(pitch.getPosition(), Score.getKeyAlter(key, pitch.step)) != pitch.alter) {
				text.append(pitch.alter == 0 ? "=" : pitch.alter > 0 ? "^^".substring(0, Math.min(2, pitch.alter)) : "__".substring(0, Math.min(2, -pitch.alter)));
				accidentals.put(pitch.getPosition(), pitch.alter);
			}
			text.append(pitch.octave >= 5 ? Character.toLowerCase(pitch.step) : pitch.step);
			for (int octave = 5; octave < pitch.octave; octave++) {
				text.append("'");
			}
			for (int octave = 4; octave > pitch.octave; octave--) {
				text.append(",");
			}
		}
		text.append(event.pitches.size() > 1 ? "]" : "");
	}
}
