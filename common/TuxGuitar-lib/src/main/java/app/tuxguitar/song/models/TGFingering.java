package app.tuxguitar.song.models;

/**
 * Fingers of both hands. "code" is used in files and action names, "label" is what is displayed.
 */
public enum TGFingering {

	LEFT_THUMB("left-thumb", "T", true),
	LEFT_INDEX("left-1", "1", true),
	LEFT_MIDDLE("left-2", "2", true),
	LEFT_RING("left-3", "3", true),
	LEFT_LITTLE("left-4", "4", true),
	RIGHT_THUMB("right-p", "p", false),
	RIGHT_INDEX("right-i", "i", false),
	RIGHT_MIDDLE("right-m", "m", false),
	RIGHT_RING("right-a", "a", false),
	RIGHT_LITTLE("right-c", "c", false);

	private final String code;
	private final String label;
	private final boolean leftHand;

	private TGFingering(String code, String label, boolean leftHand) {
		this.code = code;
		this.label = label;
		this.leftHand = leftHand;
	}

	public String getCode() {
		return this.code;
	}

	public String getLabel() {
		return this.label;
	}

	public boolean isLeftHand() {
		return this.leftHand;
	}

	public static TGFingering fromCode(String code) {
		for (TGFingering value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
