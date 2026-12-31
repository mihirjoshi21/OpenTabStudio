package app.tuxguitar.song.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.player.base.MidiSequenceParser;
import app.tuxguitar.player.impl.sequencer.MidiEvent;
import app.tuxguitar.song.helpers.TGTimeScaleHelper;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGColor;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;

public class TestSongEditing {

	private static final long WHOLE = 4 * SongBuilder.QUARTER;

	/** "duration" or "duration." for each beat, "~" if it is tied, "r" for a rest */
	private static String content(TGMeasure measure) {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < measure.countBeats(); i++) {
			TGVoice voice = measure.getBeat(i).getVoice(0);
			text.append(i == 0 ? "" : " ");
			text.append(voice.isRestVoice() ? "r" : voice.getNote(0).isTiedNote() ? "~" : "");
			text.append(voice.getDuration().getValue()).append(voice.getDuration().isDotted() ? "." : voice.getDuration().isDoubleDotted() ? ".." : "");
		}
		return text.toString();
	}

	private static TGTimeSignature signature(SongBuilder builder, int numerator, int denominator) {
		TGTimeSignature signature = builder.getManager().getFactory().newTimeSignature();
		signature.setNumerator(numerator);
		signature.getDenominator().setValue(denominator);
		return signature;
	}

	/** ticks of the notes, multiplied by a factor */
	private static List<Long> ticks(SongBuilder builder, double factor) {
		List<Long> ticks = new ArrayList<Long>();
		for (MidiEvent event : builder.play(MidiSequenceParser.DEFAULT_PLAY_FLAGS)) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEON) {
				ticks.add(Math.round((event.getTick() - SongBuilder.QUARTER) * factor));
			}
		}
		return ticks;
	}

	private static SongBuilder repeats() {
		SongBuilder builder = new SongBuilder(4).quarters(1, 1, 2, 3, 4).quarters(2, 5, 6, 7, 8).quarters(3, 9, 10, 11, 12).quarters(4, 13, 14, 15, 16);
		TGSong song = builder.getSong();
		song.getMeasureHeader(0).setRepeatOpen(true);
		song.getMeasureHeader(1).setRepeatAlternative(1);
		song.getMeasureHeader(1).setRepeatClose(1);
		song.getMeasureHeader(2).setRepeatAlternative(2);
		return builder;
	}

	@Test
	public void mergeTies() {
		SongBuilder builder = new SongBuilder(2).quarters(1, 3, 3, 3, 5);
		builder.note(1, 2).setTiedNote(true);
		builder.note(1, 3).setTiedNote(true);
		TGMeasureManager manager = builder.getManager().getMeasureManager();
		assertTrue(manager.mergeTiedNotes(builder.measure(1)));
		assertEquals("2. 4", content(builder.measure(1)));
		assertFalse(manager.mergeTiedNotes(builder.measure(1)));
		assertEquals(4, builder.beat(1, 2).getPreciseStart() * 4 / TGDuration.WHOLE_PRECISE_DURATION);
	}

	@Test
	public void keepTiesWithOtherContent() {
		SongBuilder builder = new SongBuilder(2).quarters(1, 3, 3, 3, 3);
		TGMeasureManager manager = builder.getManager().getMeasureManager();
		builder.note(1, 2).setTiedNote(true);
		builder.note(1, 2).getEffect().setSlide(true);
		builder.note(1, 4).setTiedNote(true);
		builder.note(1, 4).setValue(4);
		assertFalse(manager.mergeTiedNotes(builder.measure(1)));
		builder.note(1, 2).getEffect().setSlide(false);
		builder.note(1, 1).getEffect().setVibrato(true);
		assertFalse(manager.mergeTiedNotes(builder.measure(1)));
		builder.note(1, 2).getEffect().setVibrato(true);
		assertTrue(manager.mergeTiedNotes(builder.measure(1)));
		assertEquals("2 4 ~4", content(builder.measure(1)));
	}

	@Test
	public void oneMeasureWithAnotherTimeSignature() {
		SongBuilder builder = new SongBuilder(3).quarters(1, 1, 2, 3, 4).quarters(2, 5, 6, 7, 8).quarters(3, 9, 10, 11, 12);
		builder.getManager().changeTimeSignatureOfMeasures(builder.getSong(), builder.getSong().getMeasureHeader(0), signature(builder, 3, 4), 1);
		assertEquals("4 4 4", content(builder.measure(1)));
		assertEquals("4 4 4 4", content(builder.measure(2)));
		assertEquals(5, builder.note(2, 1).getValue());
		assertEquals(4 * SongBuilder.QUARTER, builder.measure(2).getStart());
		assertEquals(4 * SongBuilder.QUARTER, builder.beat(2, 1).getStart());
		assertEquals(9, builder.note(3, 1).getValue());

		builder.getManager().changeTimeSignatureOfMeasures(builder.getSong(), builder.getSong().getMeasureHeader(1), signature(builder, 7, 8), 2);
		assertEquals("4 4 4 8", content(builder.measure(2)));
		assertEquals("4 4 4 8", content(builder.measure(3)));
		builder.getManager().changeTimeSignatureOfMeasures(builder.getSong(), builder.getSong().getMeasureHeader(1), signature(builder, 5, 4), 1);
		assertEquals(5 * SongBuilder.QUARTER, builder.measure(2).getLength());
		assertEquals(9 * SongBuilder.QUARTER, builder.beat(3, 1).getStart());
	}

	@Test
	public void doubleDurations() {
		SongBuilder builder = repeats();
		List<Integer> pitches = builder.playedPitches();
		List<Long> ticks = ticks(builder, 2);
		new TGTimeScaleHelper(builder.getManager()).doubleDurations(builder.getSong(), true);
		assertEquals(8, builder.getSong().countMeasureHeaders());
		assertEquals("2 2", content(builder.measure(1)));
		assertEquals(240, builder.getSong().getMeasureHeader(5).getTempo().getQuarterValue());
		assertEquals(pitches, builder.playedPitches());
		assertEquals(ticks, ticks(builder, 1));
		assertTrue(builder.getManager().getMeasureErrors(builder.getSong()).isEmpty());
	}

	@Test
	public void doubleThenHalve() {
		SongBuilder builder = repeats();
		builder.getSong().getMeasureHeader(0).getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, 3 * SongBuilder.QUARTER, 90, false));
		builder.getSong().getMeasureHeader(3).getTempo().setQuarterValue(150);
		List<Integer> pitches = builder.playedPitches();
		List<Long> ticks = ticks(builder, 1);
		TGTimeScaleHelper helper = new TGTimeScaleHelper(builder.getManager());
		helper.doubleDurations(builder.getSong(), true);
		assertEquals(240, builder.getSong().getMeasureHeader(1).getTempo().getQuarterValue());
		assertEquals(180, builder.getSong().getMeasureHeader(1).getEndTempoValue());
		helper.halveDurations(builder.getSong(), true);
		assertEquals(4, builder.getSong().countMeasureHeaders());
		assertEquals("4 4 4 4", content(builder.measure(1)));
		assertEquals(pitches, builder.playedPitches());
		assertEquals(ticks, ticks(builder, 1));
		assertEquals(90, builder.getSong().getMeasureHeader(0).getEndTempoValue());
		assertEquals(150, builder.getSong().getMeasureHeader(3).getTempo().getQuarterValue());
	}

	@Test
	public void doubleLongNotes() {
		SongBuilder builder = new SongBuilder(2).quarters(1, 1, 2, 3).quarters(2, 7);
		builder.note(2, 1).getVoice().getDuration().setValue(TGDuration.WHOLE);
		// 8 4. 2
		builder.beat(1, 1).getVoice(0).getDuration().setValue(TGDuration.EIGHTH);
		builder.beat(1, 2).getVoice(0).getDuration().setValue(TGDuration.HALF);
		builder.beat(1, 2).getVoice(0).getDuration().setDotted(true);
		builder.beat(1, 2).setPreciseStart(builder.measure(1).getPreciseStart() + TGDuration.toPreciseTime(SongBuilder.QUARTER / 2));
		builder.beat(1, 3).getVoice(0).getDuration().setValue(TGDuration.EIGHTH);
		builder.beat(1, 3).setPreciseStart(builder.measure(1).getPreciseStart() + TGDuration.toPreciseTime(7 * SongBuilder.QUARTER / 2));
		List<Long> ticks = ticks(builder, 2);
		new TGTimeScaleHelper(builder.getManager()).doubleDurations(builder.getSong(), false);
		assertEquals(120, builder.getSong().getMeasureHeader(1).getTempo().getQuarterValue());
		assertEquals("4 2.", content(builder.measure(1)));
		assertEquals("~2. 4", content(builder.measure(2)));
		assertEquals("1", content(builder.measure(3)));
		assertEquals("~1", content(builder.measure(4)));
		assertEquals(ticks, ticks(builder, 1));
		assertEquals(WHOLE * 4 + SongBuilder.QUARTER, builder.measure(4).getStart() + WHOLE);
	}

	@Test
	public void halveOddMeasures() {
		SongBuilder builder = new SongBuilder(3).quarters(1, 1, 2, 3, 4).quarters(2, 5, 6, 7, 8).quarters(3, 9, 10, 11, 12);
		TGTimeScaleHelper helper = new TGTimeScaleHelper(builder.getManager());
		helper.halveDurations(builder.getSong(), true);
		assertEquals(2, builder.getSong().countMeasureHeaders());
		assertEquals("8 8 8 8 8 8 8 8", content(builder.measure(1)));
		assertEquals("8 8 8 8", content(builder.measure(2)));
		assertEquals(2, builder.measure(2).getTimeSignature().getNumerator());
		assertEquals(60, builder.getSong().getMeasureHeader(0).getTempo().getQuarterValue());
		helper.halveDurations(builder.getSong(), true);
		helper.halveDurations(builder.getSong(), true);
		helper.halveDurations(builder.getSong(), true);
		int measures = builder.getSong().countMeasureHeaders();
		assertThrows(IllegalArgumentException.class, () -> helper.halveDurations(builder.getSong(), true));
		assertEquals(measures, builder.getSong().countMeasureHeaders());
	}

	@Test
	public void newTracks() {
		SongBuilder builder = new SongBuilder(2);
		TGSong song = builder.getSong();
		TGSongManager manager = builder.getManager();
		TGTrack bass = manager.addTrack(song, 33, false, "My bass");
		assertEquals(4, bass.stringCount());
		assertEquals("My bass", bass.getName());
		assertEquals(33, manager.getChannel(song, bass.getChannelId()).getProgram());
		assertEquals(TGMeasure.CLEF_BASS, bass.getMeasure(1).getClef());
		TGTrack drums = manager.addTrack(song, 0, true, null);
		assertTrue(drums.isPercussion());
		assertFalse(manager.getChannel(song, drums.getChannelId()).getName().isEmpty());
		TGTrack violin = manager.addTrack(song, 40, false, " ");
		assertEquals(76, violin.getString(1).getValue());

		manager.changeTuning(song, -2);
		assertEquals(62, song.getTrack(0).getString(1).getValue());
		assertEquals(26, bass.getString(4).getValue());
		assertEquals(0, drums.getString(1).getValue());
	}

	@Test
	public void trackColors() {
		SongBuilder builder = new SongBuilder(1);
		TGSong song = builder.getSong();
		for (int i = 0; i < 7; i++) {
			builder.getManager().addTrack(song);
		}
		for (int i = 0; i < 8; i++) {
			TGColor color = song.getTrack(i).getColor();
			assertTrue(color.getR() + color.getG() + color.getB() > 250);
			for (int j = 0; j < i; j++) {
				TGColor other = song.getTrack(j).getColor();
				int distance = Math.abs(color.getR() - other.getR()) + Math.abs(color.getG() - other.getG()) + Math.abs(color.getB() - other.getB());
				assertTrue(distance > 30, i + " " + j + " " + distance);
			}
		}
		// next ones depend on the first one
		TGColor blue = TGSongManager.getTrackColor(song, 1);
		song.getTrack(0).getColor().copyFrom(TGColor.newColor(0, 0, 200));
		assertFalse(blue.isEqual(TGSongManager.getTrackColor(song, 1)));
	}

}
