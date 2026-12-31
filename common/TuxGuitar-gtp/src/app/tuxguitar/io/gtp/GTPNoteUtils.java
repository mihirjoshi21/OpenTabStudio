package app.tuxguitar.io.gtp;

import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;

/** Fingers and slides: same meaning in .gp4 and .gp5 files, but slides are not encoded the same way */
public class GTPNoteUtils {

	private static final TGFingering[] LEFT_HAND = {TGFingering.LEFT_THUMB, TGFingering.LEFT_INDEX, TGFingering.LEFT_MIDDLE, TGFingering.LEFT_RING, TGFingering.LEFT_LITTLE};
	private static final TGFingering[] RIGHT_HAND = {TGFingering.RIGHT_THUMB, TGFingering.RIGHT_INDEX, TGFingering.RIGHT_MIDDLE, TGFingering.RIGHT_RING, TGFingering.RIGHT_LITTLE};

	// index: bit number in .gp5 files. Two first ones: slide to next note, played again or not
	private static final TGArticulation[] GP5_SLIDES = {null, TGArticulation.LEGATO_SLIDE, TGArticulation.SLIDE_OUT_DOWN, TGArticulation.SLIDE_OUT_UP, TGArticulation.SLIDE_IN_BELOW, TGArticulation.SLIDE_IN_ABOVE};

	public static boolean hasFingering(TGNote note) {
		return (note.getFinger(true) != null || note.getFinger(false) != null);
	}

	/** @param value -1 if there is no finger */
	public static void setFinger(TGNote note, boolean leftHand, int value) {
		TGFingering[] fingers = (leftHand ? LEFT_HAND : RIGHT_HAND);
		note.setFinger(leftHand, (value >= 0 && value < fingers.length ? fingers[value] : null));
	}

	public static byte getFinger(TGNote note, boolean leftHand) {
		TGFingering[] fingers = (leftHand ? LEFT_HAND : RIGHT_HAND);
		for (int i = 0; i < fingers.length; i++) {
			if (fingers[i] == note.getFinger(leftHand)) {
				return (byte) i;
			}
		}
		return -1;
	}

	public static boolean hasSlide(TGNoteEffect effect) {
		return (getGP5Slide(effect) != 0);
	}

	public static int getGP5Slide(TGNoteEffect effect) {
		int value = (effect.isSlide() && !effect.hasArticulation(TGArticulation.LEGATO_SLIDE) ? 1 : 0);
		for (int i = 1; i < GP5_SLIDES.length; i++) {
			if (effect.hasArticulation(GP5_SLIDES[i])) {
				value |= (1 << i);
			}
		}
		return value;
	}

	public static void setGP5Slide(TGNoteEffect effect, int value) {
		if ((value & 1) != 0) {
			effect.setSlide(true);
		}
		for (int i = 1; i < GP5_SLIDES.length; i++) {
			if ((value & (1 << i)) != 0) {
				effect.setArticulation(GP5_SLIDES[i], true);
			}
		}
	}

	/** only one kind of slide in this format, the one to next note comes first */
	public static byte getGP4Slide(TGNoteEffect effect) {
		if (effect.hasArticulation(TGArticulation.LEGATO_SLIDE)) return 2;
		if (effect.isSlide()) return 1;
		if (effect.hasArticulation(TGArticulation.SLIDE_OUT_DOWN)) return 3;
		if (effect.hasArticulation(TGArticulation.SLIDE_OUT_UP)) return 4;
		if (effect.hasArticulation(TGArticulation.SLIDE_IN_BELOW)) return -1;
		if (effect.hasArticulation(TGArticulation.SLIDE_IN_ABOVE)) return -2;
		return 0;
	}

	public static void setGP4Slide(TGNoteEffect effect, int value) {
		switch (value) {
			case 1: effect.setSlide(true); break;
			case 2: effect.setArticulation(TGArticulation.LEGATO_SLIDE, true); break;
			case 3: effect.setArticulation(TGArticulation.SLIDE_OUT_DOWN, true); break;
			case 4: effect.setArticulation(TGArticulation.SLIDE_OUT_UP, true); break;
			case -1: effect.setArticulation(TGArticulation.SLIDE_IN_BELOW, true); break;
			case -2: effect.setArticulation(TGArticulation.SLIDE_IN_ABOVE, true); break;
		}
	}
}
