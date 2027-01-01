package app.tuxguitar.player.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.player.impl.sequencer.MidiEvent;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGVelocities;

public class TestPlayingTechniques {

	private static final int E4 = 64;
	private static final int FORTE = TGVelocities.FORTE;

	private SongBuilder guitar() {
		SongBuilder s = new SongBuilder(1).quarters(1, 0, 2, 3, 5);
		s.getManager().getChannel(s.getSong(), s.getSong().getTrack(0).getChannelId()).setProgram((short) 25);
		return s;
	}

	/** key, velocity and tick of each note, without the metronome */
	private List<String> notes(SongBuilder s, int flags) {
		List<String> notes = new ArrayList<String>();
		for (MidiEvent event : s.play(flags)) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEON) {
				notes.add(event.getTick() + ":" + event.getData()[1] + ":" + event.getData()[2]);
			}
		}
		return notes;
	}

	private List<String> notes(SongBuilder s) {
		return notes(s, MidiSequenceParser.ADD_GUITAR_NOISES);
	}

	private String note(int beat, int key, int velocity) {
		return SongBuilder.tick(1, beat) + ":" + key + ":" + velocity;
	}

	@Test
	public void golpeIsAddedToNotes() {
		SongBuilder s = guitar();
		s.beat(1, 2).setMark(TGBeatMark.GOLPE_FINGER, true);
		s.beat(1, 3).setMark(TGBeatMark.GOLPE_THUMB, true);
		List<String> notes = notes(s);
		assertEquals(6, notes.size());
		assertTrue(notes.contains(note(2, MidiGuitarNoise.GOLPE_FINGER, FORTE + 20)), notes.toString());
		assertTrue(notes.contains(note(2, E4 + 2, FORTE)));
		assertTrue(notes.contains(note(3, MidiGuitarNoise.GOLPE_THUMB, FORTE + 20)));
	}

	@Test
	public void deadSlapIsHeardOnARest() {
		SongBuilder s = guitar();
		s.getManager().getMeasureManager().removeNote(s.note(1, 2));
		s.beat(1, 2).setMark(TGBeatMark.DEAD_SLAP, true);
		assertTrue(notes(s).contains(note(2, MidiGuitarNoise.DEAD_SLAP, TGVelocities.DEFAULT + 20)), notes(s).toString());
	}

	@Test
	public void pickScrapeReplacesTheNote() {
		SongBuilder s = guitar();
		s.note(1, 2).getEffect().setArticulation(TGArticulation.PICK_SCRAPE_UP, true);
		assertEquals(Arrays.asList(note(1, E4, FORTE), note(2, MidiGuitarNoise.PICK_SCRAPE_UP, FORTE + 20), note(3, E4 + 3, FORTE), note(4, E4 + 5, FORTE)), notes(s));
	}

	@Test
	public void noNoiseForOtherInstrumentsAndMidiFiles() {
		SongBuilder s = guitar();
		s.beat(1, 1).setMark(TGBeatMark.DEAD_SLAP, true);
		s.note(1, 2).getEffect().setArticulation(TGArticulation.PICK_SCRAPE_UP, true);
		s.note(1, 3).getEffect().setArticulation(TGArticulation.LEFT_HAND_TAPPING, true);
		List<String> expected = Arrays.asList(note(1, E4, FORTE), note(2, E4 + 2, FORTE), note(3, E4 + 3, FORTE - 20), note(4, E4 + 5, FORTE));
		assertEquals(expected, notes(s, MidiSequenceParser.ADD_DEFAULT_CONTROLS));
		s.getManager().getChannel(s.getSong(), s.getSong().getTrack(0).getChannelId()).setProgram((short) 0);	// piano
		assertEquals(expected, notes(s));
	}

	@Test
	public void tappedNotesAreNotPicked() {
		SongBuilder s = guitar();
		s.note(1, 2).getEffect().setArticulation(TGArticulation.LEFT_HAND_TAPPING, true);
		s.note(1, 3).getEffect().setTapping(true);
		List<String> notes = notes(s);
		assertTrue(notes.contains(note(2, E4 + 2, FORTE - 20)), notes.toString());
		assertTrue(notes.contains(note(3, E4 + 3, FORTE - 20)));
		assertEquals(2, notes.stream().filter(n -> n.contains(":" + MidiGuitarNoise.TAP + ":")).count());
	}

	@Test
	public void tenutoIsStressed() {
		SongBuilder s = guitar();
		s.note(1, 2).getEffect().setArticulation(TGArticulation.TENUTO, true);
		assertTrue(notes(s).contains(note(2, E4 + 2, FORTE + 8)), notes(s).toString());
	}

	@Test
	public void rasgueadoIsSeveralStrokes() {
		SongBuilder s = guitar();
		s.beat(1, 2).setMark(TGBeatMark.RASGUEADO, true);
		List<MidiEvent> strokes = new ArrayList<MidiEvent>();
		for (MidiEvent event : s.play(MidiSequenceParser.ADD_GUITAR_NOISES)) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEON && event.getData()[1] == E4 + 2) {
				strokes.add(event);
			}
		}
		assertEquals(4, strokes.size());
		assertEquals(SongBuilder.tick(1, 2), strokes.get(0).getTick());
		assertTrue(strokes.get(3).getTick() < SongBuilder.tick(1, 3));
		for (int i = 1; i < 4; i++) {
			assertTrue(strokes.get(i).getData()[2] > strokes.get(i - 1).getData()[2]);
		}
		assertEquals(FORTE, strokes.get(3).getData()[2]);
	}

	@Test
	public void wahMovesTheFilterAndIsRemoved() {
		SongBuilder s = guitar();
		s.beat(1, 2).setMark(TGBeatMark.WAH_OPEN, true);
		List<Integer> values = values(s);
		assertTrue(values.get(0) < 64);
		List<Integer> moves = values.subList(0, values.size() - 1);
		List<Integer> sorted = new ArrayList<Integer>(moves);
		Collections.sort(sorted);
		assertEquals(sorted, moves);		// opens
		assertEquals(64, values.get(values.size() - 1));
		s.beat(1, 2).setMark(TGBeatMark.WAH_CLOSED, true);
		values = values(s);
		assertTrue(values.get(0) > values.get(values.size() - 2));	// closes
		assertEquals(64, values.get(values.size() - 1));
		// also at the end of a measure
		s.beat(1, 2).setMark(TGBeatMark.WAH_CLOSED, false);
		assertTrue(values(s).isEmpty());
		s.beat(1, 4).setMark(TGBeatMark.WAH_CLOSED, true);
		values = values(s);
		assertEquals(64, values.get(values.size() - 1));
		assertFalse(values.size() < 3);
	}

	private List<Integer> values(SongBuilder s) {
		List<Integer> values = new ArrayList<Integer>();
		for (String change : s.controlChanges(MidiControllers.FILTER_FREQUENCY, MidiSequenceParser.ADD_GUITAR_NOISES)) {
			values.add(Integer.valueOf(change.split(":")[1]));
		}
		return values;
	}
}
