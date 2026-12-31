package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.util.TGMusicKeyUtils;

/** A note of the numbered notation (Jianpu): 1 is the first degree of the major scale of the key signature */
public class TGNumberedNote {

	private static final int NOTES_IN_SCALE = 7;
	private static final int SHARPS_MAX = 7;
	/** octave without any dot: the one of the middle of the staff */
	private static final int REFERENCE_OCTAVE = 3;
	private static final int REFERENCE_OCTAVE_BASS = 2;

	private final int degree;
	private final int octave;
	private final int accidental;

	public TGNumberedNote(int midiNote, int keySignature, int clef, boolean altEnharmonic) {
		int noteIndex = TGMusicKeyUtils.noteIndex(midiNote, keySignature, altEnharmonic);
		int position = noteIndex + NOTES_IN_SCALE * TGMusicKeyUtils.noteOctave(midiNote, keySignature, altEnharmonic) - getTonicIndex(keySignature);
		this.degree = Math.floorMod(position, NOTES_IN_SCALE) + 1;
		this.octave = Math.floorDiv(position, NOTES_IN_SCALE) - (clef == TGMeasure.CLEF_BASS ? REFERENCE_OCTAVE_BASS : REFERENCE_OCTAVE);
		this.accidental = getAlteration(midiNote, noteIndex) - getKeyAlteration(noteIndex, keySignature);
	}

	/** from 1 to 7 */
	public int getDegree() {
		return this.degree;
	}

	/** number of dots: above the number if positive, below if negative */
	public int getOctave() {
		return this.octave;
	}

	/** in semitones, compared to the scale. Positive: sharp, negative: flat */
	public int getAccidental() {
		return this.accidental;
	}

	/** index of a natural note, from C */
	private static int getTonicIndex(int keySignature) {
		// each sharp moves the tonic one fifth higher, each flat one fourth higher
		return (keySignature <= SHARPS_MAX ? keySignature * 4 : (keySignature - SHARPS_MAX) * 3) % NOTES_IN_SCALE;
	}

	private static int getAlteration(int midiNote, int noteIndex) {
		int natural = TGMusicKeyUtils.midiNote(noteIndex, 0);
		return Math.floorMod(midiNote - natural + 6, 12) - 6;
	}

	private static int getKeyAlteration(int noteIndex, int keySignature) {
		int alteration = TGMusicKeyUtils.noteIndexAlteration(noteIndex, keySignature);
		return (alteration == TGMusicKeyUtils.SHARP ? 1 : alteration == TGMusicKeyUtils.FLAT ? -1 : 0);
	}

	/** e.g. "1=Bb" */
	public static String getKeyLabel(int keySignature) {
		int tonic = getTonicIndex(keySignature);
		int alteration = getKeyAlteration(tonic, keySignature);
		return "1=" + "CDEFGAB".charAt(tonic) + (alteration > 0 ? "#" : alteration < 0 ? "b" : "");
	}

	/** number of lines below a short note */
	public static int countUnderlines(TGDuration duration) {
		return Math.max(0, duration.getIndex() - 2);
	}

	/** number of dashes (or "0", for a rest) after a long note */
	public static int countDashes(TGDuration duration) {
		int quarters = 4 / Math.min(4, duration.getValue());
		if (quarters < 2) {
			return 0;
		}
		return (duration.isDotted() ? quarters * 3 / 2 : duration.isDoubleDotted() ? quarters * 7 / 4 : quarters) - 1;
	}

	/** dots after a note. A long note uses dashes, but the last half quarter of a double dotted half needs a dot */
	public static int countDots(TGDuration duration) {
		if (duration.getValue() >= TGDuration.QUARTER) {
			return (duration.isDotted() ? 1 : duration.isDoubleDotted() ? 2 : 0);
		}
		return (duration.getValue() == TGDuration.HALF && duration.isDoubleDotted() ? 1 : 0);
	}
}
