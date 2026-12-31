package app.tuxguitar.song.models;

public enum TGAutomationType {

	/** quarters per minute */
	TEMPO("tempo", 1, 999),
	/** 0 to 127 */
	VOLUME("volume", 0, 127),
	/** 0 (left) to 127 (right) */
	PAN("pan", 0, 127);

	private final String code;
	private final double minimum;
	private final double maximum;

	private TGAutomationType(String code, double minimum, double maximum) {
		this.code = code;
		this.minimum = minimum;
		this.maximum = maximum;
	}

	public String getCode() {
		return this.code;
	}

	public double getMinimum() {
		return this.minimum;
	}

	public double getMaximum() {
		return this.maximum;
	}

	public static TGAutomationType fromCode(String code) {
		for (TGAutomationType value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
