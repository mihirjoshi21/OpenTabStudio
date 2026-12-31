package app.tuxguitar.player.base;

import app.tuxguitar.player.impl.sequencer.MidiEvent;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGVelocities;

public class TestNotationPlayback {

	private static final int E4 = 64;

	/** played measure numbers. Also checks that each played measure directly follows the previous one in time */
	private List<Integer> order(TGSong song, int from, int to) {
		List<Integer> played = new ArrayList<Integer>();
		MidiRepeatController controller = new MidiRepeatController(song, from, to);
		long expectedStart = -1;
		while (!controller.finished()) {
			int index = controller.getIndex();
			long start = song.getMeasureHeader(index).getStart() + controller.getRepeatMove();
			controller.process();
			if (controller.shouldPlay()) {
				if (expectedStart >= 0) assertEquals(expectedStart, start, "gap or overlap before measure " + (index + 1));
				expectedStart = start + song.getMeasureHeader(index).getLength();
				played.add(index + 1);
				assertTrue(played.size() < 100, "infinite loop");
			}
		}
		return played;
	}

	private List<Integer> order(TGSong song) {
		return order(song, -1, -1);
	}

	@Test
	public void testDaCapoAlFine() {
		TGSong song = new SongBuilder(4).getSong();
		song.getMeasureHeader(1).setDirection(TGDirection.FINE, true);
		song.getMeasureHeader(3).setDirection(TGDirection.DA_CAPO_AL_FINE, true);
		assertEquals(Arrays.asList(1, 2, 3, 4, 1, 2), order(song));
	}

	@Test
	public void testDaCapoPlaysOnlyTwice() {
		TGSong song = new SongBuilder(3).getSong();
		song.getMeasureHeader(1).setDirection(TGDirection.DA_CAPO, true);
		assertEquals(Arrays.asList(1, 2, 1, 2, 3), order(song));
	}

	@Test
	public void testDalSegnoAlCoda() {
		TGSong song = new SongBuilder(6).getSong();
		song.getMeasureHeader(1).setDirection(TGDirection.SEGNO, true);
		song.getMeasureHeader(2).setDirection(TGDirection.TO_CODA, true);
		song.getMeasureHeader(4).setDirection(TGDirection.DAL_SEGNO_AL_CODA, true);
		song.getMeasureHeader(5).setDirection(TGDirection.CODA, true);
		assertEquals(Arrays.asList(1, 2, 3, 4, 5, 2, 3, 6), order(song));
	}

	@Test
	public void testDoubleSegnoAndDoubleCoda() {
		TGSong song = new SongBuilder(6).getSong();
		song.getMeasureHeader(1).setDirection(TGDirection.SEGNO_SEGNO, true);
		song.getMeasureHeader(1).setDirection(TGDirection.TO_DOUBLE_CODA, true);
		song.getMeasureHeader(3).setDirection(TGDirection.DAL_SEGNO_SEGNO_AL_DOUBLE_CODA, true);
		song.getMeasureHeader(4).setDirection(TGDirection.DOUBLE_CODA, true);
		assertEquals(Arrays.asList(1, 2, 3, 4, 2, 5, 6), order(song));
	}

	@Test
	public void testRepeatsAreNotPlayedAgainAfterJump() {
		// |: 1 [1. 2 :| [2. 3 | 4 D.C. al Fine, fine in measure 3
		TGSong song = new SongBuilder(4).getSong();
		song.getMeasureHeader(0).setRepeatOpen(true);
		song.getMeasureHeader(1).setRepeatAlternative(1);
		song.getMeasureHeader(1).setRepeatClose(1);
		song.getMeasureHeader(2).setRepeatAlternative(2);
		song.getMeasureHeader(2).setDirection(TGDirection.FINE, true);
		song.getMeasureHeader(3).setDirection(TGDirection.DA_CAPO_AL_FINE, true);
		assertEquals(Arrays.asList(1, 2, 1, 3, 4, 1, 3), order(song));
	}

	@Test
	public void testJumpOnRepeatedMeasureWaitsForLastRepeat() {
		TGSong song = new SongBuilder(3).getSong();
		song.getMeasureHeader(1).setRepeatOpen(true);
		song.getMeasureHeader(1).setRepeatClose(1);
		song.getMeasureHeader(1).setDirection(TGDirection.DA_CAPO, true);
		assertEquals(Arrays.asList(1, 2, 2, 1, 2, 3), order(song));
	}

	@Test
	public void testMissingTargetIsIgnored() {
		TGSong song = new SongBuilder(3).getSong();
		song.getMeasureHeader(1).setDirection(TGDirection.DAL_SEGNO, true);
		assertEquals(Arrays.asList(1, 2, 3), order(song));
	}

	@Test
	public void testDirectionsIgnoredInLoop() {
		TGSong song = new SongBuilder(4).getSong();
		song.getMeasureHeader(2).setDirection(TGDirection.DA_CAPO, true);
		assertEquals(Arrays.asList(2, 3, 4), order(song, 2, 4));
	}

	@Test
	public void testCapo() {
		SongBuilder s = new SongBuilder(1).quarters(1, 0, 2, 3, 5);
		s.getSong().getTrack(0).setCapo(3);
		assertEquals(Arrays.asList(E4 + 3, E4 + 5, E4 + 6, E4 + 8), s.playedPitches());
	}

	@Test
	public void testMordentsAndTurnsFollowKeySignature() {
		SongBuilder s = new SongBuilder(1).quarters(1, 0);
		s.note(1, 1).getEffect().setArticulation(TGArticulation.UPPER_MORDENT, true);
		assertEquals(Arrays.asList(E4, E4 + 1, E4), s.playedPitches());		// C major: E F E
		s.measure(1).setKeySignature(1);
		assertEquals(Arrays.asList(E4, E4 + 2, E4), s.playedPitches());		// G major: E F# E
		s.note(1, 1).getEffect().setArticulation(TGArticulation.TURN, true);
		assertEquals(Arrays.asList(E4 + 2, E4, E4 - 2, E4), s.playedPitches());	// F# E D E
		s.measure(1).setKeySignature(9);
		s.note(1, 1).getEffect().setArticulation(TGArticulation.LOWER_MORDENT, true);
		assertEquals(Arrays.asList(E4, E4 - 1, E4), s.playedPitches());		// Bb major: E Eb E
	}

	@Test
	public void testCrescendoWithTarget() {
		SongBuilder s = new SongBuilder(2).quarters(1, 0, 0, 0, 0).quarters(2, 0, 0, 0, 0);
		for (int b = 1; b <= 4; b++) {
			s.note(1, b).setVelocity(TGVelocities.PIANO);
			s.beat(1, b).addSpan(TGSpan.CRESCENDO, b == 1);
			s.note(2, b).setVelocity(TGVelocities.FORTE_FORTISSIMO);
		}
		int step = (TGVelocities.FORTE_FORTISSIMO - TGVelocities.PIANO) / 4;
		assertEquals(Arrays.asList(TGVelocities.PIANO, TGVelocities.PIANO + step, TGVelocities.PIANO + 2 * step, TGVelocities.PIANO + 3 * step,
				127, 127, 127, 127), s.playedVelocities());
	}

	@Test
	public void testDecrescendoWithoutTargetAcrossMeasures() {
		SongBuilder s = new SongBuilder(2).quarters(1, 0, 0, 0, 0).quarters(2, 0, 0, 0, 0);
		s.beat(1, 4).addSpan(TGSpan.DECRESCENDO, true);
		s.beat(2, 1).addSpan(TGSpan.DECRESCENDO, false);
		// 2 steps in 2 beats, then back to written dynamic
		int f = TGVelocities.FORTE;
		assertEquals(Arrays.asList(f, f, f, f, f - 16, f, f, f), s.playedVelocities());
	}

	@Test
	public void testSustainPedal() {
		SongBuilder s = new SongBuilder(1).quarters(1, 0, 0, 0, 0);
		s.beat(1, 1).addSpan(TGSpan.SUSTAIN_PEDAL, true);
		s.beat(1, 2).addSpan(TGSpan.SUSTAIN_PEDAL, true);	// pressed again
		s.beat(1, 3).addSpan(TGSpan.SUSTAIN_PEDAL, false);
		assertEquals(Arrays.asList(
				(SongBuilder.tick(1, 1) + 10) + ":127",
				SongBuilder.tick(1, 2) + ":0", (SongBuilder.tick(1, 2) + 10) + ":127",
				SongBuilder.tick(1, 4) + ":0"), s.controlChanges(MidiControllers.SUSTAIN, MidiSequenceParser.DEFAULT_PLAY_FLAGS));
		assertTrue(s.controlChanges(MidiControllers.SUSTAIN, MidiSequenceParser.NO_CONTROL_CHANGE_PROGRAM_CHANGE).isEmpty());
	}

	@Test
	public void testPedalReleasedAtTheEnd() {
		SongBuilder s = new SongBuilder(1).quarters(1, 0, 0, 0, 0);
		s.beat(1, 4).addSpan(TGSpan.SUSTAIN_PEDAL, true);
		assertEquals(Arrays.asList((SongBuilder.tick(1, 4) + 10) + ":127", SongBuilder.tick(2, 1) + ":0"),
				s.controlChanges(MidiControllers.SUSTAIN, MidiSequenceParser.DEFAULT_PLAY_FLAGS));
	}

	@Test
	public void testFadeOutAndSwell() {
		SongBuilder s = new SongBuilder(1).quarters(1, 0, 0, 0, 0);
		s.note(1, 1).getEffect().setArticulation(TGArticulation.FADE_OUT, true);
		List<String> events = s.controlChanges(MidiControllers.EXPRESSION, MidiSequenceParser.DEFAULT_PLAY_FLAGS);
		assertEquals(SongBuilder.tick(1, 1) + ":127", events.get(0));
		assertTrue(events.get(events.size() - 2).endsWith(":4"), events.toString());
		assertEquals(SongBuilder.tick(1, 2) + ":127", events.get(events.size() - 1));

		s.note(1, 1).getEffect().setArticulation(TGArticulation.VOLUME_SWELL, true);
		events = s.controlChanges(MidiControllers.EXPRESSION, MidiSequenceParser.DEFAULT_PLAY_FLAGS);
		assertEquals(SongBuilder.tick(1, 1) + ":0", events.get(0));
		assertEquals(SongBuilder.tick(1, 2) + ":127", events.get(events.size() - 1));
	}

	private static List<Integer> bends(SongBuilder builder, long from, long to) {
		List<Integer> bends = new ArrayList<Integer>();
		for (MidiEvent event : builder.play()) {
			if (event.getType() == MidiEvent.MIDI_EVENT_PITCH_BEND && event.getTick() >= from && event.getTick() < to) {
				bends.add((int) event.getData()[1]);
			}
		}
		return bends;
	}

	@Test
	public void slideIn() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 5, 5, 5, 5);
		builder.note(1, 2).getEffect().setArticulation(TGArticulation.SLIDE_IN_BELOW, true);
		List<Integer> bends = bends(builder, SongBuilder.tick(1, 2), SongBuilder.tick(1, 3));
		assertTrue(bends.get(0) < 64);
		assertEquals(64, bends.get(bends.size() - 1));
		builder.note(1, 2).getEffect().setArticulation(TGArticulation.SLIDE_IN_ABOVE, true);
		assertTrue(bends(builder, SongBuilder.tick(1, 2), SongBuilder.tick(1, 3)).get(0) > 64);
	}

	@Test
	public void slideOut() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 5, 5, 5, 5);
		builder.note(1, 2).getEffect().setArticulation(TGArticulation.SLIDE_OUT_UP, true);
		List<Integer> bends = bends(builder, SongBuilder.tick(1, 2), SongBuilder.tick(1, 3));
		assertTrue(bends.stream().anyMatch(value -> value > 64));
		assertTrue(bends.stream().noneMatch(value -> value < 64));
		// next note is played at its pitch
		List<Integer> all = bends(builder, 0, SongBuilder.tick(1, 3) + 1);
		assertEquals(64, all.get(all.size() - 1));
	}

	@Test
	public void wideVibratoIsDeeper() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 5, 5, 5, 5);
		builder.note(1, 2).getEffect().setVibrato(true);
		int normal = Collections.max(bends(builder, 0, SongBuilder.tick(2, 1)));
		builder.note(1, 2).getEffect().setArticulation(TGArticulation.WIDE_VIBRATO, true);
		int wide = Collections.max(bends(builder, 0, SongBuilder.tick(2, 1)));
		assertTrue(normal > 64);
		assertTrue(wide > normal);
	}
}
