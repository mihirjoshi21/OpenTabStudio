package app.tuxguitar.song.models;

import java.util.List;
import java.util.Collections;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.song.factory.TGFactory;

public class TestNotationModel {

	@Test
	public void testEverySymbolSurvivesSaveAndClone() {
		TGFactory factory = new TGFactory();
		for (TGArticulation value : TGArticulation.values()) {
			SongBuilder s = new SongBuilder(2).quarters(1, 1, 2, 3, 4);
			s.note(1, 2).getEffect().setArticulation(value, true);
			for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(factory)}) {
				TGMeasure measure = song.getTrack(0).getMeasure(0);
				assertEquals(EnumSet.of(value), EnumSet.copyOf(measure.getBeat(1).getVoice(0).getNote(0).getEffect().getArticulations()));
				assertTrue(measure.getBeat(0).getVoice(0).getNote(0).getEffect().getArticulations().isEmpty());
			}
		}
		for (TGBeatMark value : TGBeatMark.values()) {
			SongBuilder s = new SongBuilder(2).quarters(1, 1, -1, 3, 4);
			s.beat(1, 2).setMark(value, true);
			for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(factory)}) {
				assertTrue(song.getTrack(0).getMeasure(0).getBeat(1).hasMark(value));
				assertTrue(song.getTrack(0).getMeasure(0).getBeat(0).getMarks().isEmpty());
			}
		}
		for (TGSpan value : TGSpan.values()) {
			SongBuilder s = new SongBuilder(2).quarters(1, 1, 2, 3, 4);
			s.beat(1, 2).addSpan(value, true);
			s.beat(1, 3).addSpan(value, false);
			for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(factory)}) {
				TGMeasure measure = song.getTrack(0).getMeasure(0);
				assertFalse(measure.getBeat(0).isInSpan(value));
				assertTrue(measure.getBeat(1).isSpanStart(value));
				assertTrue(measure.getBeat(2).isInSpan(value));
				assertFalse(measure.getBeat(2).isSpanStart(value));
			}
		}
		for (TGDirection value : TGDirection.values()) {
			SongBuilder s = new SongBuilder(3);
			s.getSong().getMeasureHeader(1).setDirection(value, true);
			for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(factory)}) {
				assertTrue(song.getMeasureHeader(1).hasDirection(value));
				assertTrue(song.getMeasureHeader(0).getDirections().isEmpty());
			}
		}
		for (TGFingering value : TGFingering.values()) {
			SongBuilder s = new SongBuilder(2).quarters(1, 1, 2, 3, 4);
			s.note(1, 1).setFinger(value.isLeftHand(), value);
			for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(factory)}) {
				TGNote note = song.getTrack(0).getMeasure(0).getBeat(0).getVoice(0).getNote(0);
				assertEquals(value, note.getFinger(value.isLeftHand()));
				assertNull(note.getFinger(!value.isLeftHand()));
			}
		}
	}

	@Test
	public void testCapoAndCautionaryAccidentalAreSaved() {
		SongBuilder s = new SongBuilder(2).quarters(1, 1, 2, 3, 4);
		s.getSong().getTrack(0).setCapo(3);
		s.getSong().getTrack(0).setMaxFret(21);
		s.note(1, 1).setCautionaryAccidental(true);
		for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(new TGFactory())}) {
			assertEquals(3, song.getTrack(0).getCapo());
			assertEquals(21, song.getTrack(0).getMaxFret());
			assertTrue(song.getTrack(0).getMeasure(0).getBeat(0).getVoice(0).getNote(0).isCautionaryAccidental());
			assertFalse(song.getTrack(0).getMeasure(0).getBeat(1).getVoice(0).getNote(0).isCautionaryAccidental());
		}
	}

	@Test
	public void testInvalidCapo() {
		TGTrack track = new SongBuilder(1).getSong().getTrack(0);
		assertThrows(IllegalArgumentException.class, () -> track.setCapo(-1));
		assertThrows(IllegalArgumentException.class, () -> track.setCapo(TGTrack.MAX_CAPO + 1));
	}

	@Test
	public void testExclusiveSymbols() {
		SongBuilder s = new SongBuilder(1).quarters(1, 1, 2, 3, 4);
		TGNoteEffect effect = s.note(1, 1).getEffect();
		effect.setArticulation(TGArticulation.UPPER_MORDENT, true);
		effect.setArticulation(TGArticulation.LEFT_HAND_TAPPING, true);
		effect.setArticulation(TGArticulation.TURN, true);
		assertEquals(EnumSet.of(TGArticulation.TURN, TGArticulation.LEFT_HAND_TAPPING), EnumSet.copyOf(effect.getArticulations()));

		TGBeat beat = s.beat(1, 1);
		beat.addSpan(TGSpan.CRESCENDO, true);
		beat.addSpan(TGSpan.SLUR, true);
		beat.addSpan(TGSpan.DECRESCENDO, true);
		assertEquals(EnumSet.of(TGSpan.SLUR, TGSpan.DECRESCENDO), EnumSet.copyOf(beat.getSpans()));

		TGMeasureHeader header = s.getSong().getMeasureHeader(0);
		header.setDirection(TGDirection.SEGNO, true);
		header.setDirection(TGDirection.FINE, true);
		header.setDirection(TGDirection.DA_CAPO, true);
		header.setDirection(TGDirection.DAL_SEGNO_AL_CODA, true);
		assertEquals(EnumSet.of(TGDirection.SEGNO, TGDirection.FINE, TGDirection.DAL_SEGNO_AL_CODA), EnumSet.copyOf(header.getDirections()));
	}

	@Test
	public void testCodesAreUnique() {
		assertEquals(TGArticulation.values().length, java.util.Arrays.stream(TGArticulation.values()).map(TGArticulation::getCode).distinct().count());
		assertEquals(TGBeatMark.values().length, java.util.Arrays.stream(TGBeatMark.values()).map(TGBeatMark::getCode).distinct().count());
		assertEquals(TGSpan.values().length, java.util.Arrays.stream(TGSpan.values()).map(TGSpan::getCode).distinct().count());
		assertEquals(TGDirection.values().length, java.util.Arrays.stream(TGDirection.values()).map(TGDirection::getCode).distinct().count());
	}

	private static void addToVoice(SongBuilder builder, int beat, int voice, int string, int fret) {
		TGNote note = builder.getManager().getFactory().newNote();
		note.setString(string);
		note.setValue(fret);
		TGVoice tgVoice = builder.beat(1, beat).getVoice(voice);
		tgVoice.setEmpty(false);
		tgVoice.getDuration().setValue(TGDuration.QUARTER);
		tgVoice.addNote(note);
	}

	@Test
	public void fourVoicesAreSaved() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 5, 7, 8, 7);
		addToVoice(builder, 1, 1, 2, 1);
		addToVoice(builder, 1, 2, 3, 2);
		addToVoice(builder, 1, 3, 6, 3);
		addToVoice(builder, 2, 3, 5, 4);
		TGMeasure measure = SongBuilder.saveAndLoad(builder.getSong()).getTrack(0).getMeasure(0);
		for (int v = 1; v < 4; v++) {
			assertEquals(v, measure.getBeat(0).getVoice(v).getNote(0).getValue());
		}
		assertTrue(measure.getBeat(1).getVoice(1).isEmpty());
		assertTrue(measure.getBeat(1).getVoice(2).isEmpty());
		assertEquals(4, measure.getBeat(1).getVoice(3).getNote(0).getValue());
		assertTrue(measure.getBeat(2).getVoice(3).isEmpty());
	}

	@Test
	public void fourVoicesArePlayed() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, -1, -1, -1);
		addToVoice(builder, 1, 1, 2, 0);
		addToVoice(builder, 1, 2, 3, 0);
		addToVoice(builder, 1, 3, 6, 0);
		List<Integer> pitches = builder.playedPitches();
		Collections.sort(pitches);
		assertEquals(Arrays.asList(40, 55, 59, 64), pitches);
	}

	@Test
	public void measureWidthIsSaved() {
		SongBuilder builder = new SongBuilder(3).quarters(1, 5, 7, 8, 7);
		builder.getSong().getMeasureHeader(1).setWidthPercent(150);
		builder.getSong().getMeasureHeader(2).setWidthPercent(1);
		TGSong song = SongBuilder.saveAndLoad(builder.getSong());
		assertEquals(TGMeasureHeader.DEFAULT_WIDTH_PERCENT, song.getMeasureHeader(0).getWidthPercent());
		assertEquals(150, song.getMeasureHeader(1).getWidthPercent());
		assertEquals(TGMeasureHeader.MIN_WIDTH_PERCENT, song.getMeasureHeader(2).getWidthPercent());
		assertEquals(150, song.getMeasureHeader(1).clone(new TGFactory()).getWidthPercent());
	}
}
