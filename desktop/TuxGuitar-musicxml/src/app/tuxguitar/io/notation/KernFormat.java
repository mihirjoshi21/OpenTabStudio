package app.tuxguitar.io.notation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;

/** Humdrum **kern: one column for each part, one line for each time. Alternate endings have no standard notation */
public class KernFormat extends NotationFormat {

	private static final Pattern DURATION = Pattern.compile("(\\d+)(?:%(\\d+))?(\\.*)");
	private static final Pattern PITCH = Pattern.compile("([a-gA-G])\\1*([#\\-n]*)");
	private static final String SHARPS = "fcgdaeb";
	private static final String FLATS = "beadgcf";

	public KernFormat() {
		super("Humdrum", "text/x-humdrum", "krn", "kern", "hum");
	}

	private static class Spine {
		private Part part;		// null if it does not contain notes
		private long end;		// of the last note
	}

	@Override
	public boolean isDetected(byte[] content) {
		String text = new String(content, 0, Math.min(content.length, 5000), java.nio.charset.StandardCharsets.ISO_8859_1);
		return Pattern.compile("(?m)^\\*\\*(kern|text|dynam|recip|silbe)\\b.*").matcher(text).find() && text.contains("**kern");
	}

	// ---- reading

	@Override
	public Score read(byte[] content) {
		Score score = new Score();
		List<Spine> spines = new ArrayList<Spine>();
		long start = 0;	// of measure
		boolean repeatStart = false;
		for (String line : toText(content).split("\n")) {
			if (line.startsWith("!!!OTL") && score.title.isEmpty()) {
				score.title = line.substring(line.indexOf(':') + 1).trim();
			} else if (line.startsWith("!!!COM") && score.composer.isEmpty()) {
				score.composer = line.substring(line.indexOf(':') + 1).trim();
			}
			if (line.isEmpty() || line.startsWith("!")) {
				continue;
			}
			String[] tokens = line.split("\t");
			if (tokens[0].startsWith("**")) {
				if (!score.parts.isEmpty()) {
					break;	// another piece
				}
				for (String token : tokens) {
					Spine spine = new Spine();
					if (token.equals("**kern")) {
						spine.part = new Part("");
						score.parts.add(spine.part);
					}
					spines.add(spine);
				}
			} else if (tokens[0].startsWith("*")) {
				for (int i = 0; i < tokens.length && i < spines.size(); i++) {
					if (spines.get(i).part != null) {
						readInterpretation(tokens[i], this.getMeasure(spines.get(i).part, start, spines), spines.get(i).part);
					}
				}
				spines = getNextSpines(spines, tokens);
			} else if (tokens[0].startsWith("=")) {
				long end = getTime(spines, true);
				boolean empty = (end == start);
				for (Part part : score.parts) {
					Measure last = (part.measures.isEmpty() ? null : part.measures.get(part.measures.size() - 1));
					if (last != null && tokens[0].matches("=.*:\\|?!.*|=.*:\\|.*")) {
						last.repeatEnd = 2;
					}
				}
				repeatStart |= tokens[0].matches("=.*!?\\|:.*");
				if (!empty || score.parts.stream().allMatch(part -> part.measures.isEmpty())) {
					if (!empty) {
						for (Part part : score.parts) {
							part.measures.add(null);	// next measure
						}
					}
					start = end;
				}
				for (Spine spine : spines) {
					spine.end = end;
				}
				if (repeatStart) {
					for (Part part : score.parts) {
						this.getMeasure(part, start, spines).repeatStart = true;
					}
					repeatStart = false;
				}
			} else {
				long time = getTime(spines, false);
				for (int i = 0; i < tokens.length && i < spines.size(); i++) {
					Spine spine = spines.get(i);
					if (spine.part == null || tokens[i].equals(".")) {
						continue;
					}
					int voice = 0;
					for (int j = 0; j < i; j++) {
						voice += (spines.get(j).part == spine.part ? 1 : 0);
					}
					List<Event> events = this.getMeasure(spine.part, start, spines).voice(voice);
					long gap = time - start - Score.getDuration(events);
					if (gap > 0) {
						Event rest = new Event();
						rest.hidden = true;
						Score.add(events, rest, gap);
					}
					spine.end = time + addEvent(events, tokens[i]);
				}
			}
		}
		for (Part part : score.parts) {
			part.measures.removeIf(measure -> measure == null);
			if (!part.measures.isEmpty() && part.measures.get(part.measures.size() - 1).voices.isEmpty()) {
				part.measures.remove(part.measures.size() - 1);
			}
			if (part.measures.size() > 1) {
				Measure first = part.measures.get(0);
				first.pickup = (first.beats > 0 && first.getDuration() < Score.WHOLE * first.beats / first.beatType);
			}
		}
		// the lowest part is the first one
		Collections.reverse(score.parts);
		return score;
	}

	private Measure getMeasure(Part part, long start, List<Spine> spines) {
		int last = part.measures.size() - 1;
		if (last < 0) {
			return part.addMeasure();
		}
		if (part.measures.get(last) == null) {
			part.measures.set(last, new Measure());
		}
		return part.measures.get(last);
	}

	private static long getTime(List<Spine> spines, boolean last) {
		long time = -1;
		for (Spine spine : spines) {
			if (spine.part != null) {
				time = (time < 0 ? spine.end : last ? Math.max(time, spine.end) : Math.min(time, spine.end));
			}
		}
		return Math.max(0, time);
	}

	private static List<Spine> getNextSpines(List<Spine> spines, String[] tokens) {
		List<Spine> next = new ArrayList<Spine>();
		for (int i = 0; i < spines.size(); i++) {
			String token = (i < tokens.length ? tokens[i] : "*");
			Spine spine = spines.get(i);
			if (token.equals("*^")) {
				Spine added = new Spine();
				added.part = spine.part;
				added.end = spine.end;
				next.add(spine);
				next.add(added);
			} else if (token.equals("*v") && i > 0 && tokens[i - 1].equals("*v") && !next.isEmpty()) {
				Spine merged = next.get(next.size() - 1);
				merged.end = Math.max(merged.end, spine.end);
			} else if (token.equals("*x") && i + 1 < spines.size() && i + 1 < tokens.length && tokens[i + 1].equals("*x")) {
				next.add(spines.get(++i));
				next.add(spine);
			} else if (!token.equals("*-")) {
				next.add(spine);
			}
		}
		return next;
	}

	private static void readInterpretation(String token, Measure measure, Part part) {
		if (token.startsWith("*k[")) {
			int sharps = 0;
			for (char c : token.toCharArray()) {
				sharps += (c == '#' ? 1 : c == '-' ? -1 : 0);
			}
			measure.key = Math.max(-7, Math.min(7, sharps));
		} else if (token.matches("\\*M\\d+/\\d+.*")) {
			String[] time = token.substring(2).split("/");
			measure.beats = Integer.parseInt(time[0]);
			measure.beatType = Integer.parseInt(time[1].replaceAll("\\D.*", ""));
		} else if (token.matches("\\*MM\\d+(\\.\\d+)?")) {
			measure.tempo = Double.parseDouble(token.substring(3));
		} else if (token.matches("\\*clef[GFC][v^]*\\d")) {
			measure.clef = "" + token.charAt(5) + token.charAt(token.length() - 1);
			measure.clefOctave = (token.contains("v") ? -1 : token.contains("^") ? 1 : 0);
		} else if (token.startsWith("*I\"")) {
			part.name = token.substring(3).trim();
		}
	}

	/** @return duration */
	private static long addEvent(List<Event> events, String token) {
		Event event = new Event();
		long duration = 0;
		boolean first = true;
		for (String note : token.split(" ")) {
			Matcher matcher = DURATION.matcher(note);
			if (first && matcher.find()) {
				duration = readDuration(event, matcher);
			}
			first = false;
			event.grace |= note.contains("q");
			event.hidden |= note.contains("yy");
			if (note.contains("r")) {
				continue;
			}
			Matcher pitchMatcher = PITCH.matcher(note);
			if (pitchMatcher.find()) {
				String letters = pitchMatcher.group().replaceAll("[^a-gA-G]", "");
				String accidental = pitchMatcher.group(2);
				int octave = (Character.isLowerCase(letters.charAt(0)) ? 3 + letters.length() : 4 - letters.length());
				Pitch pitch = new Pitch(Character.toUpperCase(letters.charAt(0)), accidental.contains("#") ? accidental.length() : accidental.contains("-") ? -accidental.length() : 0, octave);
				pitch.tieStart = (note.contains("[") || note.contains("_"));
				event.pitches.add(pitch);
			}
		}
		if (event.grace) {
			event.type = 8;
			event.dots = 0;
			event.actual = event.normal = 1;
			if (!event.isRest()) {
				events.add(event);
			}
			return 0;
		}
		Score.add(events, event, duration);
		return duration;
	}

	private static long readDuration(Event event, Matcher matcher) {
		int dots = matcher.group(3).length();
		long numerator = (matcher.group(2) != null ? Long.parseLong(matcher.group(2)) : 1);
		long denominator = Long.parseLong(matcher.group(1));
		if (denominator == 0) {
			// 0: 2 whole notes, 00: 4
			numerator = 1 << matcher.group(1).length();
			denominator = 1;
		}
		long duration = Score.WHOLE * numerator / denominator;
		duration = 2 * duration - (duration >> dots);
		// 12: 3 notes in the time of 2 eighths
		int actual = (int) denominator;
		while (actual % 2 == 0) {
			actual /= 2;
		}
		if (actual > 1 && actual <= 13) {
			event.actual = actual;
			event.normal = Score.getNormal(actual);
		}
		return duration;
	}

	// ---- writing

	@Override
	public byte[] write(Score score) {
		List<Part> parts = score.getPitchedParts();
		Collections.reverse(parts);
		StringBuilder text = new StringBuilder();
		text.append(score.composer.isEmpty() ? "" : "!!!COM: " + line(score.composer) + "\n");
		text.append(score.title.isEmpty() ? "" : "!!!OTL: " + line(score.title) + "\n");
		appendRow(text, parts, part -> "**kern");
		appendRow(text, parts, part -> "*I\"" + line(part.name));
		int count = 0;
		for (Part part : parts) {
			count = Math.max(count, part.measures.size());
		}
		for (int m = 0; m < count; m++) {
			this.writeMeasure(text, parts, m, m > 0 && parts.get(0).measures.get(m - 1).repeatEnd > 0);
		}
		appendRow(text, parts, part -> (part.measures.get(part.measures.size() - 1).repeatEnd > 0 ? "==:|!" : "=="));
		appendRow(text, parts, part -> "*-");
		return toBytes(text);
	}

	private interface Cell {
		String get(Part part);
	}

	private static void appendRow(StringBuilder text, List<Part> parts, Cell cell) {
		for (int p = 0; p < parts.size(); p++) {
			text.append(p > 0 ? "\t" : "").append(cell.get(parts.get(p)));
		}
		text.append("\n");
	}

	private void writeMeasure(StringBuilder text, List<Part> parts, int m, boolean afterRepeat) {
		boolean open = parts.get(0).measures.get(m).repeatStart;
		String bar = "=" + (m + 1) + (afterRepeat && open ? ":|!|:" : afterRepeat ? ":|!" : open ? "!|:" : m == 0 ? "-" : "");
		appendRow(text, parts, part -> bar);
		if (parts.stream().anyMatch(part -> part.measures.get(m).clef != null)) {
			appendRow(text, parts, part -> {
				Measure measure = part.measures.get(m);
				return (measure.clef == null ? "*" : "*clef" + measure.clef.charAt(0) + (measure.clefOctave < 0 ? "v" : measure.clefOctave > 0 ? "^" : "") + measure.clef.charAt(1));
			});
		}
		if (parts.stream().anyMatch(part -> part.measures.get(m).key != null)) {
			appendRow(text, parts, part -> (part.measures.get(m).key == null ? "*" : getKey(part.measures.get(m).key)));
		}
		Measure first = parts.get(0).measures.get(m);
		if (first.beats > 0) {
			appendRow(text, parts, part -> "*M" + first.beats + "/" + first.beatType);
		}
		double tempo = parts.stream().mapToDouble(part -> part.measures.get(m).tempo).max().getAsDouble();
		if (tempo > 0) {
			appendRow(text, parts, part -> "*MM" + (tempo == Math.rint(tempo) ? String.valueOf((long) tempo) : String.valueOf(tempo)));
		}
		// one more column for each voice
		int[] columns = new int[parts.size()];
		java.util.Arrays.fill(columns, 1);
		boolean split = true;
		while (split) {
			split = false;
			StringBuilder row = new StringBuilder();
			for (int p = 0; p < parts.size(); p++) {
				boolean more = (columns[p] < parts.get(p).measures.get(m).voices.size());
				for (int c = 0; c < columns[p]; c++) {
					row.append(row.length() > 0 ? "\t" : "").append(more && c == columns[p] - 1 ? "*^" : "*");
				}
				columns[p] += (more ? 1 : 0);
				split |= more;
			}
			text.append(split ? row + "\n" : "");
		}
		this.writeNotes(text, parts, m, columns);
		for (int p = 0; p < parts.size(); p++) {
			if (columns[p] > 1) {
				StringBuilder row = new StringBuilder();
				for (int q = 0; q < parts.size(); q++) {
					for (int c = 0; c < columns[q]; c++) {
						row.append(row.length() > 0 ? "\t" : "").append(p == q ? "*v" : "*");
					}
				}
				text.append(row + "\n");
				columns[p] = 1;
			}
		}
	}

	private void writeNotes(StringBuilder text, List<Part> parts, int m, int[] columns) {
		List<List<Event>> voices = new ArrayList<List<Event>>();
		for (int p = 0; p < parts.size(); p++) {
			for (int c = 0; c < columns[p]; c++) {
				voices.add(parts.get(p).measures.get(m).voices.size() > c ? parts.get(p).measures.get(m).voices.get(c) : new ArrayList<Event>());
			}
		}
		TreeSet<Long> times = new TreeSet<Long>();
		for (List<Event> voice : voices) {
			long time = 0;
			for (Event event : voice) {
				times.add(time);
				time += event.getDuration();
			}
		}
		for (long time : times) {
			// grace notes are alone on their lines
			List<List<Event>> graces = new ArrayList<List<Event>>();
			List<Event> row = new ArrayList<Event>();
			int graceCount = 0;
			for (List<Event> voice : voices) {
				List<Event> grace = new ArrayList<Event>();
				Event found = null;
				long position = 0;
				for (Event event : voice) {
					if (position == time && event.grace) {
						grace.add(event);
					} else if (position == time && found == null) {
						found = event;
					}
					position += event.getDuration();
				}
				graces.add(grace);
				graceCount = Math.max(graceCount, grace.size());
				row.add(found);
			}
			for (int g = 0; g < graceCount; g++) {
				for (int v = 0; v < voices.size(); v++) {
					text.append(v > 0 ? "\t" : "").append(g < graces.get(v).size() ? getToken(graces.get(v).get(g)) : ".");
				}
				text.append("\n");
			}
			for (int v = 0; v < voices.size(); v++) {
				text.append(v > 0 ? "\t" : "").append(row.get(v) == null ? "." : getToken(row.get(v)));
			}
			text.append("\n");
		}
	}

	private static String getKey(int key) {
		StringBuilder text = new StringBuilder("*k[");
		for (int i = 0; i < Math.abs(key); i++) {
			text.append(key > 0 ? SHARPS.charAt(i) + "#" : FLATS.charAt(i) + "-");
		}
		return text + "]";
	}

	private static String getToken(Event event) {
		String duration;
		if (event.grace) {
			duration = event.type + "q";
		} else {
			int numerator = event.normal;
			int denominator = event.type * event.actual;
			while (numerator % 2 == 0 && denominator % 2 == 0) {
				numerator /= 2;
				denominator /= 2;
			}
			if (denominator % numerator == 0) {
				denominator /= numerator;
				numerator = 1;
			}
			duration = denominator + (numerator > 1 ? "%" + numerator : "") + "...".substring(0, event.dots);
		}
		if (event.isRest()) {
			return duration + "r" + (event.hidden ? "yy" : "");
		}
		StringBuilder text = new StringBuilder();
		for (Pitch pitch : event.pitches) {
			text.append(text.length() > 0 ? " " : "").append(pitch.tieStart && !pitch.tieStop ? "[" : "").append(duration);
			char letter = (pitch.octave >= 4 ? Character.toLowerCase(pitch.step) : pitch.step);
			for (int i = 0; i < (pitch.octave >= 4 ? pitch.octave - 3 : 4 - pitch.octave); i++) {
				text.append(letter);
			}
			for (int i = 0; i < Math.abs(pitch.alter); i++) {
				text.append(pitch.alter > 0 ? "#" : "-");
			}
			text.append(pitch.tieStart && pitch.tieStop ? "_" : pitch.tieStop ? "]" : "");
		}
		return text.toString();
	}
}
