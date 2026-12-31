package app.tuxguitar.io.gpx;

import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGFingering;

/** names of symbols in GPIF documents */
public class GPXSymbols {

	/** automation of a track, second value is one of the next ones */
	public static final String PEDAL = "SustainPedal";
	public static final int PEDAL_DOWN = 1;
	public static final int PEDAL_UP = 3;

	public static final int ACCENT_STACCATO = 1;
	public static final int ACCENT_HEAVY = 4;
	public static final int ACCENT_NORMAL = 8;
	public static final int ACCENT_TENUTO = 16;

	/** slide to next note: first one is played again, second one is not */
	public static final int SLIDE_SHIFT = 1;
	public static final int SLIDE_LEGATO = 2;
	public static final int SLIDE_TO_NEXT_FLAGS = (SLIDE_SHIFT | SLIDE_LEGATO);

	private static final String FINGERS = "PIMAC";

	private GPXSymbols() {
		super();
	}

	public static String getName(TGDirection direction) {
		switch (direction) {
			case SEGNO: return "Segno";
			case SEGNO_SEGNO: return "SegnoSegno";
			case CODA: return "Coda";
			case DOUBLE_CODA: return "DoubleCoda";
			case FINE: return "Fine";
			case TO_CODA: return "DaCoda";
			case TO_DOUBLE_CODA: return "DaDoubleCoda";
			default:
				String name = (direction.getTarget() == null ? "DaCapo" : "Da" + getName(direction.getTarget()));
				if (direction.isAlFine()) return name + "AlFine";
				return (direction.getCoda() == null ? name : name + "Al" + getName(direction.getCoda()));
		}
	}

	/** "Fine" is a target, although nothing jumps to it */
	public static boolean isTarget(TGDirection direction) {
		return (direction.isSign() || direction == TGDirection.FINE);
	}

	public static TGDirection getDirection(String name) {
		for (TGDirection direction : TGDirection.values()) {
			if (getName(direction).equals(name)) return direction;
		}
		return null;
	}

	public static String getName(TGFingering finger) {
		int index = finger.ordinal() - (finger.isLeftHand() ? TGFingering.LEFT_THUMB : TGFingering.RIGHT_THUMB).ordinal();
		return FINGERS.substring(index, index + 1);
	}

	public static TGFingering getFinger(boolean leftHand, String name) {
		for (TGFingering finger : TGFingering.values()) {
			if (finger.isLeftHand() == leftHand && getName(finger).equals(name)) return finger;
		}
		return null;
	}

	/** 0 if this is not a kind of slide */
	public static int getSlideFlag(TGArticulation articulation) {
		switch (articulation) {
			case LEGATO_SLIDE: return SLIDE_LEGATO;
			case SLIDE_OUT_DOWN: return 4;
			case SLIDE_OUT_UP: return 8;
			case SLIDE_IN_BELOW: return 16;
			case SLIDE_IN_ABOVE: return 32;
			case PICK_SCRAPE_DOWN: return 64;
			case PICK_SCRAPE_UP: return 128;
			default: return 0;
		}
	}

	/** null if this is not an ornament */
	public static String getOrnamentName(TGArticulation articulation) {
		switch (articulation) {
			case UPPER_MORDENT: return "UpperMordent";
			case LOWER_MORDENT: return "LowerMordent";
			case TURN: return "Turn";
			case INVERTED_TURN: return "InvertedTurn";
			default: return null;
		}
	}

	public static TGArticulation getOrnament(String name) {
		for (TGArticulation articulation : TGArticulation.values()) {
			if (name != null && name.equals(getOrnamentName(articulation))) return articulation;
		}
		return null;
	}

	public static String getAutomationName(TGAutomationType type) {
		return (type == TGAutomationType.VOLUME ? "DSPParam_12" : type == TGAutomationType.PAN ? "DSPParam_11" : "Tempo");
	}
}
