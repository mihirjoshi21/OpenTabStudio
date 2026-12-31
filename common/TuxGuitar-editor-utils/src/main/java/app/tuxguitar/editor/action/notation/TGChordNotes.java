package app.tuxguitar.editor.action.notation;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGNoteRange;

/**
 * An accent, a staccato... applies to a whole chord, even if only one of its notes is selected.
 * Other effects (palm mute, bend, vibrato...) can be different on each string.
 */
public class TGChordNotes {

	public static List<TGNote> get(TGNoteRange noteRange) {
		List<TGNote> notes = new ArrayList<TGNote>();
		for (TGNote note : noteRange.getNotes()) {
			for (TGNote chordNote : note.getVoice().getNotes()) {
				if (!contains(notes, chordNote)) {
					notes.add(chordNote);
				}
			}
		}
		return notes;
	}

	public static boolean isChordArticulation(TGArticulation articulation) {
		return (articulation == TGArticulation.TENUTO || articulation == TGArticulation.FADE_OUT || articulation == TGArticulation.VOLUME_SWELL);
	}

	private static boolean contains(List<TGNote> notes, TGNote searched) {
		for (TGNote note : notes) {
			if (note == searched) {
				return true;
			}
		}
		return false;
	}
}
