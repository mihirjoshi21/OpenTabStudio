package app.tuxguitar.song.models;

/**
 * Symbols attached to a whole beat (possibly a rest).
 * "code" is used in files and action names: never change an existing one.
 * Two marks sharing the same (non zero) group exclude each other.
 */
public enum TGBeatMark {

	FERMATA_SHORT("fermata-short", 1),
	FERMATA("fermata", 1),
	FERMATA_LONG("fermata-long", 1),
	GOLPE_FINGER("golpe-finger", 2),
	GOLPE_THUMB("golpe-thumb", 2),
	DEAD_SLAP("dead-slap", 0),
	WAH_OPEN("wah-open", 3),
	WAH_CLOSED("wah-closed", 3),
	RASGUEADO("rasgueado", 0),
	/** notes are replaced with slashes on the score: only rhythm is written */
	SLASH("slash", 0);

	private final String code;
	private final int group;

	private TGBeatMark(String code, int group) {
		this.code = code;
		this.group = group;
	}

	public String getCode() {
		return this.code;
	}

	public boolean excludes(TGBeatMark other) {
		return (this != other && this.group != 0 && this.group == other.group);
	}

	/** false if this mark only changes the way notes are drawn */
	public boolean isSymbol() {
		return (this != SLASH);
	}

	public static TGBeatMark fromCode(String code) {
		for (TGBeatMark value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
