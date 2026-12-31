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
	PICK_SCRAPE_UP("pick-scrape-up", 3, false);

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

	public static TGArticulation fromCode(String code) {
		for (TGArticulation value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
