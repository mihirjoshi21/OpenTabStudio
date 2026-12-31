package app.tuxguitar.song.models;

/**
 * Symbols attached to a single note.
 * "code" is used in files and action names: never change an existing one.
 * Two articulations sharing the same (non zero) group exclude each other.
 */
public enum TGArticulation {

	LEFT_HAND_TAPPING("left-hand-tapping", 0, false),
	FADE_OUT("fade-out", 1, false),
	VOLUME_SWELL("volume-swell", 1, false),
	UPPER_MORDENT("upper-mordent", 2, false),
	LOWER_MORDENT("lower-mordent", 2, false),
	TURN("turn", 2, false),
	INVERTED_TURN("inverted-turn", 2, false),
	PICK_SCRAPE_DOWN("pick-scrape-down", 3, false),
	PICK_SCRAPE_UP("pick-scrape-up", 3, false),
	TENUTO("tenuto", 0, true),
	WIDE_VIBRATO("wide-vibrato", 0, false),
	SLIDE_IN_BELOW("slide-in-below", 4, false),
	SLIDE_IN_ABOVE("slide-in-above", 4, false),
	SLIDE_OUT_DOWN("slide-out-down", 5, false),
	SLIDE_OUT_UP("slide-out-up", 5, false),
	PALM_MUTE_MEDIUM("palm-mute-medium", 6, false),	// palm mute without any of these is the strongest one
	PALM_MUTE_LIGHT("palm-mute-light", 6, false),
	LEGATO_SLIDE("legato-slide", 7, false);	// slide, target note is not played again

	private final String code;
	private final int group;
	private final boolean percussionAllowed;

	private TGArticulation(String code, int group, boolean percussionAllowed) {
		this.code = code;
		this.group = group;
		this.percussionAllowed = percussionAllowed;
	}

	public String getCode() {
		return this.code;
	}

	public boolean isPercussionAllowed() {
		return this.percussionAllowed;
	}

	public boolean excludes(TGArticulation other) {
		return (this != other && this.group != 0 && this.group == other.group);
	}

	/** drawn next to the note or with another effect, other ones are drawn above the measure */
	public boolean isBesideNote() {
		return (this.group >= 4);
	}

	public static TGArticulation fromCode(String code) {
		for (TGArticulation value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
