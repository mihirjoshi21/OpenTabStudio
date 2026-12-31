package app.tuxguitar.io.notation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;

/** Plaine and Easie code: one voice only. Fields are written on lines (@data: ...), or in a JSON object */
public class PaeFormat extends NotationFormat {

	private static final String SHARPS = "FCGDAEB";
	private static final String FLATS = "BEADGCF";
	private static final Pattern FIELD = Pattern.compile("(?m)^@(\\w+):(.*)$");
	private static final Pattern JSON_FIELD = Pattern.compile("\"(\\w+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

	public PaeFormat() {
		super("Plaine & Easie", "text/x-plaine-and-easie", "pae");
	}

	@Override
	public boolean isDetected(byte[] content) {
		if (content.length > 1000000) {
			return false;
		}
		Map<String, String> fields = getFields(toText(content));
		return (fields.containsKey("data") && (fields.containsKey("clef") || fields.containsKey("timesig") || fields.containsKey("keysig")));
	}

	private static Map<String, String> getFields(String text) {
		Map<String, String> fields = new HashMap<String, String>();
		boolean json = text.trim().startsWith("{");
		Matcher matcher = (json ? JSON_FIELD : FIELD).matcher(text);
		while (matcher.find()) {
			String value = matcher.group(2).trim();
			fields.putIfAbsent(matcher.group(1).toLowerCase(), json ? value.replaceAll("\\\\(.)", "$1") : value);
		}
		return fields;
	}

	// ---- reading

	private String data;
	private int position;
	private Part part;
	private Measure measure;
	private List<Event> events;
	private int key;
	private int octave;
	private final List<long[]> pattern = new ArrayList<long[]>();	// durations of next notes: type, dots
	private int patternIndex;
	private final Map<Integer, Integer> accidentals = new HashMap<Integer, Integer>();

	@Override
	public synchronized Score read(byte[] content) {
		Map<String, String> fields = getFields(toText(content));
		Score score = new Score();
		score.title = fields.getOrDefault("title", "");
		score.composer = fields.getOrDefault("composer", "");
		this.part = new Part("");
		score.parts.add(this.part);
		this.data = fields.getOrDefault("data", "");
		this.position = 0;
		this.octave = 4;
		this.pattern.clear();
		this.pattern.add(new long[] {'4', 0});
		this.patternIndex = 0;
		this.measure = this.part.addMeasure();
		this.events = this.measure.voice(0);
		this.accidentals.clear();
		this.setClef(fields.getOrDefault("clef", "G-2"));
		this.key = getKey(fields.getOrDefault("keysig", ""));
		this.measure.key = this.key;
		this.setTime(fields.getOrDefault("timesig", ""));
		this.readData();
		if (this.events.isEmpty() && this.part.measures.size() > 1) {
			this.part.measures.remove(this.part.measures.size() - 1);
		}
		Measure first = this.part.measures.get(0);
		first.pickup = (this.part.measures.size() > 1 && first.beats > 0 && first.getDuration() < Score.WHOLE * first.beats / first.beatType);
		return score;
	}

	private void setClef(String clef) {
		Matcher matcher = Pattern.compile("([GCFg])[\\-+](\\d)").matcher(clef);
		if (matcher.find()) {
			this.measure.clef = matcher.group(1).toUpperCase() + matcher.group(2);
			this.measure.clefOctave = (matcher.group(1).equals("g") ? -1 : 0);
		}
	}

	private static int getKey(String text) {
		int count = 0;
		boolean flat = false;
		for (char c : text.toCharArray()) {
			if (c == 'b') {
				flat = true;
			} else if (Character.isUpperCase(c)) {
				count ++;
			} else if (c == 'n') {
				return 0;
			}
		}
		return Math.min(7, count) * (flat ? -1 : 1);
	}

	private void setTime(String text) {
		Matcher matcher = Pattern.compile("(\\d+)(?:/(\\d+))?").matcher(text);
		if (text.startsWith("c/")) {
			this.measure.beats = 2;
			this.measure.beatType = 2;
		} else if (matcher.find()) {
			this.measure.beats = Integer.parseInt(matcher.group(1));
			this.measure.beatType = (matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2)));
		} else {
			this.measure.beats = 4;
			this.measure.beatType = 4;
		}
	}

	private char peek() {
		return (this.position < this.data.length() ? this.data.charAt(this.position) : '\0');
	}

	private String readUntilSpace() {
		int start = ++this.position;
		while (this.position < this.data.length() && !Character.isWhitespace(peek())) {
			this.position ++;
		}
		return this.data.substring(start, this.position);
	}

	private void readData() {
		boolean grace = false;	// next note only
		boolean graces = false;	// until r
		boolean chord = false;
		while (this.position < this.data.length()) {
			char c = peek();
			if (c == '%') {
				this.setClef(this.readUntilSpace());
			} else if (c == '$') {
				this.key = getKey(this.readUntilSpace());
				this.measure.key = this.key;
			} else if (c == '@') {
				this.setTime(this.readUntilSpace());
			} else if (c == '/' || (c == ':' && this.position + 1 < this.data.length() && this.data.charAt(this.position + 1) == '/')) {
				this.readBarLine();
			} else if (c == '\'' || c == ',') {
				int count = 0;
				while (peek() == c) {
					count ++;
					this.position ++;
				}
				this.octave = (c == '\'' ? 3 + count : 4 - count);
			} else if (Character.isDigit(c)) {
				this.readDurations();
			} else if (c == '(') {
				if (!this.readTuplet()) {
					this.position ++;	// fermata
				}
			} else if (c == '=') {
				this.position ++;
				int count = 0;
				while (Character.isDigit(peek())) {
					count = 10 * count + peek() - '0';
					this.position ++;
				}
				this.addMeasureRests(Math.max(1, count));
			} else if (c == '-') {
				this.position ++;
				Event rest = new Event();
				Score.add(this.events, rest, this.nextDuration());
			} else if (c == 'g') {
				grace = true;
				this.position ++;
			} else if (c == 'q') {
				graces = (this.data.startsWith("qq", this.position));
				grace = true;
				this.position += (graces ? 2 : 1);
			} else if (c == 'r') {
				graces = false;
				this.position ++;
			} else if (c == '^') {
				chord = true;
				this.position ++;
			} else if (c == '+') {
				if (!this.events.isEmpty()) {
					this.events.get(this.events.size() - 1).pitches.forEach(pitch -> pitch.tieStart = true);
				}
				this.position ++;
			} else if ("xbnABCDEFG".indexOf(c) >= 0) {
				Pitch pitch = this.readPitch();
				if (pitch == null) {
					continue;
				}
				if (chord && !this.events.isEmpty()) {
					this.events.get(this.events.size() - 1).pitches.add(pitch);
				} else {
					Event event = new Event();
					event.pitches.add(pitch);
					event.grace = (grace || graces);
					event.type = 8;
					Score.add(this.events, event, event.grace ? 0 : this.nextDuration());
				}
				chord = false;
				grace = false;
			} else {
				// beams, trills, spaces
				this.position ++;
			}
		}
	}

	private Pitch readPitch() {
		Integer alter = null;
		while ("xbn".indexOf(peek()) >= 0 && peek() != '\0') {
			alter = (peek() == 'n' ? 0 : (alter == null ? 0 : alter) + (peek() == 'x' ? 1 : -1));
			this.position ++;
		}
		char step = peek();
		if (step < 'A' || step > 'G') {
			return null;
		}
		this.position ++;
		Pitch pitch = new Pitch(step, 0, this.octave);
		if (alter != null) {
			this.accidentals.put(pitch.getPosition(), alter);
		}
		pitch.alter = this.accidentals.getOrDefault(pitch.getPosition(), Score.getKeyAlter(this.key, step));
		return pitch;
	}

	private static int getType(char digit) {
		switch (digit) {
			case '2': return 2;
			case '4': return 4;
			case '8': return 8;
			case '6': return 16;
			case '3': return 32;
			case '5': return 64;
			case '7': return 128;
			default: return 1;
		}
	}

	/** 0 and 9 are longer than a whole note */
	private static long getDuration(char digit, int dots) {
		long duration = (digit == '0' ? 4 * Score.WHOLE : digit == '9' ? 2 * Score.WHOLE : Score.WHOLE / getType(digit));
		return 2 * duration - (duration >> dots);
	}

	private void readDurations() {
		this.pattern.clear();
		this.patternIndex = 0;
		while (Character.isDigit(peek())) {
			char digit = peek();
			this.position ++;
			int dots = 0;
			while (peek() == '.') {
				dots ++;
				this.position ++;
			}
			this.pattern.add(new long[] {digit, dots});
		}
	}

	private long nextDuration() {
		long[] duration = this.pattern.get(this.patternIndex % this.pattern.size());
		this.patternIndex ++;
		return getDuration((char) duration[0], (int) duration[1]);
	}

	/** (8CDE) or 4(6CDEFG;5). @return false if this is not a tuplet */
	private boolean readTuplet() {
		int end = this.data.indexOf(')', this.position);
		if (end < 0) {
			return false;
		}
		String content = this.data.substring(this.position + 1, end);
		int notes = content.replaceAll("[^A-G\\-]", "").length();
		if (notes < 2) {
			return false;
		}
		int actual = 3;
		int separator = content.indexOf(';');
		if (separator >= 0) {
			String digits = content.substring(separator + 1).replaceAll("\\D", "");
			actual = (digits.isEmpty() ? 3 : Integer.parseInt(digits));
		}
		int normal = Score.getNormal(actual);
		boolean totalIsKnown = (this.position > 0 && (Character.isDigit(this.data.charAt(this.position - 1)) || this.data.charAt(this.position - 1) == '.'));
		long total = (totalIsKnown ? this.nextDuration() : 0);
		long[] previous = this.pattern.get(0);

		// content is read as usual notes
		String all = this.data;
		int from = this.events.size();
		this.data = (separator >= 0 ? content.substring(0, separator) : content);
		this.position = 0;
		if (!this.data.matches("[^\\d]*\\d.*")) {
			// same values as before
			this.pattern.clear();
			this.pattern.add(totalIsKnown ? new long[] {'8', 0} : previous);
			this.patternIndex = 0;
		}
		this.readData();
		this.data = all;
		this.position = end + 1;

		List<Event> tuplet = this.events.subList(from, this.events.size());
		long nominal = Score.getDuration(tuplet);
		if (totalIsKnown && total > 0 && nominal > 0) {
			// value of the notes is sometimes only approximate
			while (nominal * normal / actual >= total * 2) {
				tuplet.forEach(event -> event.type *= 2);
				nominal /= 2;
			}
			while (nominal * normal / actual * 2 <= total && tuplet.stream().allMatch(event -> event.type > 1)) {
				tuplet.forEach(event -> event.type /= 2);
				nominal *= 2;
			}
		}
		for (Event event : tuplet) {
			event.actual = actual;
			event.normal = normal;
		}
		return true;
	}

	private void addMeasureRests(int count) {
		int beats = 4;
		int beatType = 4;
		for (Measure each : this.part.measures) {
			if (each.beats > 0) {
				beats = each.beats;
				beatType = each.beatType;
			}
		}
		for (int i = 0; i < count; i++) {
			if (i > 0) {
				this.addMeasure();
			}
			Score.add(this.events, new Event(), Score.WHOLE * beats / beatType);
		}
	}

	private void addMeasure() {
		this.measure = this.part.addMeasure();
		this.events = this.measure.voice(0);
		this.accidentals.clear();
	}

	private void readBarLine() {
		int start = this.position;
		while (peek() == '/' || peek() == ':') {
			this.position ++;
		}
		String bar = this.data.substring(start, this.position);
		if (bar.startsWith(":")) {
			this.measure.repeatEnd = 2;
		}
		if (!this.events.isEmpty()) {
			this.addMeasure();
		}
		if (bar.endsWith(":")) {
			this.measure.repeatStart = true;
		}
	}

	// ---- writing

	@Override
	public byte[] write(Score score) {
		StringBuilder text = new StringBuilder();
		List<Part> parts = score.getPitchedParts();
		text.append(score.title.isEmpty() ? "" : "@title:" + line(score.title) + "\n");
		text.append(score.composer.isEmpty() ? "" : "@composer:" + line(score.composer) + "\n");
		if (parts.isEmpty()) {
			return toBytes(text.append("@data:\n"));
		}
		Part source = parts.get(0);
		Measure first = source.measures.get(0);
		text.append("@clef:" + getClef(first) + "\n@keysig:" + getKeyName(first.key == null ? 0 : first.key) + "\n@timesig:" + Math.max(1, first.beats) + "/" + Math.max(1, first.beatType) + "\n@data:");
		int currentKey = 0;
		String[] state = {"", ""};	// octave, duration
		for (int m = 0; m < source.measures.size(); m++) {
			Measure current = source.measures.get(m);
			currentKey = (current.key != null ? current.key : currentKey);
			if (m > 0 || current.repeatStart) {
				boolean closed = (m > 0 && source.measures.get(m - 1).repeatEnd > 0);
				text.append(closed ? ":" : "").append(closed || current.repeatStart ? "//" : "/").append(current.repeatStart ? ":" : "");
			}
			if (m > 0) {
				text.append(current.clef != null ? "%" + getClef(current) + " " : "");
				text.append(current.key != null ? "$" + (current.key == 0 ? "n" : getKeyName(current.key)) + " " : "");
				text.append(current.beats > 0 ? "@" + current.beats + "/" + current.beatType + " " : "");
			}
			if (current.voices.isEmpty() || current.voices.get(0).stream().allMatch(Event::isRest)) {
				text.append("=");
			} else {
				writeEvents(text, current.voices.get(0), currentKey, state);
			}
		}
		text.append(source.measures.get(source.measures.size() - 1).repeatEnd > 0 ? "://" : "//");
		return toBytes(text.append("\n"));
	}

	private static String getClef(Measure measure) {
		return (measure.clef == null ? "G-2" : (measure.clef.startsWith("G") && measure.clefOctave < 0 ? "g" : measure.clef.substring(0, 1)) + "-" + measure.clef.charAt(1));
	}

	private static String getKeyName(int key) {
		return (key == 0 ? "" : key > 0 ? "x" + SHARPS.substring(0, key) : "b" + FLATS.substring(0, -key));
	}

	private static String getDuration(Event event) {
		return String.valueOf("1248635".charAt(Math.min(6, Integer.numberOfTrailingZeros(event.type)))) + "..".substring(0, Math.min(2, event.dots));
	}

	private static void writeEvents(StringBuilder text, List<Event> list, int key, String[] state) {
		Map<Integer, Integer> altered = new HashMap<Integer, Integer>();
		int tuplet = 0;
		int actual = 0;
		for (int i = 0; i < list.size(); i++) {
			Event event = list.get(i);
			if (event.grace) {
				text.append("g");
				writePitches(text, event, key, state, altered);
				continue;
			}
			if (tuplet == 0 && event.actual != event.normal) {
				tuplet = Score.getTupletSize(list, i);
				actual = event.actual;
				Event total = new Event();
				boolean known = total.setDuration(Score.getDuration(list.subList(i, i + tuplet)));
				text.append(known ? getDuration(total) : "").append("(");
				state[1] = "";
			}
			String duration = getDuration(event);
			text.append(duration.equals(state[1]) ? "" : duration);
			state[1] = duration;
			if (event.isRest()) {
				text.append("-");
			} else {
				writePitches(text, event, key, state, altered);
				text.append(event.pitches.stream().anyMatch(pitch -> pitch.tieStart) ? "+" : "");
			}
			if (tuplet > 0 && --tuplet == 0) {
				text.append(";" + actual + ")");
				state[1] = "";
			}
		}
	}

	private static void writePitches(StringBuilder text, Event event, int key, String[] state, Map<Integer, Integer> altered) {
		boolean first = true;
		// highest note is the first one
		List<Pitch> pitches = new ArrayList<Pitch>(event.pitches);
		pitches.sort((a, b) -> b.getMidi() - a.getMidi());
		for (Pitch pitch : pitches) {
			text.append(first ? "" : "^");
			first = false;
			StringBuilder mark = new StringBuilder();
			for (int o = 4; o <= pitch.octave; o++) {
				mark.append("'");
			}
			for (int o = 3; o >= pitch.octave; o--) {
				mark.append(",");
			}
			if (!mark.toString().equals(state[0])) {
				text.append(mark);
				state[0] = mark.toString();
			}
			if (altered.getOrDefault(pitch.getPosition(), Score.getKeyAlter(key, pitch.step)) != pitch.alter) {
				text.append(pitch.alter == 0 ? "n" : pitch.alter > 0 ? "xx".substring(0, Math.min(2, pitch.alter)) : "bb".substring(0, Math.min(2, -pitch.alter)));
				altered.put(pitch.getPosition(), pitch.alter);
			}
			text.append(pitch.step);
		}
	}
}
