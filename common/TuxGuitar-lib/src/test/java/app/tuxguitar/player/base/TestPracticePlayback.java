package app.tuxguitar.player.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.player.impl.sequencer.MidiEvent;
import app.tuxguitar.player.impl.sequencer.MidiSequenceHandlerImpl;
import app.tuxguitar.player.impl.sequencer.MidiSequencerImpl;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.util.TGContext;

/** selection, metronome, count in, grace notes */
public class TestPracticePlayback {

	private static final long Q = SongBuilder.QUARTER;
	private static final int E4 = 64;
	private static final int METRONOME = 50;

	private static List<MidiEvent> play(SongBuilder s, int flags, Consumer<MidiSequenceParser> settings) {
		final List<MidiEvent> events = new ArrayList<MidiEvent>();
		MidiSequencerImpl sequencer = new MidiSequencerImpl(new TGContext()) {
			@Override
			public void addEvent(MidiEvent event) {
				events.add(event);
			}
		};
		MidiSequenceParser parser = new MidiSequenceParser(s.getSong(), s.getManager(), flags);
		parser.setMetronomeChannelId(METRONOME);
		settings.accept(parser);
		parser.parse(new MidiSequenceHandlerImpl(sequencer, s.getSong().countTracks() + 2));
		return events;
	}

	/** tick (in quarters) : pitch */
	private static List<String> notes(List<MidiEvent> events, int type, boolean metronome) {
		List<String> notes = new ArrayList<String>();
		for (MidiEvent event : events) {
			if (event.getType() == type && (event.getData()[0] == METRONOME) == metronome) {
				notes.add((event.getTick() / (double) Q) + ":" + (event.getData()[1] - (metronome ? 0 : E4)));
			}
		}
		return notes;
	}

	private static SongBuilder song() {
		return new SongBuilder(3).quarters(1, 1, 2, 3, 4).quarters(2, 5, 6, 7, 8).quarters(3, 9, 10, 11, 12);
	}

	@Test
	public void onlySelectedNotes() {
		List<MidiEvent> events = play(song(), MidiSequenceParser.DEFAULT_PLAY_FLAGS, parser -> {
			parser.setSHeader(1);
			parser.setEHeader(2);
			parser.setRange(3 * Q, 7 * Q);
		});
		assertEquals(Arrays.asList("3.0:3", "4.0:4", "5.0:5", "6.0:6"), notes(events, MidiEvent.MIDI_EVENT_NOTEON, false));
		assertEquals(Arrays.asList("3.0:37", "4.0:37", "5.0:37", "6.0:37"), notes(events, MidiEvent.MIDI_EVENT_NOTEON, true));
		assertEquals(7 * Q, events.stream().mapToLong(MidiEvent::getTick).max().getAsLong());
	}

	@Test
	public void selectionInsideOneMeasureEndingWithRest() {
		SongBuilder s = new SongBuilder(1).quarters(1, 1, 2, -1, 4);
		List<MidiEvent> events = play(s, MidiSequenceParser.DEFAULT_PLAY_FLAGS, parser -> {
			parser.setMetronomeChannelId(-1);
			parser.setSHeader(1);
			parser.setEHeader(1);
			parser.setRange(2 * Q, 4 * Q);
		});
		assertEquals(Arrays.asList("2.0:2"), notes(events, MidiEvent.MIDI_EVENT_NOTEON, false));
		assertEquals(4 * Q, events.stream().mapToLong(MidiEvent::getTick).max().getAsLong(), "the rest is part of the loop");
	}

	@Test
	public void notesDoNotLastAfterSelection() {
		SongBuilder s = song();
		s.beat(1, 1).getVoice(0).getDuration().setValue(1);
		List<MidiEvent> events = play(s, MidiSequenceParser.DEFAULT_PLAY_FLAGS, parser -> {
			parser.setSHeader(1);
			parser.setEHeader(1);
			parser.setRange(Q, 2 * Q);
		});
		assertEquals(Arrays.asList("2.0:1"), notes(events, MidiEvent.MIDI_EVENT_NOTEOFF, false));
	}

	@Test
	public void metronomeVolume() {
		List<MidiEvent> events = play(song(), MidiSequenceParser.DEFAULT_PLAY_FLAGS, parser -> parser.setMetronomeVelocity(33));
		assertEquals(12, events.stream().filter(e -> e.getType() == MidiEvent.MIDI_EVENT_NOTEON && e.getData()[0] == METRONOME && e.getData()[2] == 33).count());
	}

	@Test
	public void countIn() {
		SongBuilder s = song();
		s.getSong().getMeasureHeader(0).getTempo().setQuarterValue(100);
		List<MidiEvent> events = play(s, 0, parser -> parser.setCountIn(true));
		assertEquals(Arrays.asList("1.0:37", "2.0:37", "3.0:37", "4.0:37"), notes(events, MidiEvent.MIDI_EVENT_NOTEON, true));
		assertEquals("5.0:1", notes(events, MidiEvent.MIDI_EVENT_NOTEON, false).get(0));
		assertEquals("16.0:12", notes(events, MidiEvent.MIDI_EVENT_NOTEON, false).get(11));
		MidiEvent tempo = events.stream().filter(e -> e.getType() == MidiEvent.MIDI_SYSTEM_EVENT).findFirst().get();
		assertEquals(Q, tempo.getTick());
	}

	private static List<MidiEvent> grace(int transition, int fret) {
		SongBuilder s = song();
		TGNote note = s.note(2, 1);
		TGEffectGrace grace = s.getManager().getFactory().newEffectGrace();
		grace.setFret(fret);
		grace.setTransition(transition);
		grace.setDuration(TGEffectGrace.DURATION_SIXTEENTH);
		note.getEffect().setGrace(grace);
		return play(s, MidiSequenceParser.DEFAULT_PLAY_FLAGS, parser -> {});
	}

	private static List<Integer> bends(List<MidiEvent> events, long from, long to) {
		List<Integer> bends = new ArrayList<Integer>();
		for (MidiEvent event : events) {
			if (event.getType() == MidiEvent.MIDI_EVENT_PITCH_BEND && event.getTick() > from && event.getTick() < to) {
				bends.add((int) event.getData()[1]);
			}
		}
		return bends;
	}

	@Test
	public void graceTransitions() {
		long main = 5 * Q;
		assertTrue(bends(grace(TGEffectGrace.TRANSITION_NONE, 3), 4 * Q, main).isEmpty());
		// main note is 2 semitones higher: 11 units, one step for each fret
		assertEquals(Arrays.asList(70, 75), bends(grace(TGEffectGrace.TRANSITION_SLIDE, 3), 4 * Q, main));
		List<Integer> bend = bends(grace(TGEffectGrace.TRANSITION_BEND, 7), 4 * Q, main);
		assertEquals(6, bend.size());
		assertEquals(53, bend.get(5));
		// pitch is normal when main note starts
		assertEquals(Arrays.asList(64), bends(grace(TGEffectGrace.TRANSITION_SLIDE, 3), main - 1, main + 1));
	}

	@Test
	public void hammeredNoteIsSofter() {
		for (int transition : new int[] {TGEffectGrace.TRANSITION_NONE, TGEffectGrace.TRANSITION_HAMMER}) {
			int velocity = grace(transition, 3).stream().filter(e -> e.getType() == MidiEvent.MIDI_EVENT_NOTEON && e.getTick() == 5 * Q && e.getData()[0] != METRONOME).findFirst().get().getData()[2];
			assertEquals(transition == TGEffectGrace.TRANSITION_HAMMER ? TGVelocities.DEFAULT - TGVelocities.VELOCITY_INCREMENT : TGVelocities.DEFAULT, velocity);
		}
	}
}
