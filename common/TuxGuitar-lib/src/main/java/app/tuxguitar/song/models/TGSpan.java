package app.tuxguitar.song.models;

/**
 * Notation covering several consecutive beats.
 *
 * Each covered beat is flagged, so a span survives when beats are inserted, removed or moved.
 * The first beat is also flagged as "start": it separates a span from another one of same type just before it.
 *
 * "code" is used in files and action names: never change an existing one.
 * Two spans sharing the same (non zero) group exclude each other.
 */
public enum TGSpan {

	CRESCENDO("crescendo", 1, 0),
	DECRESCENDO("decrescendo", 1, 0),
	SLUR("slur", 0, 0),
	OTTAVA_ALTA("8va", 2, 1),
	OTTAVA_BASSA("8vb", 2, -1),
	QUINDICESIMA_ALTA("15ma", 2, 2),
	QUINDICESIMA_BASSA("15mb", 2, -2),
	SUSTAIN_PEDAL("sustain-pedal", 0, 0);

	private final String code;
	private final int group;
	private final int octaves;

	private TGSpan(String code, int group, int octaves) {
		this.code = code;
		this.group = group;
		this.octaves = octaves;
	}

	public String getCode() {
		return this.code;
	}

	/** number of octaves between written and played pitch (positive: played higher than written) */
	public int getOctaves() {
		return this.octaves;
	}

	public boolean excludes(TGSpan other) {
		return (this != other && this.group != 0 && this.group == other.group);
	}

	public static TGSpan fromCode(String code) {
		for (TGSpan value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
