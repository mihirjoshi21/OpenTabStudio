// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.util.TGMusicKeyUtils;

public class TGNotation {

	// TODO: move these clef-specific attributes in a dedicated class representing Clef object
	private static final int SCORE_CLEF_OFFSETS[] = new int[]{30, 18, 22, 24};

	private static final int MIDDLE_LINE = 3;

	public static int computePosition(TGLayout layout, TGNoteImpl note) {
		if (note.getVoice().getBeat().hasMark(TGBeatMark.SLASH)) {
			return MIDDLE_LINE;
		}
		int noteValue = layout.getScoreNoteValue(note);

		if (note.getMeasureImpl().getTrack().isPercussion()) {
			return layout.getDrumMap().getPosition(noteValue);
		}
		// clef may be higher or lower than usual, notes follow it
		int clefPosition = SCORE_CLEF_OFFSETS[note.getMeasureImpl().getClef() - 1] - note.getMeasureImpl().getClefShift();
		int keySignature = note.getMeasureImpl().getKeySignature();
		int noteIndex = TGMusicKeyUtils.noteIndex(noteValue, keySignature, note.isAltEnharmonic());
		int noteOctave = TGMusicKeyUtils.noteOctave(noteValue, keySignature, note.isAltEnharmonic());
		// "8va": note is written one octave below played pitch
		return (clefPosition - noteIndex - 7*(noteOctave - note.getVoice().getBeat().getOttava()));
	}
}
