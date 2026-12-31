package app.tuxguitar.song.models;

/**
 * Navigation signs and jumps attached to a measure header.
 * Signs are read at the beginning of the measure, jumps are executed at the end of the measure.
 * "code" is used in files and action names: never change an existing one.
 */
public enum TGDirection {

	SEGNO("segno", true),
	SEGNO_SEGNO("segno-segno", true),
	CODA("coda", true),
	DOUBLE_CODA("double-coda", true),
	FINE("fine", false),
	TO_CODA("to-coda", false),
	TO_DOUBLE_CODA("to-double-coda", false),
	DA_CAPO("da-capo", null, false, null),
	DA_CAPO_AL_FINE("da-capo-al-fine", null, true, null),
	DA_CAPO_AL_CODA("da-capo-al-coda", null, false, CODA),
	DA_CAPO_AL_DOUBLE_CODA("da-capo-al-double-coda", null, false, DOUBLE_CODA),
	DAL_SEGNO("dal-segno", SEGNO, false, null),
	DAL_SEGNO_AL_FINE("dal-segno-al-fine", SEGNO, true, null),
	DAL_SEGNO_AL_CODA("dal-segno-al-coda", SEGNO, false, CODA),
	DAL_SEGNO_AL_DOUBLE_CODA("dal-segno-al-double-coda", SEGNO, false, DOUBLE_CODA),
	DAL_SEGNO_SEGNO("dal-segno-segno", SEGNO_SEGNO, false, null),
	DAL_SEGNO_SEGNO_AL_FINE("dal-segno-segno-al-fine", SEGNO_SEGNO, true, null),
	DAL_SEGNO_SEGNO_AL_CODA("dal-segno-segno-al-coda", SEGNO_SEGNO, false, CODA),
	DAL_SEGNO_SEGNO_AL_DOUBLE_CODA("dal-segno-segno-al-double-coda", SEGNO_SEGNO, false, DOUBLE_CODA);

	private final String code;
	private final boolean sign;
	private final boolean jump;
	private final TGDirection target;	// null: beginning of the song
	private final boolean alFine;
	private final TGDirection coda;

	private TGDirection(String code, boolean sign) {
		this.code = code;
		this.sign = sign;
		this.jump = false;
		this.target = null;
		this.alFine = false;
		this.coda = null;
	}

	private TGDirection(String code, TGDirection target, boolean alFine, TGDirection coda) {
		this.code = code;
		this.sign = false;
		this.jump = true;
		this.target = target;
		this.alFine = alFine;
		this.coda = coda;
	}

	public String getCode() {
		return this.code;
	}

	/** true for a target sign, displayed at the beginning of the measure */
	public boolean isSign() {
		return this.sign;
	}

	/** true for "Da Capo" and "Dal Segno" families */
	public boolean isJump() {
		return this.jump;
	}

	public TGDirection getTarget() {
		return this.target;
	}

	public boolean isAlFine() {
		return this.alFine;
	}

	public TGDirection getCoda() {
		return this.coda;
	}

	/** a measure can only hold one sign, one jump, and one of fine / to coda / to double coda */
	public boolean excludes(TGDirection other) {
		return (this != other && this.sign == other.sign && this.jump == other.jump);
	}

	public static TGDirection fromCode(String code) {
		for (TGDirection value : values()) {
			if (value.code.equals(code)) return value;
		}
		return null;
	}
}
