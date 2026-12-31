package app.tuxguitar.io.video;

import java.util.Arrays;
import java.util.List;

import app.tuxguitar.util.TGAbstractContext;

/** What is displayed in the video */
public class TGVideoSettings {

	/** options of the command line, they are attributes of the context when a file is written */
	public static final String ATTRIBUTE_PREFIX = "video.";
	private static final List<String> YES = Arrays.asList("true", "yes", "1", "on");
	private static final List<String> NO = Arrays.asList("false", "no", "0", "off");
	private static final int MAX_SIZE = 4096;

	private int width = 1280;
	private int height = 720;
	private int zoom = 100;				// percent
	private int track = 0;				// number, 0: first one with strings
	private boolean score = true;
	private boolean tablature = true;
	private boolean fretBoard = true;
	private boolean multiTrack;
	private boolean linear;
	private boolean compact = true;
	private boolean chordName = true;
	private boolean chordDiagram = true;
	private boolean metronome;
	private boolean countIn;

	/** reads the options which exist in the context */
	public void load(TGAbstractContext context) {
		this.score = getBoolean(context, "show-score", this.score);
		this.tablature = getBoolean(context, "show-tablature", this.tablature);
		this.fretBoard = getBoolean(context, "show-fretboard", this.fretBoard);
		this.multiTrack = getBoolean(context, "multi-track", this.multiTrack);
		this.compact = getBoolean(context, "compact", this.compact);
		this.chordName = getBoolean(context, "chord-name", this.chordName);
		this.chordDiagram = getBoolean(context, "chord-diagram", this.chordDiagram);
		this.metronome = getBoolean(context, "metronome", this.metronome);
		this.countIn = getBoolean(context, "count-in", this.countIn);
		String layout = getText(context, "layout");
		if (layout != null) {
			if (!layout.equals("linear") && !layout.equals("page")) {
				throw new IllegalArgumentException("layout is linear or page, not " + layout);
			}
			this.linear = layout.equals("linear");
		}
		String size = getText(context, "size");
		if (size != null) {
			if (!size.matches("\\d{2,4}x\\d{2,4}")) {
				throw new IllegalArgumentException("size is not valid (example: 1280x720): " + size);
			}
			this.setSize(Integer.parseInt(size.split("x")[0]), Integer.parseInt(size.split("x")[1]));
		}
		String number = getText(context, "track");
		if (number != null) {
			this.track = Integer.parseInt(number);
		}
		String scale = getText(context, "zoom");
		if (scale != null) {
			try {
				// 1.5 or 150%
				float value = Float.parseFloat(scale.replace("%", ""));
				this.setZoom(Math.round(scale.endsWith("%") || value > 10 ? value : 100 * value));
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException("zoom is not a number: " + scale);
			}
		}
		if (!this.score && !this.tablature) {
			throw new IllegalArgumentException("score or tablature is needed");
		}
	}

	private static String getText(TGAbstractContext context, String name) {
		Object value = context.getAttribute(ATTRIBUTE_PREFIX + name);
		return (value == null ? null : value.toString().trim().toLowerCase());
	}

	private static boolean getBoolean(TGAbstractContext context, String name, boolean defaultValue) {
		String text = getText(context, name);
		if (text != null && !YES.contains(text) && !NO.contains(text)) {
			throw new IllegalArgumentException(name + " is true or false, not " + text);
		}
		return (text == null ? defaultValue : YES.contains(text));
	}

	public void setSize(int width, int height) {
		if (width < 160 || height < 120 || width > MAX_SIZE || height > MAX_SIZE) {
			throw new IllegalArgumentException("size is not possible: " + width + "x" + height);
		}
		// colors are shared by 2 pixels
		this.width = width - width % 2;
		this.height = height - height % 2;
	}

	public int getWidth() {
		return this.width;
	}

	public int getHeight() {
		return this.height;
	}

	public int getZoom() {
		return this.zoom;
	}

	public void setZoom(int zoom) {
		this.zoom = Math.max(25, Math.min(1000, zoom));
	}

	public int getTrack() {
		return this.track;
	}

	public void setTrack(int track) {
		this.track = track;
	}

	public boolean isScore() {
		return this.score;
	}

	public void setScore(boolean score) {
		this.score = score;
	}

	public boolean isTablature() {
		return this.tablature;
	}

	public void setTablature(boolean tablature) {
		this.tablature = tablature;
	}

	public boolean isFretBoard() {
		return this.fretBoard;
	}

	public void setFretBoard(boolean fretBoard) {
		this.fretBoard = fretBoard;
	}

	public boolean isMultiTrack() {
		return this.multiTrack;
	}

	public void setMultiTrack(boolean multiTrack) {
		this.multiTrack = multiTrack;
	}

	public boolean isLinear() {
		return this.linear;
	}

	public void setLinear(boolean linear) {
		this.linear = linear;
	}

	public boolean isCompact() {
		return this.compact;
	}

	public boolean isChordName() {
		return this.chordName;
	}

	public void setChordName(boolean chordName) {
		this.chordName = chordName;
	}

	public boolean isChordDiagram() {
		return this.chordDiagram;
	}

	public void setChordDiagram(boolean chordDiagram) {
		this.chordDiagram = chordDiagram;
	}

	public boolean isMetronome() {
		return this.metronome;
	}

	public void setMetronome(boolean metronome) {
		this.metronome = metronome;
	}

	public boolean isCountIn() {
		return this.countIn;
	}

	public void setCountIn(boolean countIn) {
		this.countIn = countIn;
	}
}
