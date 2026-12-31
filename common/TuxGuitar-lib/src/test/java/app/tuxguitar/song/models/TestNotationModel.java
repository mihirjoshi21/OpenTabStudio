package app.tuxguitar.song.models;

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
}
