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

/** Numbered notation, written as in the jianpu-ly program: 1=C 4/4 1 2 q3 q4 5 | 6 - 1' - */
public class JianpuFormat extends NotationFormat {

	private static final Pattern KEY = Pattern.compile("(?:^|\\s)([16])=([A-G])([#b]?)(?=\\s|$)");
	private static final Pattern NOTE = Pattern.compile("[qsdh]*[#b]?[0-7x][0-7x#b',.qsdh]*");
	private static final int[] DEGREES = {0, 2, 4, 5, 7, 9, 11};

	public JianpuFormat() {
		super("Jianpu", "text/x-jianpu", "jianpu", "txt");
	}

	@Override
	public boolean isDetected(byte[] content) {
		if (content.length > 1000000) {
			return false;
		}
		String text = toText(content);
		return (text.indexOf('\0') < 0 && KEY.matcher(text).find() && !text.trim().startsWith("<") && Pattern.compile("(?:^|\\s)[qsdh]?[1-7][',.]*\\s").matcher(text).find());
	}

	// ---- reading

	private static class Repeat {
		private int start;
		private int times;
		private int alternative;	// number of current ending, 0 if none
	}

	@Override
	public Score read(byte[] content) {
		Score score = new Score();
		StringBuilder music = new StringBuilder();
		boolean block = false;
		for (String line : toText(content).split("\n")) {
			String text = line.replaceFirst("%.*", "").trim();
			if (text.equals("LP:")) {
				block = true;	// LilyPond code
			}
			if (block) {
				block = !text.startsWith(":LP");
				continue;
			}
			if (text.startsWith("title=")) {
				score.title = (score.title.isEmpty() ? text.substring(6).trim() : score.title);
			} else if (text.startsWith("composer=")) {
				score.composer = text.substring(9).trim();
			} else if (text.startsWith("instrument=")) {
				music.append(" instrument=" + text.substring(11).trim().replaceAll("\\s+", "_") + " ");
			} else if (!text.matches("^(L|H|chords|arranger|poet|\\w+)[:=].*") || KEY.matcher(text).find() || text.matches("^\\d+\\.?=\\d+.*")) {
				music.append(text.replaceAll("([\\[\\]{}|~()])", " $1 ")).append("\n");
			}
		}
		Part part = new Part("");
		score.parts.add(part);
		Timeline time = new Timeline(part, 0, 0, 0);
		int tonic = 0;		// semitones
		int key = 0;
		long pickup = 0;
		int[] tuplet = {1, 1};
		boolean grace = false;
		boolean inTuplet = false;
		Event last = null;
		List<Repeat> repeats = new ArrayList<Repeat>();
		String[] tokens = music.toString().trim().split("\\s+");
		for (int i = 0; i < tokens.length; i++) {
			String token = tokens[i];
			Matcher keyMatcher = KEY.matcher(token);
			if (token.equals("NextScore")) {
				break;
			} else if (token.equals("NextPart")) {
				Measure first = part.measures.isEmpty() ? null : part.measures.get(0);
				part = new Part("");
				score.parts.add(part);
				time = new Timeline(part, 0, 0, 0);
				if (first != null) {
					// same key and time signature if there is no other one
					time.getMeasure().key = first.key;
					time.getMeasure().beats = first.beats;
					time.getMeasure().beatType = first.beatType;
				}
				last = null;
			} else if (token.startsWith("instrument=")) {
				part.name = token.substring(11).replace('_', ' ');
			} else if (keyMatcher.matches()) {
				int alter = (keyMatcher.group(3).equals("#") ? 1 : keyMatcher.group(3).equals("b") ? -1 : 0);
				boolean minor = keyMatcher.group(1).equals("6");
				key = Math.max(-7, Math.min(7, Score.getMajorKey(keyMatcher.group(2).charAt(0), alter) - (minor ? 3 : 0)));
				String name = Score.getMajorKeyName(key);
				tonic = new Pitch(name.charAt(0), name.length() > 1 ? (name.charAt(1) == '#' ? 1 : -1) : 0, 4).getMidi();
				time.getMeasure().key = key;
			} else if (token.matches("\\d+/\\d+(,\\d+\\.?)?")) {
				String[] parts = token.split("[/,]");
				time.getMeasure().beats = Math.max(1, Integer.parseInt(parts[0]));
				time.getMeasure().beatType = Math.max(1, Integer.parseInt(parts[1]));
				if (parts.length > 2 && time.measure == 0) {
					long value = Score.WHOLE / Math.max(1, Integer.parseInt(parts[2].replace(".", "")));
					pickup = (parts[2].endsWith(".") ? value * 3 / 2 : value);
					time.getMeasure().pickup = true;
				}
			} else if (token.matches("\\d+\\.?=\\d+(\\.\\d+)?")) {
				String[] tempo = token.split("=");
				int unit = Math.max(1, Integer.parseInt(tempo[0].replace(".", "")));
				time.getMeasure().tempo = Double.parseDouble(tempo[1]) * 4 / unit * (tempo[0].endsWith(".") ? 1.5 : 1);
			} else if (token.matches("\\d+") && i + 1 < tokens.length && tokens[i + 1].equals("[")) {
				tuplet = new int[] {Integer.parseInt(token), Score.getNormal(Integer.parseInt(token))};
				inTuplet = true;
				i ++;
			} else if (token.equals("g") && i + 1 < tokens.length && tokens[i + 1].equals("[")) {
				grace = true;
				i ++;
			} else if (token.equals("]")) {
				grace = (inTuplet && grace);
				if (inTuplet) {
					tuplet = new int[] {1, 1};
					inTuplet = false;
				}
			} else if (token.matches("R\\d*") && i + 1 < tokens.length && tokens[i + 1].equals("{")) {
				Repeat repeat = new Repeat();
				repeat.start = time.measure;
				repeat.times = (token.length() > 1 ? Integer.parseInt(token.substring(1)) : 2);
				time.getMeasure().repeatStart = true;
				repeats.add(repeat);
				i ++;
			} else if (token.equals("A") && i + 1 < tokens.length && tokens[i + 1].equals("{") && !repeats.isEmpty()) {
				Repeat repeat = repeats.get(repeats.size() - 1);
				if (time.measure > 0) {
					part.measures.get(time.measure - 1).repeatEnd = 0;
				}
				repeat.alternative = 1;
				repeat.start = time.measure;
				i ++;
			} else if ((token.equals("|") || token.equals("}")) && !repeats.isEmpty() && repeats.get(repeats.size() - 1).alternative > 0 && time.position == 0) {
				Repeat repeat = repeats.get(repeats.size() - 1);
				// here "|" separates endings, not measures
				for (int m = repeat.start; m < time.measure; m++) {
					part.measures.get(m).ending = 1 << (repeat.alternative - 1);
				}
				if (token.equals("|") && time.measure > 0) {
					part.measures.get(time.measure - 1).repeatEnd = 2;
				}
				repeat.alternative = (token.equals("|") ? repeat.alternative + 1 : 0);
				repeat.start = time.measure;
			} else if (token.equals("}") && !repeats.isEmpty()) {
				if (time.measure > 0) {
					part.measures.get(time.measure - 1).repeatEnd = repeats.get(repeats.size() - 1).times;
				}
			} else if (token.equals("~")) {
				if (last != null) {
					last.pitches.forEach(pitch -> pitch.tieStart = true);
				}
			} else if (token.equals("-")) {
				if (last != null) {
					Event added = last.copy();
					last.pitches.forEach(pitch -> pitch.tieStart = true);
					added.chord = null;
					added.actual = added.normal = 1;
					time.add(added, Score.QUARTER, pickup);
					last = added;
				}
			} else if (NOTE.matcher(token).matches()) {
				Event event = new Event();
				long duration = readNote(token, event, tonic, key);
				event.grace = grace;
				if (grace) {
					event.type = 8;
					time.getMeasure().voice(0).add(event);
				} else {
					event.actual = tuplet[0];
					event.normal = tuplet[1];
					time.add(event, duration * tuplet[1] / tuplet[0], pickup);
					last = event;
				}
			}
		}
		for (Part each : score.parts) {
			joinTiedNotes(each);
			while (!each.measures.isEmpty() && each.measures.get(each.measures.size() - 1).voices.isEmpty()) {
				each.measures.remove(each.measures.size() - 1);
			}
		}
		score.parts.removeIf(each -> each.measures.isEmpty());
		return score;
	}

	/** 1 - - -: a single note, not 4 tied ones */
	private static void joinTiedNotes(Part part) {
		for (Measure measure : part.measures) {
			for (List<Event> voice : measure.voices) {
				for (int i = 0; i + 1 < voice.size(); ) {
					Event event = voice.get(i);
					Event next = voice.get(i + 1);
					boolean same = (event.actual == 1 && next.actual == 1 && !event.grace && !next.grace && next.chord == null && event.pitches.size() == next.pitches.size() && next.type == 4 && next.dots == 0 && event.type <= 4);
					for (int p = 0; same && p < event.pitches.size(); p++) {
						same = (event.pitches.get(p).tieStart && event.pitches.get(p).getMidi() == next.pitches.get(p).getMidi());
					}
					same &= (!event.isRest() || (event.hidden && next.hidden));
					long duration = event.getDuration() + next.getDuration();
					if (same && event.copy().setDuration(duration)) {
						event.setDuration(duration);
						for (int p = 0; p < event.pitches.size(); p++) {
							event.pitches.get(p).tieStart = next.pitches.get(p).tieStart;
						}
						voice.remove(i + 1);
					} else {
						i ++;
					}
				}
			}
		}
	}

	private static long readNote(String token, Event event, int tonic, int key) {
		int type = 4;
		int dots = 0;
		int alter = 0;
		Pitch pitch = null;
		for (char c : token.toCharArray()) {
			if (c == 'q') type = 8;
			else if (c == 's') type = 16;
			else if (c == 'd') type = 32;
			else if (c == 'h') type = 64;
			else if (c == '.') dots ++;
			else if (c == '#') alter = 1;
			else if (c == 'b') alter = -1;
			else if (c == '\'' && pitch != null) pitch.octave ++;
			else if (c == ',' && pitch != null) pitch.octave --;
			else if (c >= '1' && c <= '7') {
				pitch = getPitch(tonic, key, c - '1', alter);
				event.pitches.add(pitch);
				alter = 0;
			}
		}
		long duration = Score.WHOLE / type;
		return 2 * duration - (duration >> dots);
	}

	private static Pitch getPitch(int tonic, int key, int degree, int alter) {
		int midi = (tonic == 0 ? 60 : tonic) + DEGREES[degree];
		Pitch pitch = Score.getPitch(midi, key);
		for (char step : Score.STEPS.toCharArray()) {
			// name of the note in this key
			for (int octave = pitch.octave - 1; octave <= pitch.octave + 1; octave++) {
				Pitch candidate = new Pitch(step, Score.getKeyAlter(key, step), octave);
				if (candidate.getMidi() == midi) {
					pitch = candidate;
				}
			}
		}
		pitch.alter += alter;
		return pitch;
	}

	// ---- writing

	@Override
	public byte[] write(Score score) {
		StringBuilder text = new StringBuilder("% jianpu-ly\n");
		text.append("title=" + line(score.title) + "\n");
		text.append(score.composer.isEmpty() ? "" : "composer=" + line(score.composer) + "\n");
		boolean first = true;
		for (Part part : score.getPitchedParts()) {
			text.append(first ? "" : "\nNextPart\n");
			first = false;
			text.append(part.name.isEmpty() ? "" : "instrument=" + line(part.name) + "\n");
			this.writePart(text, part);
		}
		return toBytes(text);
	}

	private void writePart(StringBuilder text, Part part) {
		Map<Integer, String> before = new HashMap<Integer, String>();
		Map<Integer, String> after = new HashMap<Integer, String>();
		findRepeats(part, before, after);
		int key = 0;
		for (int m = 0; m < part.measures.size(); m++) {
			Measure measure = part.measures.get(m);
			key = (measure.key != null ? measure.key : key);
			text.append(before.getOrDefault(m, ""));
			text.append(measure.key != null || m == 0 ? "1=" + Score.getMajorKeyName(key) + " " : "");
			text.append(measure.beats > 0 ? measure.beats + "/" + measure.beatType + " " : "");
			text.append(measure.tempo > 0 ? "4=" + Math.round(measure.tempo) + " " : "");
			String name = Score.getMajorKeyName(key);
			int tonic = new Pitch(name.charAt(0), name.length() > 1 ? (name.charAt(1) == '#' ? 1 : -1) : 0, 4).getMidi();
			writeEvents(text, measure.voices.isEmpty() ? new ArrayList<Event>() : measure.voices.get(0), tonic, key);
			String end = after.get(m);
			text.append(end == null ? "|\n" : end + "\n");
		}
	}

	/** braces have to be nested correctly: only complete structures are written */
	private static void findRepeats(Part part, Map<Integer, String> before, Map<Integer, String> after) {
		int start = 0;
		int count = part.measures.size();
		for (int m = 0; m < count; m++) {
			Measure measure = part.measures.get(m);
			start = (measure.repeatStart ? m : start);
			if (measure.repeatEnd > 0 && measure.ending == 0) {
				before.put(start, "R" + (measure.repeatEnd > 2 ? measure.repeatEnd : "") + "{ ");
				after.put(m, "}");
				start = m + 1;
			} else if (measure.repeatEnd > 0) {
				int ending = m;
				while (ending > start && part.measures.get(ending - 1).ending == measure.ending) {
					ending --;
				}
				if (ending == start) {
					continue;
				}
				before.put(start, "R{ ");
				after.put(ending - 1, "} A{");
				for (int inside = ending; inside < m; inside++) {
					after.put(inside, "");
				}
				int end = m;
				while (end + 1 < count && part.measures.get(end + 1).ending != 0) {
					if (part.measures.get(end).repeatEnd > 0) {
						after.put(end, "|");
					} else {
						after.put(end, "");
					}
					end ++;
				}
				after.put(end, "}");
				start = end + 1;
				m = end;
			}
		}
	}

	private static void writeEvents(StringBuilder text, List<Event> events, int tonic, int key) {
		int tuplet = 0;
		for (int i = 0; i < events.size(); i++) {
			Event event = events.get(i);
			if (event.grace) {
				text.append("g[" + getPitches(event, tonic, key) + "] ");
				continue;
			}
			if (tuplet == 0 && event.actual != event.normal) {
				tuplet = Score.getTupletSize(events, i);
				text.append(event.actual + "[ ");
			}
			String notes = (event.isRest() ? "0" : getPitches(event, tonic, key));
			long duration = Score.WHOLE / event.type;
			duration = 2 * duration - (duration >> event.dots);
			long first = duration;
			long beats = 0;
			if (event.type <= 2) {
				// 1 - - -
				beats = duration / Score.QUARTER;
				first = duration - (beats - 1) * Score.QUARTER;
				if (first > Score.QUARTER) {
					first = Score.QUARTER;
				}
			}
			String prefix = (event.type <= 4 ? "" : event.type == 8 ? "q" : event.type == 16 ? "s" : event.type == 32 ? "d" : "h");
			text.append(prefix + notes + (event.type >= 4 ? "..".substring(0, Math.min(2, event.dots)) : "") + " ");
			for (int b = 1; b < beats; b++) {
				text.append(event.isRest() ? "0 " : "- ");
			}
			long missing = duration - (beats > 0 ? beats * Score.QUARTER : first);
			if (missing > 0) {
				text.append((event.isRest() ? "" : "~ ") + "q" + notes + " ");
			}
			text.append(event.pitches.stream().anyMatch(pitch -> pitch.tieStart) ? "~ " : "");
			if (tuplet > 0 && --tuplet == 0) {
				text.append("] ");
			}
		}
	}

	private static String getPitches(Event event, int tonic, int key) {
		StringBuilder text = new StringBuilder();
		for (Pitch pitch : event.pitches) {
			int interval = pitch.getMidi() - pitch.alter + Score.getKeyAlter(key, pitch.step) - tonic;	// without accidental
			int octave = Math.floorDiv(interval, 12);
			int degree = 0;
			while (degree < 6 && DEGREES[degree] != Math.floorMod(interval, 12)) {
				degree ++;
			}
			int alter = pitch.alter - Score.getKeyAlter(key, pitch.step);
			text.append(alter > 0 ? "#" : alter < 0 ? "b" : "").append(degree + 1);
			for (int o = 0; o < Math.abs(octave); o++) {
				text.append(octave > 0 ? "'" : ",");
			}
		}
		return text.toString();
	}
}
