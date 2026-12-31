package app.tuxguitar.graphics.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;

public class TestScoreEntry {

	private static final int FIRST_LINE = 65;

	@Test
	public void valueDependsOnKeyAndClef() {
		TGMeasure measure = new SongBuilder(1).measure(1);
		assertEquals(FIRST_LINE, TGScoreEntry.getWrittenNoteValue(measure, 0, true));
		assertEquals(FIRST_LINE - 1, TGScoreEntry.getWrittenNoteValue(measure, -1, true));
		assertEquals(FIRST_LINE + 1, TGScoreEntry.getWrittenNoteValue(measure, 0, false));
		// F is sharp in G major
		measure.setKeySignature(1);
		assertEquals(FIRST_LINE + 1, TGScoreEntry.getWrittenNoteValue(measure, 0, true));
		assertEquals(FIRST_LINE, TGScoreEntry.getWrittenNoteValue(measure, 0, false));
		measure.setKeySignature(0);
		measure.setClef(TGMeasure.CLEF_BASS);
		assertEquals(45, TGScoreEntry.getWrittenNoteValue(measure, 0, true));
	}

	@Test
	public void bestString() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, -1);
		TGTrack track = builder.getSong().getTrack(0);
		TGVoice note = builder.measure(1).getBeat(0).getVoice(0);
		TGVoice rest = builder.measure(1).getBeat(1).getVoice(0);
		assertEquals(1, TGScoreEntry.findBestString(track, rest, 65).getNumber());
		assertEquals(2, TGScoreEntry.findBestString(track, note, 65).getNumber());	// first string is used
		assertNull(TGScoreEntry.findBestString(track, rest, 39));
	}

	@Test
	public void playableNotes() {
		TGTrack track = new SongBuilder(1).getSong().getTrack(0);
		assertTrue(TGScoreEntry.isPlayable(track, 40));
		assertFalse(TGScoreEntry.isPlayable(track, 39));
		assertFalse(TGScoreEntry.isPlayable(track, 64 + track.getMaxFret() + 1));
	}
}
