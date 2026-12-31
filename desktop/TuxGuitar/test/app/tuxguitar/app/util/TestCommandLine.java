package app.tuxguitar.app.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

public class TestCommandLine {

	private final TGSongManager manager = new TGSongManager();

	private TGSong song() {
		TGSong song = this.manager.newSong();
		TGBeat beat = this.manager.getFactory().newBeat();
		beat.setPreciseStart(song.getTrack(0).getMeasure(0).getPreciseStart());
		beat.setStart(song.getTrack(0).getMeasure(0).getStart());
		TGNote note = this.manager.getFactory().newNote();
		note.setString(6);
		note.setValue(5);
		beat.getVoice(0).addNote(note);
		song.getTrack(0).getMeasure(0).addBeat(beat);
		return song;
	}

	private TGNote note(TGSong song) {
		return song.getTrack(0).getMeasure(0).getBeat(0).getVoice(0).getNote(0);
	}

	private TGSong modify(String... arguments) {
		TGCommandLine commandLine = new TGCommandLine(new TGContext(), System.out, System.err);
		commandLine.parse(arguments);
		TGSong song = song();
		commandLine.modify(song, this.manager);
		return song;
	}

	@Test
	public void windowIsNotOpenedOnlyIfRequested() {
		assertFalse(TGCommandLine.isRequested(new String[] {"song.gp5"}));
		assertFalse(TGCommandLine.isRequested(new String[] {}));
		assertTrue(TGCommandLine.isRequested(new String[] {"song.gp5", "-o", "song.pdf"}));
		assertTrue(TGCommandLine.isRequested(new String[] {"--list-formats"}));
	}

	@Test
	public void tuning() {
		assertArrayEquals(new int[] {40, 45, 50, 55, 59, 64}, TGCommandLine.parseTuning("E2,A2,D3,G3,B3,E4"));
		assertArrayEquals(new int[] {39, 54, 71}, TGCommandLine.parseTuning("Eb2 F#3 b4"));
		assertThrows(IllegalArgumentException.class, () -> TGCommandLine.parseTuning("H2"));
		assertThrows(IllegalArgumentException.class, () -> TGCommandLine.parseTuning("E"));

		// sound is kept
		TGSong song = modify("a.tg", "-o", "b.tg", "--tuning", "D2,A2,D3,G3,B3,E4");
		assertEquals(38, song.getTrack(0).getString(6).getValue());
		assertEquals(64, song.getTrack(0).getString(1).getValue());
		assertEquals(7, note(song).getValue());
		assertEquals(5, note(modify("a.tg", "-o", "b.tg", "--tuning", "D2,A2,D3,G3,B3,E4", "--keep-frets")).getValue());
		assertThrows(IllegalArgumentException.class, () -> modify("a.tg", "-o", "b.tg", "--tuning", "E1,A1,D2,G2"));
	}

	@Test
	public void transposeAndTempo() {
		assertEquals(7, note(modify("a.tg", "-o", "b.tg", "--transpose", "+2")).getValue());
		TGSong song = modify("a.tg", "-o", "b.tg", "--transpose", "-1", "--tempo", "50");
		assertEquals(4, note(song).getValue());
		assertEquals(60, song.getMeasureHeader(0).getTempo().getQuarterValue());
		assertThrows(IllegalArgumentException.class, () -> modify("a.tg", "-o", "b.tg", "--track", "2"));
	}

	@Test
	public void invalidArguments() {
		for (String[] arguments : new String[][] {{"-o", "b.tg"}, {"a.tg", "-o"}, {"a.tg", "-o", "b.tg", "--tempo", "0"}, {"a.tg", "-o", "b.tg", "--transpose", "x"}, {"a.tg", "c.tg", "-o", "b.tg"}, {"a.tg", "--other"}}) {
			assertThrows(IllegalArgumentException.class, () -> new TGCommandLine(new TGContext(), System.out, System.err).parse(arguments));
		}
	}
}
