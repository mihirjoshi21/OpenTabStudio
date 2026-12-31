package app.tuxguitar.io.notation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;

/**
 * Reads usual LilyPond files: notes, chords, voices, variables, repeats, tuplets, transposition...
 * LilyPond is also a programming language: Scheme code is ignored.
 */
public class LilypondFormat extends NotationFormat {

	private static final Pattern TOKEN = Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*\"|\\\\\\\\|\\\\[A-Za-z]+(?:[-_][A-Za-z]+)*|\\\\[^A-Za-z]|<<|>>|[A-Za-z]+(?:-[A-Za-z]+)*|\\d+|\\S");
	private static final Pattern DUTCH = Pattern.compile("([a-g])((?:is|es|s)*)");
	private static final Pattern ENGLISH = Pattern.compile("([a-g])(ss|ff|x|s|f|-sharp|-flat|-sharpsharp|-flatflat)?");
	private static final Set<String> SKIPPED_BLOCKS = new HashSet<String>(Arrays.asList("\\layout", "\\paper", "\\midi", "\\with", "\\markup", "\\lyricmode", "\\lyrics", "\\addlyrics", "\\chordmode", "\\chords", "\\figuremode", "\\figures", "\\drummode", "\\drums", "\\markuplist"));
	private static final Set<String> SKIPPED_CONTEXTS = new HashSet<String>(Arrays.asList("TabStaff", "TabVoice", "Lyrics", "ChordNames", "FretBoards", "Dynamics", "DrumStaff", "DrumVoice", "FiguredBass", "Devnull"));
	private static final List<String> MODES = Arrays.asList("\\major", "\\ionian", "\\minor", "\\aeolian", "\\mixolydian", "\\dorian", "\\phrygian", "\\lydian", "\\locrian");
	private static final int[] MODE_SHIFTS = {0, 0, -3, -3, -1, -2, -4, 1, -5};
	private static final int MAX_DEPTH = 100;

	private List<String> tokens;
	private boolean english;
	private Map<String, int[]> variables;	// first token, and end
	private Score score;
	private Map<String, Part> named;
	private int depth;
	private TreeMap<Integer, int[]> times;	// they are common to all staves

	/** where notes are added */
	private static class Context {
		private Timeline time;
		private Pitch relative;		// null: absolute octaves
		private long duration = Score.QUARTER;	// of last note, without tuplet
		private int actual = 1;
		private int normal = 1;
		private long multiplier = 1;	// for example 2/3
		private long divisor = 1;
		private boolean grace;
		private int[] transposition;	// steps, semitones
		private Event last;
		private Event lastChord;	// for q
		private long[] pickup;
		private boolean staff;		// a staff was already created

		private Context copy() {
			Context copy = new Context();
			copy.time = this.time;
			copy.relative = this.relative;
			copy.duration = this.duration;
			copy.actual = this.actual;
			copy.normal = this.normal;
			copy.multiplier = this.multiplier;
			copy.divisor = this.divisor;
			copy.grace = this.grace;
			copy.transposition = this.transposition;
			copy.last = this.last;
			copy.lastChord = this.lastChord;
			copy.pickup = this.pickup;
			copy.staff = this.staff;
			return copy;
		}

		/** result of a block inside this one */
		private void update(Context inner) {
			this.time = inner.time;
			this.relative = (this.relative == null ? null : inner.relative == null ? this.relative : inner.relative);
			this.duration = inner.duration;
			this.last = inner.last;
			this.lastChord = inner.lastChord;
		}
	}

	public LilypondFormat() {
		super("LilyPond", "text/x-lilypond", "ly");
	}

	@Override
	public boolean canWrite() {
		return false;	// see tuxguitar-lilypond
	}

	@Override
	public byte[] write(Score source) {
		throw new UnsupportedOperationException();
	}

	@Override
	public synchronized Score read(byte[] content) throws IOException {
		String text = removeComments(toText(content));
		this.english = Pattern.compile("(\\\\language\\s+|\\\\include\\s+)\"english").matcher(text).find();
		this.tokens = new ArrayList<String>();
		Matcher matcher = TOKEN.matcher(text);
		while (matcher.find()) {
			this.tokens.add(matcher.group());
		}
		this.variables = new HashMap<String, int[]>();
		this.named = new HashMap<String, Part>();
		this.score = new Score();
		this.depth = 0;
		List<int[]> music = new ArrayList<int[]>();	// scores, or a single expression
		int instruments = 0;	// scores which contain only one instrument
		List<String> names = new ArrayList<String>();
		int index = 0;
		while (index < this.tokens.size()) {
			String token = this.tokens.get(index);
			if (token.equals("\\header")) {
				int end = this.skip(index + 1);
				this.readHeader(index + 1, end);
				index = end;
			} else if (token.equals("\\score") || token.equals("\\book") || token.equals("\\bookpart")) {
				int end = this.skip(index + 1);
				if (token.equals("\\score")) {
					music.add(new int[] {index + 2, end - 1});
					String name = this.getInstrument(index + 2, end - 1);
					names.add(name == null ? "" : name);
					instruments += (name != null ? 1 : 0);
				}
				index = (token.equals("\\score") ? end : index + 2);
			} else if (index + 1 < this.tokens.size() && this.tokens.get(index + 1).equals("=") && token.matches("[A-Za-z].*|\".*")) {
				int end = this.skip(index + 2);
				int[] function = this.getFunctionMusic(index + 2);
				if (function != null) {
					this.variables.put(token, function);
					index = function[1];
					continue;
				}
				this.variables.put(token.replace("\"", ""), new int[] {index + 2, end});
				index = end;
			} else if (token.equals("#") || token.equals("$")) {
				index = this.skipScheme(index);
			} else if (SKIPPED_BLOCKS.contains(token)) {
				index = this.skip(index);
			} else if (token.equals("{") || token.equals("<<") || token.equals("\\relative") || token.equals("\\new") || token.equals("\\transpose") || token.equals("\\absolute") || token.equals("\\fixed")) {
				int end = this.skip(index);
				music.add(new int[] {index, end});
				names.add("");
				index = end;
			} else {
				index ++;
			}
		}
		if (music.isEmpty()) {
			throw new IOException("no music in this file");
		}
		// twice: a staff is sometimes written before the one which contains time signatures
		this.times = new TreeMap<Integer, int[]>();
		long[] pickup = new long[1];
		for (int pass = 0; pass < 2; pass++) {
			this.score.parts.clear();
			// scores with an instrument in their titles are parts of the same piece, other ones are other pieces
			for (int m = 0; m < (instruments == music.size() ? music.size() : 1); m++) {
				this.named.clear();
				this.depth = 0;
				Context context = new Context();
				context.pickup = pickup;
				Part part = new Part("");
				this.score.parts.add(part);
				context.time = this.createTimeline(part, 0, 0, 0);
				this.readMusic(music.get(m)[0], music.get(m)[1], context);
				part.name = (part.name.isEmpty() ? names.get(m) : part.name);
			}
		}
		for (Part each : this.score.parts) {
			while (!each.measures.isEmpty() && each.measures.get(each.measures.size() - 1).voices.isEmpty()) {
				each.measures.remove(each.measures.size() - 1);
			}
			each.measures.forEach(measure -> measure.voices.removeIf(List::isEmpty));
		}
		this.score.parts.removeIf(each -> each.measures.stream().allMatch(measure -> measure.voices.isEmpty()));
		if (this.score.parts.isEmpty()) {
			throw new IOException("no note in this file");
		}
		if (pickup[0] > 0) {
			this.score.parts.forEach(each -> each.measures.get(0).pickup = true);
		}
		for (Part each : this.score.parts) {
			for (Map.Entry<Integer, int[]> time : this.times.entrySet()) {
				if (time.getKey() < each.measures.size()) {
					each.measures.get(time.getKey()).beats = time.getValue()[0];
					each.measures.get(time.getKey()).beatType = time.getValue()[1];
				}
			}
		}
		return this.score;
	}

	private Timeline createTimeline(Part part, int voice, int measure, long position) {
		Timeline time = new Timeline(part, voice, measure, position);
		time.times = this.times;
		return time;
	}

	private static String removeComments(String text) {
		StringBuilder result = new StringBuilder();
		boolean string = false;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (string) {
				string = (c != '"');
				if (c == '\\' && i + 1 < text.length()) {
					result.append(c);
					c = text.charAt(++i);
				}
			} else if (c == '"') {
				string = true;
			} else if (text.startsWith("%{", i)) {
				int end = text.indexOf("%}", i);
				i = (end < 0 ? text.length() : end + 1);
				continue;
			} else if (c == '%') {
				int end = text.indexOf('\n', i);
				i = (end < 0 ? text.length() : end - 1);
				continue;
			}
			result.append(c);
		}
		return result.toString();
	}

	private String get(int index) {
		return (index >= 0 && index < this.tokens.size() ? this.tokens.get(index) : "");
	}

	private void readHeader(int from, int to) {
		for (int i = from; i < to; i++) {
			if (get(i + 1).equals("=") && get(i + 2).startsWith("\"")) {
				String value = line(get(i + 2).replaceAll("^\"|\"$", "").replaceAll("\\\\(.)", "$1"));
				if (get(i).equals("title") && this.score.title.isEmpty()) {
					this.score.title = value;
				} else if (get(i).equals("composer") && this.score.composer.isEmpty()) {
					this.score.composer = value;
				}
			}
		}
	}

	/** @return name written in the header of this score */
	private String getInstrument(int from, int to) {
		for (int i = from; i < to; i++) {
			if (get(i).equals("\\header")) {
				int end = this.skip(i + 1);
				this.readHeader(i + 1, end);
				for (int j = i; j < end; j++) {
					if (get(j).equals("instrument") && get(j + 1).equals("=") && get(j + 2).startsWith("\"")) {
						return line(get(j + 2).replace("\"", ""));
					}
				}
			}
		}
		return null;
	}

	/** name = #(define-music-function ... #{ music #}). @return first token of music, and end */
	private int[] getFunctionMusic(int index) {
		if (!get(index).equals("#") || !get(index + 1).equals("(") || !get(index + 2).equals("define-music-function")) {
			return null;
		}
		int start = index;
		while (start < this.tokens.size() && !(get(start).equals("#") && get(start + 1).equals("{"))) {
			start ++;
		}
		int end = start + 2;
		while (end < this.tokens.size() && !(get(end).equals("#") && get(end + 1).equals("}"))) {
			end = Math.max(end + 1, this.skip(end));
		}
		return new int[] {Math.min(start + 2, this.tokens.size()), Math.min(end, this.tokens.size())};
	}

	private int skipScheme(int index) {
		int i = index + 1;
		while (get(i).equals("'") || get(i).equals("`") || get(i).equals("#") || get(i).equals(":")) {
			i ++;
		}
		if (!get(i).equals("(")) {
			return i + (get(i + 1).equals(".") ? 3 : get(i).equals("-") ? 2 : 1);
		}
		int level = 0;
		while (i < this.tokens.size()) {
			level += (get(i).equals("(") ? 1 : get(i).equals(")") ? -1 : 0);
			i ++;
			if (level == 0) {
				break;
			}
		}
		return i;
	}

	/** @return index after the expression which begins here */
	private int skip(int index) {
		String token = get(index);
		if (token.equals("{") || token.equals("<<") || token.equals("<")) {
			String close = (token.equals("{") ? "}" : token.equals("<<") ? ">>" : ">");
			int i = index + 1;
			while (i < this.tokens.size() && !get(i).equals(close)) {
				i = (get(i).equals("#") || get(i).equals("$") ? this.skipScheme(i) : this.skip(i));
			}
			return Math.min(i + 1, this.tokens.size());
		}
		if (token.equals("#") || token.equals("$")) {
			return this.skipScheme(index);
		}
		if (token.equals("\\context") && get(index + 1).equals("{")) {
			return this.skip(index + 1);	// in a layout
		}
		if (token.equals("\\new") || token.equals("\\context")) {
			int i = index + 2;
			if (get(i).equals("=")) {
				i += 2;
			}
			return this.skip(i);
		}
		if (token.equals("\\with")) {
			return this.skip(this.skip(index + 1));
		}
		if (token.equals("\\relative") || token.equals("\\fixed")) {
			int i = index + 1;
			while (i < this.tokens.size() && !get(i).equals("{") && !get(i).equals("<<") && !get(i).startsWith("\\")) {
				i ++;
			}
			return this.skip(i);
		}
		if (token.equals("\\transpose")) {
			int i = index + 1;
			while (i < this.tokens.size() && !get(i).equals("{") && !get(i).equals("<<") && !get(i).startsWith("\\")) {
				i ++;
			}
			return this.skip(i);
		}
		if (token.equals("\\repeat")) {
			int end = this.skip(index + 3);
			return (get(end).equals("\\alternative") ? this.skip(end + 1) : end);
		}
		if (token.equals("\\tuplet") || token.equals("\\times")) {
			int i = index + 1;
			while (i < this.tokens.size() && !get(i).equals("{") && !get(i).startsWith("\\")) {
				i ++;
			}
			return this.skip(i);
		}
		if (token.equals("\\lyricsto")) {
			return this.skip(index + 2);
		}
		if (SKIPPED_BLOCKS.contains(token) || token.equals("\\absolute") || token.equals("\\grace") || token.equals("\\acciaccatura") || token.equals("\\appoggiatura") || token.equals("\\slashedGrace") || token.equals("\\unfoldRepeats") || token.equals("\\removeWithTag") || token.equals("\\keepWithTag")) {
			return this.skip(index + 1);
		}
		return index + 1;
	}

	// ---- music

	private void readMusic(int from, int to, Context context) {
		if (++this.depth > MAX_DEPTH) {
			throw new IllegalArgumentException("variables use themselves");
		}
		int i = from;
		while (i < to) {
			i = Math.max(i + 1, this.readExpression(i, to, context));
		}
		this.depth --;
	}

	private int readExpression(int index, int to, Context context) {
		String token = get(index);
		if (token.equals("{")) {
			int end = this.skip(index);
			this.readMusic(index + 1, end - 1, context);
			return end;
		}
		if (token.equals("<<")) {
			int end = this.skip(index);
			this.readSimultaneous(index + 1, end - 1, context);
			return end;
		}
		if (token.equals("<")) {
			return this.readChord(index, context);
		}
		if (token.equals("#") || token.equals("$")) {
			return this.skipScheme(index);
		}
		if (token.equals("~")) {
			if (context.last != null) {
				context.last.pitches.forEach(pitch -> pitch.tieStart = true);
			}
			return index + 1;
		}
		if (token.equals("-") || token.equals("^") || token.equals("_")) {
			// articulation or text
			if (get(index + 1).equals("\\markup")) {
				return this.skip(index + 1);
			}
			return index + (get(index + 1).startsWith("\\") ? 1 : 2);
		}
		if (token.startsWith("\\")) {
			return this.readCommand(index, context);
		}
		if (token.equals("r") || token.equals("s") || token.equals("R")) {
			Event event = new Event();
			event.hidden = token.equals("s");
			int end = this.readDuration(index + 1, context);
			this.add(event, context);
			return end;
		}
		if (token.equals("q") && context.lastChord != null) {
			Event event = new Event();
			context.lastChord.pitches.forEach(pitch -> event.pitches.add(new Pitch(pitch.step, pitch.alter, pitch.octave)));
			int end = this.readDuration(index + 1, context);
			this.add(event, context);
			return end;
		}
		int[] end = {index};
		Pitch pitch = this.readPitch(end, context, false);
		if (pitch != null) {
			Event event = new Event();
			event.pitches.add(pitch);
			int next = this.readDuration(end[0], context);
			this.add(event, context);
			return next;
		}
		return index + 1;
	}

	private Pitch getNote(String name) {
		Matcher matcher = (this.english ? ENGLISH : DUTCH).matcher(name);
		if (!matcher.matches()) {
			return null;
		}
		String suffix = (matcher.group(2) == null ? "" : matcher.group(2));
		int alter = 0;
		if (this.english) {
			alter = (suffix.isEmpty() ? 0 : suffix.equals("s") || suffix.equals("-sharp") ? 1 : suffix.equals("f") || suffix.equals("-flat") ? -1 : suffix.equals("ff") || suffix.equals("-flatflat") ? -2 : 2);
		} else if (!suffix.isEmpty()) {
			if (suffix.startsWith("s") && !name.startsWith("a") && !name.startsWith("e")) {
				return null;
			}
			alter = (suffix.contains("is") ? suffix.length() / 2 : -(suffix.length() + 1) / 2);
		}
		return new Pitch(Character.toUpperCase(matcher.group(1).charAt(0)), alter, 3);
	}

	/** @param index of the first token, it is replaced by the next one */
	private Pitch readPitch(int[] index, Context context, boolean absolute) {
		Pitch pitch = getNote(get(index[0]));
		if (pitch == null) {
			return null;
		}
		index[0] ++;
		int octaves = 0;
		while (get(index[0]).equals("'") || get(index[0]).equals(",")) {
			octaves += (get(index[0]).equals("'") ? 1 : -1);
			index[0] ++;
		}
		while (get(index[0]).equals("!") || get(index[0]).equals("?")) {
			index[0] ++;
		}
		if (absolute) {
			pitch.octave += octaves;
			return pitch;
		}
		if (context.relative != null) {
			// nearest one, whatever the accidentals are
			pitch.octave = context.relative.octave;
			int distance = pitch.getPosition() - context.relative.getPosition();
			pitch.octave += (distance > 3 ? -1 : distance < -3 ? 1 : 0) + octaves;
			context.relative = pitch.copy();
		} else {
			pitch.octave += octaves;
		}
		return (context.transposition == null ? pitch : transpose(pitch, context.transposition));
	}

	private static Pitch transpose(Pitch pitch, int[] transposition) {
		int midi = pitch.getMidi() + transposition[1];
		int position = pitch.getPosition() + transposition[0];
		Pitch result = new Pitch(Score.STEPS.charAt(Math.floorMod(position, 7)), 0, Math.floorDiv(position, 7));
		result.alter = midi - result.getMidi();
		return (Math.abs(result.alter) <= 2 ? result : Score.getPitch(midi, 0));
	}

	private int readChord(int index, Context context) {
		Event event = new Event();
		int[] i = {index + 1};
		Pitch first = null;
		while (i[0] < this.tokens.size() && !get(i[0]).equals(">")) {
			Pitch pitch = this.readPitch(i, context, false);
			if (pitch != null) {
				event.pitches.add(pitch);
				first = (first == null ? context.relative : first);
				if (get(i[0]).equals("~")) {
					pitch.tieStart = true;
				}
			} else {
				i[0] ++;
			}
		}
		// next note is relative to the first one of the chord
		context.relative = (context.relative == null ? null : first);
		int end = this.readDuration(i[0] + 1, context);
		this.add(event, context);
		context.lastChord = event;
		return end;
	}

	private int readDuration(int index, Context context) {
		int i = index;
		context.multiplier = 1;
		context.divisor = 1;
		if (get(i).matches("\\d+") || get(i).equals("\\breve") || get(i).equals("\\longa")) {
			int type = (get(i).matches("\\d+") ? Integer.parseInt(get(i)) : 1);
			long duration = (get(i).equals("\\breve") ? 2 * Score.WHOLE : get(i).equals("\\longa") ? 4 * Score.WHOLE : Score.WHOLE / Math.max(1, type));
			i ++;
			int dots = 0;
			while (get(i).equals(".")) {
				dots ++;
				i ++;
			}
			context.duration = 2 * duration - (duration >> dots);
		}
		while (get(i).equals("*") && get(i + 1).matches("\\d+")) {
			context.multiplier *= Integer.parseInt(get(i + 1));
			i += 2;
			if (get(i).equals("/") && get(i + 1).matches("\\d+")) {
				context.divisor *= Math.max(1, Integer.parseInt(get(i + 1)));
				i += 2;
			}
		}
		return i;
	}

	private void add(Event event, Context context) {
		if (context.grace) {
			if (!event.isRest()) {
				event.grace = true;
				event.type = 8;
				context.time.getMeasure().voice(context.time.voice).add(event);
			}
			return;
		}
		event.actual = context.actual;
		event.normal = context.normal;
		long duration = context.duration * context.multiplier / context.divisor * context.normal / context.actual;
		Timeline time = context.time;
		time.add(event, duration, context.pickup[0]);
		context.last = event;
		// if the note was split, the tie begins on the last part
		List<List<Event>> voices = (time.position == 0 && time.measure > 0 ? time.part.measures.get(time.measure - 1).voices : time.getMeasure().voices);
		if (time.voice < voices.size() && !voices.get(time.voice).isEmpty()) {
			context.last = voices.get(time.voice).get(voices.get(time.voice).size() - 1);
		}
	}

	private int readCommand(int index, Context context) {
		String token = get(index);
		if (SKIPPED_BLOCKS.contains(token) || token.equals("\\lyricsto")) {
			return this.skip(index);
		}
		switch (token) {
			case "\\relative": {
				int[] i = {index + 1};
				Context inner = context.copy();
				Pitch start = this.readPitch(i, inner, true);
				inner.relative = (start == null ? new Pitch('F', 0, 3) : start);
				int end = this.skip(i[0]);
				this.readMusic(i[0], end, inner);
				context.update(inner);
				return end;
			}
			case "\\fixed": {
				int[] i = {index + 1};
				Pitch start = this.readPitch(i, context, true);
				Context inner = context.copy();
				inner.relative = null;
				int octaves = (start == null ? 0 : start.octave - 3);
				inner.transposition = new int[] {(context.transposition == null ? 0 : context.transposition[0]) + 7 * octaves, (context.transposition == null ? 0 : context.transposition[1]) + 12 * octaves};
				int end = this.skip(i[0]);
				this.readMusic(i[0], end, inner);
				context.update(inner);
				return end;
			}
			case "\\absolute": {
				Context inner = context.copy();
				inner.relative = null;
				int end = this.skip(index + 1);
				this.readMusic(index + 1, end, inner);
				context.update(inner);
				return end;
			}
			case "\\transpose": {
				int[] i = {index + 1};
				Pitch source = this.readPitch(i, context, true);
				Pitch target = this.readPitch(i, context, true);
				if (source == null || target == null) {
					return index + 1;
				}
				Context inner = context.copy();
				int[] outer = (context.transposition == null ? new int[2] : context.transposition);
				inner.transposition = new int[] {outer[0] + target.getPosition() - source.getPosition(), outer[1] + target.getMidi() - source.getMidi()};
				inner.relative = null;
				int end = this.skip(i[0]);
				this.readMusic(i[0], end, inner);
				context.update(inner);
				return end;
			}
			case "\\tuplet":
			case "\\times": {
				int a = (get(index + 1).matches("\\d+") ? Integer.parseInt(get(index + 1)) : 3);
				int b = (get(index + 3).matches("\\d+") ? Integer.parseInt(get(index + 3)) : 2);
				int i = index + 4;
				while (i < this.tokens.size() && !get(i).equals("{") && !get(i).startsWith("\\")) {
					i ++;	// length of the brackets
				}
				Context inner = context.copy();
				inner.actual *= Math.max(1, token.equals("\\tuplet") ? a : b);
				inner.normal *= Math.max(1, token.equals("\\tuplet") ? b : a);
				int end = this.skip(i);
				this.readMusic(i, end, inner);
				context.update(inner);
				return end;
			}
			case "\\grace":
			case "\\acciaccatura":
			case "\\appoggiatura":
			case "\\slashedGrace": {
				Context inner = context.copy();
				inner.grace = true;
				int end = (get(index + 1).equals("{") ? this.skip(index + 1) : this.readExpression(index + 1, this.tokens.size(), inner));
				if (get(index + 1).equals("{")) {
					this.readMusic(index + 1, end, inner);
				}
				context.relative = inner.relative;
				return end;
			}
			case "\\afterGrace":
				return index + 1;
			case "\\repeat":
				return this.readRepeat(index, context);
			case "\\key": {
				Pitch tonic = getNote(get(index + 1));
				if (tonic != null) {
					tonic = (context.transposition == null ? tonic : transpose(tonic, context.transposition));
					int mode = MODES.indexOf(get(index + 2));
					context.time.getMeasure().key = Math.max(-7, Math.min(7, Score.getMajorKey(tonic.step, tonic.alter) + (mode < 0 ? 0 : MODE_SHIFTS[mode])));
				}
				return index + 3;
			}
			case "\\time": {
				int i = index + 1;
				while (get(i).equals("#") || get(i).equals("'")) {
					i = this.skipScheme(i);
				}
				if (get(i).matches("\\d+") && get(i + 2).matches("\\d+")) {
					this.times.put(context.time.measure, new int[] {Math.max(1, Integer.parseInt(get(i))), Math.max(1, Integer.parseInt(get(i + 2)))});
				}
				return i + 3;
			}
			case "\\partial": {
				Context inner = context.copy();
				int end = this.readDuration(index + 1, inner);
				if (context.time.measure == 0 && context.time.position == 0) {
					context.pickup[0] = inner.duration * inner.multiplier / inner.divisor;
				}
				return end;
			}
			case "\\clef": {
				String name = get(index + 1).replace("\"", "");
				int end = index + 2;
				if (name.equals("#")) {
					// #(if inTab "tab" "bass_8")
					end = this.skipScheme(index + 1);
					for (int i = index; i < end; i++) {
						name = (get(i).startsWith("\"") ? get(i).replace("\"", "") : name);
					}
				}
				if (!get(index + 1).startsWith("\"") && get(end).equals("_")) {
					name += "_" + get(end + 1);
					end += 2;
				}
				Measure measure = context.time.getMeasure();
				String base = name.replaceAll("[_^].*", "");
				measure.clef = (base.equals("bass") || base.equals("F") ? "F4" : base.equals("alto") || base.equals("C") ? "C3" : base.equals("tenor") ? "C4" : "G2");
				measure.clefOctave = (name.contains("_8") ? -1 : name.contains("^8") ? 1 : 0);
				return end;
			}
			case "\\tempo": {
				int i = index + 1;
				i += (get(i).startsWith("\"") ? 1 : 0);
				if (get(i).matches("\\d+")) {
					Context inner = context.copy();
					i = this.readDuration(i, inner);
					if (get(i).equals("=") && get(i + 1).matches("\\d+")) {
						context.time.getMeasure().tempo = Double.parseDouble(get(i + 1)) * inner.duration / Score.QUARTER;
						i += (get(i + 2).equals("-") ? 4 : 2);
					}
				}
				return i;
			}
			case "\\new":
			case "\\context":
				return this.readContext(index, context);
			case "\\set":
			case "\\override": {
				int i = index + 1;
				while (i < this.tokens.size() && !get(i).equals("=")) {
					i ++;
				}
				if (get(i - 1).equals("instrumentName") && context.time.part.name.isEmpty()) {
					String value = (get(i + 1).equals("#") ? get(i + 2) : get(i + 1));
					context.time.part.name = (value.startsWith("\"") ? value.replace("\"", "") : "");
				}
				return (get(i + 1).equals("#") ? this.skipScheme(i + 1) : this.skip(i + 1));
			}
			case "\\unset":
			case "\\revert": {
				int i = index + 2;
				while (get(i).equals(".")) {
					i += 2;
				}
				return i;
			}
			case "\\header":
			case "\\bar":
			case "\\mark":
			case "\\language":
			case "\\include":
			case "\\tag":
				return this.skip(index + 1);
			default: {
				int[] range = this.variables.get(token.substring(1));
				if (range != null) {
					// octaves of a variable do not depend on the place where it is used
					this.readMusic(range[0], range[1], context);
				}
				return index + 1;
			}
		}
	}

	private int readRepeat(int index, Context context) {
		boolean volta = get(index + 1).equals("volta") || get(index + 1).equals("\"volta\"");
		int times = (get(index + 2).matches("\\d+") ? Integer.parseInt(get(index + 2)) : 2);
		int end = this.skip(index + 3);
		Timeline time = context.time;
		int start = time.measure;
		if (!volta) {
			// tremolo, percent, unfold: all notes are written
			for (int t = 0; t < Math.min(times, 64); t++) {
				this.readMusic(index + 3, end, context);
			}
		} else {
			time.getMeasure().repeatStart = true;
			this.readMusic(index + 3, end, context);
		}
		if (!get(end).equals("\\alternative")) {
			if (volta) {
				setRepeatEnd(context.time, start, times);
			}
			return end;
		}
		int close = this.skip(end + 1);
		List<int[]> endings = new ArrayList<int[]>();
		for (int i = end + 2; i < close - 1; ) {
			int next = this.skip(i);
			if (get(i).equals("{") || get(i).startsWith("\\")) {
				endings.add(new int[] {i, next});
			}
			i = Math.max(i + 1, next);
		}
		for (int e = 0; e < endings.size(); e++) {
			int first = context.time.measure;
			this.readMusic(endings.get(e)[0], endings.get(e)[1], context);
			if (volta) {
				int last = (context.time.position == 0 ? context.time.measure - 1 : context.time.measure);
				// the first ending is used several times if there are more repeats than endings
				int bits = 0;
				int missing = Math.max(0, times - endings.size());
				for (int n = (e == 0 ? 0 : e + missing); n <= e + missing && n < 8; n++) {
					bits |= (1 << n);
				}
				for (int m = first; m <= last && m < context.time.part.measures.size(); m++) {
					context.time.part.measures.get(m).ending = bits;
				}
				if (e < endings.size() - 1) {
					setRepeatEnd(context.time, first, 2);
				}
			}
		}
		return close;
	}

	private static void setRepeatEnd(Timeline time, int start, int times) {
		int last = (time.position == 0 ? time.measure - 1 : time.measure);
		if (last >= start && last < time.part.measures.size()) {
			time.part.measures.get(last).repeatEnd = Math.max(2, times);
		}
	}

	private int readContext(int index, Context context) {
		String type = get(index + 1);
		int i = index + 2;
		String id = null;
		if (get(i).equals("=")) {
			id = get(i + 1).replace("\"", "");
			i += 2;
		}
		String name = "";
		if (get(i).equals("\\with")) {
			int end = this.skip(i + 1);
			for (int j = i; j < end; j++) {
				if (get(j).equals("instrumentName") && get(j + 1).equals("=")) {
					String value = (get(j + 2).equals("#") ? get(j + 3) : get(j + 2));
					name = (value.startsWith("\"") ? value.replace("\"", "") : "");
				}
			}
			i = end;
		}
		int end = this.skip(i);
		if (SKIPPED_CONTEXTS.contains(type)) {
			return end;
		}
		if (type.equals("Staff") || type.equals("RhythmicStaff")) {
			String key = "Staff " + id;
			Part part = (id == null ? null : this.named.get(key));
			if (part == null) {
				if (context.staff || !context.time.part.measures.isEmpty()) {
					part = new Part("");
					this.score.parts.add(part);
				} else {
					part = context.time.part;	// it is still empty
				}
				context.staff = true;
				this.named.put(key, part);
			}
			part.name = (part.name.isEmpty() ? name : part.name);
			Context inner = context.copy();
			inner.time = this.createTimeline(part, 0, context.time.measure, context.time.position);
			this.readMusic(i, end, inner);
			return end;
		}
		this.readMusic(i, end, context);
		return end;
	}

	/** all of them begin at the same time: staves, or voices of a staff */
	private void readSimultaneous(int from, int to, Context context) {
		int measure = context.time.measure;
		long position = context.time.position;
		int voice = context.time.voice;
		int nextVoice = voice;
		Timeline longest = context.time;
		Part part = context.time.part;
		boolean separated = false;
		int i = from;
		Pitch relative = context.relative;
		while (i < to) {
			if (get(i).equals("\\\\")) {
				separated = true;
				i ++;
				continue;
			}
			int end = this.skip(i);
			String token = get(i);
			boolean staff = ((token.equals("\\new") || token.equals("\\context")) && get(i + 1).endsWith("Staff"));
			Context inner = context.copy();
			inner.relative = (separated ? inner.relative : relative);
			inner.time = this.createTimeline(part, nextVoice, measure, position);
			long before = countEvents(part, nextVoice);
			this.readMusic(i, end, inner);
			context.staff |= inner.staff;
			if (!staff && countEvents(part, nextVoice) > before) {
				// something was added in this voice
				nextVoice = Math.min(nextVoice + 1, 3);
				if (inner.time.measure > longest.measure || (inner.time.measure == longest.measure && inner.time.position > longest.position)) {
					longest = inner.time;
				}
				context.relative = (context.relative == null ? null : inner.relative);
			}
			i = Math.max(i + 1, end);
		}
		context.time = this.createTimeline(part, voice, longest.measure, longest.position);
	}

	private static long countEvents(Part part, int voice) {
		long count = 0;
		for (Measure measure : part.measures) {
			count += (voice < measure.voices.size() ? measure.voices.get(voice).size() : 0);
		}
		return count;
	}
}
