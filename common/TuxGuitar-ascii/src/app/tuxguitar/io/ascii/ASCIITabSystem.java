package app.tuxguitar.io.ascii;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One line of tablature: a group of text lines, one for each string. All columns are counted from the start of the text line. */
public class ASCIITabSystem {

	private static final int MAX_FRET = 29;
	private static final int MAX_SLIDE_COLUMNS = 6;
	private static final int FULL_BEND = 4;	// in quarter tones
	private static final int MAX_BEND = 12;

	private static final Pattern LINE = Pattern.compile("^(\\s*)([A-Ha-h][#b]?)?(-?\\d(?=\\s*[|:]))?\\s*(?=[-|:])(\\S+)(.*)$");
	private static final Pattern CONTENT = Pattern.compile("[-0-9|:hHpPbBrRsStTvVwWxXoOgG/\\\\~^*().<>\\[\\]=+,'\"]+");
	private static final Pattern REPEAT_COUNT = Pattern.compile("^\\s*\\(?\\s*[xX]\\s*(\\d{1,2})\\b.*|^\\s*\\(?\\s*(\\d{1,2})\\s*[xX]\\b.*");

	/** One line, for one string */
	public static class Line {
		private String label;
		private String text;	// what is before the tablature is replaced with spaces
		private int start;
		private int repeatCount;
	}

	public static class Note {
		private int string;
		private int column;
		private int end;	// column after the number
		private int fret;
		private boolean dead;
		private boolean ghost;
		private boolean tied;
		private boolean harmonic;
		private boolean tapping;
		private boolean hammer;
		private boolean slide;
		private boolean slideInBelow;
		private boolean slideInAbove;
		private boolean slideOutUp;
		private boolean slideOutDown;
		private boolean vibrato;
		private int bend;
		private boolean release;
		private boolean preBend;

		public int getString() { return this.string; }
		public int getFret() { return this.fret; }
		public boolean isDead() { return this.dead; }
		public boolean isGhost() { return this.ghost; }
		public boolean isTied() { return this.tied; }
		public boolean isHarmonic() { return this.harmonic; }
		public boolean isTapping() { return this.tapping; }
		public boolean isHammer() { return this.hammer; }
		public boolean isSlide() { return this.slide; }
		public boolean isSlideInBelow() { return this.slideInBelow; }
		public boolean isSlideInAbove() { return this.slideInAbove; }
		public boolean isSlideOutUp() { return this.slideOutUp; }
		public boolean isSlideOutDown() { return this.slideOutDown; }
		public boolean isVibrato() { return this.vibrato; }
		/** in quarter tones */
		public int getBend() { return this.bend; }
		public boolean isRelease() { return this.release; }
		public boolean isPreBend() { return this.preBend; }
	}

	/** Notes which are played together */
	public static class Event {
		private int column;
		private int end;
		private final List<Note> notes = new ArrayList<Note>();

		public int getColumn() { return this.column; }
		public int getEnd() { return this.end; }
		public List<Note> getNotes() { return this.notes; }
	}

	public static class Bar {
		private int start;	// first column after the bar line
		private int end;	// column of the next bar line
		private boolean repeatOpen;
		private int repeatClose;
		private final List<Event> events = new ArrayList<Event>();

		public int getStart() { return this.start; }
		public int getEnd() { return this.end; }
		public boolean isRepeatOpen() { return this.repeatOpen; }
		/** number of repetitions, 0 if there is no repeat */
		public int getRepeatClose() { return this.repeatClose; }
		public List<Event> getEvents() { return this.events; }
	}

	private final List<Line> lines;
	private final List<Bar> bars = new ArrayList<Bar>();

	/** @return null if this text is not a line of tablature */
	public static Line parseLine(String text) {
		String clean = text.replace('_', '-').replace('\u2013', '-').replace('\u2014', '-').replace('\u2500', '-').replace('\u2502', '|');
		Matcher matcher = LINE.matcher(clean);
		if (!matcher.matches()) {
			return null;
		}
		String content = matcher.group(4);
		String tail = matcher.group(5);
		int count = content.lastIndexOf('|') + 1;
		if (count > 0 && content.substring(count).matches("[xX]\\d{1,2}")) {
			tail = content.substring(count);
			content = content.substring(0, count);
		}
		int dashes = content.length() - content.replace("-", "").length();
		if (dashes < 3 || dashes * 4 < content.length() || !CONTENT.matcher(content).matches()) {
			return null;
		}
		Line line = new Line();
		line.label = matcher.group(2);
		line.start = matcher.start(4);
		StringBuilder padded = new StringBuilder();
		for (int i = 0; i < line.start; i++) {
			padded.append(' ');
		}
		line.text = padded + content;
		Matcher repeat = REPEAT_COUNT.matcher(tail);
		if (repeat.matches()) {
			line.repeatCount = Integer.parseInt(repeat.group(1) != null ? repeat.group(1) : repeat.group(2));
		}
		return line;
	}

	public ASCIITabSystem(List<Line> lines) {
		this.lines = lines;
		this.align();
		this.findBars();
		for (int i = 0; i < lines.size(); i++) {
			this.addNotes(this.findNotes(i + 1, lines.get(i).text));
		}
	}

	public int countStrings() {
		return this.lines.size();
	}

	/** can be null */
	public String getLabel(int string) {
		return this.lines.get(string - 1).label;
	}

	public List<Bar> getBars() {
		return this.bars;
	}

	/** labels may not have the same width */
	private void align() {
		int start = 0;
		for (Line line : this.lines) {
			start = Math.max(start, line.start);
		}
		for (Line line : this.lines) {
			StringBuilder shift = new StringBuilder();
			for (int i = line.start; i < start; i++) {
				shift.append(' ');
			}
			line.text = shift + line.text;
			line.start = start;
		}
	}

	private char at(Line line, int column) {
		return (column >= 0 && column < line.text.length() ? line.text.charAt(column) : ' ');
	}

	private int count(int column, String characters) {
		int count = 0;
		for (Line line : this.lines) {
			count += (characters.indexOf(at(line, column)) >= 0 ? 1 : 0);
		}
		return count;
	}

	private void findBars() {
		int start = this.lines.get(0).start;
		int length = 0;
		int repeatCount = 0;
		for (Line line : this.lines) {
			length = Math.max(length, line.text.length());
			repeatCount = Math.max(repeatCount, line.repeatCount);
		}
		boolean open = false;
		int from = start;
		for (int column = start; column <= length; column++) {
			if (column < length && this.count(column, "|") * 2 <= this.lines.size()) {
				continue;
			}
			// dots of a repeat are close to the bar line. They can be alone between 2 bar lines
			boolean dotsAfter = this.hasDots(from, column);
			boolean dotsBefore = this.hasDots(column - 1, column) || (column - from > 2 && this.hasDots(column - 2, column));
			boolean empty = true;
			for (int c = from; c < column && empty; c++) {
				empty = (this.count(c, "-0123456789xX") == 0);
			}
			if (column - from <= 2 && (empty || dotsAfter || dotsBefore)) {
				if (dotsAfter || dotsBefore) {
					boolean atStart = this.bars.isEmpty() || (column + 1 < length && this.count(column + 1, "|") == 0 && this.bars.get(this.bars.size() - 1).repeatClose > 0);
					if (atStart) {
						open = true;
					} else {
						this.bars.get(this.bars.size() - 1).repeatClose = 1;
					}
				}
			} else if (!empty) {
				Bar bar = new Bar();
				bar.start = from;
				bar.end = column;
				bar.repeatOpen = open || dotsAfter;
				bar.repeatClose = (dotsBefore ? 1 : 0);
				open = false;
				this.bars.add(bar);
			}
			from = column + 1;
		}
		if (repeatCount > 1 && !this.bars.isEmpty()) {
			Bar last = this.bars.get(this.bars.size() - 1);
			boolean marked = false;
			for (Bar bar : this.bars) {
				marked |= bar.repeatOpen;
			}
			if (!marked && last.repeatClose == 0) {
				this.bars.get(0).repeatOpen = true;
			}
			last.repeatClose = repeatCount - 1;
		}
	}

	/** one or two dots in the 2 columns from this one, and nothing else than lines there */
	private boolean hasDots(int from, int to) {
		for (int column = from; column < Math.min(from + 2, to); column++) {
			int dots = this.count(column, "*oO:");
			if (dots > 0 && dots <= 2 && this.count(column, "0123456789") == 0) {
				return true;
			}
		}
		return false;
	}

	private static boolean isDigit(char c) {
		return (c >= '0' && c <= '9');
	}

	/** @return column after the number */
	private static int skipNumber(String text, int column) {
		int end = column;
		while (end < text.length() && end < column + 2 && isDigit(text.charAt(end)) && Integer.parseInt(text.substring(column, end + 1)) <= MAX_FRET) {
			end++;
		}
		return end;
	}

	private List<Note> findNotes(int string, String text) {
		List<Note> notes = new ArrayList<Note>();
		Note last = null;
		int bar = 0;	// first column of current bar
		int i = this.lines.get(string - 1).start;
		while (i < text.length()) {
			char c = text.charAt(i);
			char before = (i > 0 ? text.charAt(i - 1) : ' ');
			if (c == '|') {
				bar = i;
			}
			boolean held = (c == 'H' && !isDigit(before) && last != null);
			if (!isDigit(c) && c != 'x' && c != 'X' && !held) {
				i++;
				continue;
			}
			Note note = new Note();
			note.string = string;
			note.column = i;
			note.end = (isDigit(c) ? skipNumber(text, i) : i + 1);
			note.dead = (c == 'x' || c == 'X');
			note.tied = held;
			note.fret = (held ? last.fret : note.dead ? 0 : Integer.parseInt(text.substring(i, note.end)));
			i = note.end;
			boolean parentheses = (before == '(');
			if (parentheses) {
				// usual for a note which is still ringing, and for a note which is played softly
				note.tied = (last != null && !note.dead && last.fret == note.fret && !last.dead);
				note.ghost = !note.tied;
			}
			note.harmonic = (before == '<' || before == '[');
			char symbol = (parentheses || note.harmonic) && note.column > 1 ? text.charAt(note.column - 2) : before;
			note.tapping = (symbol == 't' || symbol == 'T');
			boolean linked = (last != null && last.column > bar && (last.hammer || last.slide) && text.substring(last.end, note.column).matches("[-hHpP/\\\\sS(]*"));
			if (!linked && (symbol == '/' || symbol == '\\')) {
				boolean connected = (last != null && last.column > bar && note.column - last.end <= MAX_SLIDE_COLUMNS && (symbol == '/' ? note.fret > last.fret : note.fret < last.fret));
				if (connected && text.substring(last.end, note.column - 1).matches("-*")) {
					last.slide = true;
				} else {
					note.slideInBelow = (symbol == '/');
					note.slideInAbove = (symbol == '\\');
				}
			}
			i = this.parseSymbols(text, i, note);
			notes.add(note);
			last = note;
		}
		return notes;
	}

	/** symbols which follow a note. @return column of what comes next */
	private int parseSymbols(String text, int column, Note note) {
		int i = column;
		while (i < text.length()) {
			char c = text.charAt(i);
			int next = i + 1;
			boolean parenthesis = (next < text.length() && text.charAt(next) == '(');
			int number = next + (parenthesis ? 1 : 0);
			int numberEnd = skipNumber(text, Math.min(number, text.length()));
			int value = (numberEnd > number ? Integer.parseInt(text.substring(number, numberEnd)) : -1);
			int afterNumber = numberEnd + (parenthesis && numberEnd < text.length() && text.charAt(numberEnd) == ')' ? 1 : 0);
			if (c == ')' || c == '>' || c == ']') {
				i++;
			} else if (c == '~' || c == 'v' || c == 'V' || c == 'w' || c == 'W') {
				note.vibrato = true;
				i++;
			} else if (c == 'b' || c == 'B' || c == '^') {
				int amount = (value - note.fret) * 2;
				boolean target = (value >= 0 && amount > 0 && amount <= MAX_BEND);
				note.bend = (target ? amount : FULL_BEND);
				i = (target ? afterNumber : next);
				if (i < text.length() && (text.charAt(i) == 'r' || text.charAt(i) == 'R')) {
					note.release = true;
					i = this.skipReleasedFret(text, i + 1, note.fret);
				}
			} else if ((c == 'r' || c == 'R') && value >= 0 && value < note.fret && (note.fret - value) * 2 <= MAX_BEND) {
				// 9r7: the string is bent before it is played
				note.preBend = true;
				note.release = true;
				note.bend = (note.fret - value) * 2;
				note.fret = value;
				i = afterNumber;
			} else if (c == 'h' || c == 'H' || c == 'p' || c == 'P') {
				note.hammer = this.findNextFret(text, next) >= 0;
				i++;
			} else if (c == 's' || c == 'S') {
				note.slide = this.findNextFret(text, next) >= 0;
				i++;
			} else if (c == '/' || c == '\\') {
				int fret = this.findNextFret(text, next);
				if (fret >= 0 && (value >= 0 || (c == '/' ? fret > note.fret : fret < note.fret))) {
					note.slide = true;
				} else {
					note.slideOutUp = (c == '/');
					note.slideOutDown = (c == '\\');
				}
				i++;
			} else {
				break;
			}
		}
		return i;
	}

	private int skipReleasedFret(String text, int column, int fret) {
		Matcher matcher = Pattern.compile("^\\(?" + fret + "\\)?(?!\\d)").matcher(text.substring(column));
		return column + (matcher.find() ? matcher.end() : 0);
	}

	/** @return -1 if there is no note soon in this bar */
	private int findNextFret(String text, int column) {
		int i = column;
		while (i < text.length() && i < column + MAX_SLIDE_COLUMNS && (text.charAt(i) == '-' || text.charAt(i) == '(')) {
			i++;
		}
		int end = skipNumber(text, Math.min(i, text.length()));
		return (end > i ? Integer.parseInt(text.substring(i, end)) : -1);
	}

	/** Notes may not start at the same column, when numbers do not have the same width */
	private void addNotes(List<Note> notes) {
		for (Note note : notes) {
			for (Bar bar : this.bars) {
				if (note.column < bar.start || note.column >= bar.end) {
					continue;
				}
				Event found = null;
				int index = 0;
				for (Event event : bar.events) {
					if (event.column < note.column) {
						index++;
					}
					boolean sameString = false;
					for (Note other : event.notes) {
						sameString |= (other.string == note.string);
					}
					if (!sameString && note.column < event.end && event.column < note.end && (found == null || event.column == note.column)) {
						found = event;
					}
				}
				if (found == null) {
					found = new Event();
					found.column = note.column;
					found.end = note.end;
					bar.events.add(index, found);
				}
				found.column = Math.min(found.column, note.column);
				found.end = Math.max(found.end, note.end);
				found.notes.add(note);
			}
		}
	}
}
