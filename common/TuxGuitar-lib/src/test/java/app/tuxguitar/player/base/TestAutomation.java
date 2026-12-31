package app.tuxguitar.player.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.player.impl.sequencer.MidiEvent;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.helpers.TGAutomationCurve;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTempo;

public class TestAutomation {

	private static final long QUARTER = TGDuration.QUARTER_TIME;

	/** "tick:bpm" for each tempo event */
	private static List<String> tempos(SongBuilder builder) {
		List<String> tempos = new ArrayList<String>();
		for (MidiEvent event : builder.play()) {
			if (event.getType() == MidiEvent.MIDI_SYSTEM_EVENT && event.getData()[0] == 0x51) {
				int usq = (event.getData()[1] & 0xff) | ((event.getData()[2] & 0xff) << 8) | ((event.getData()[3] & 0xff) << 16);
				tempos.add(event.getTick() + ":" + TGTempo.formatValue(60000000.0 / usq));
			}
		}
		return tempos;
	}

	private static SongBuilder builder(int measures) {
		SongBuilder builder = new SongBuilder(measures);
		for (int i = 1; i <= measures; i++) {
			builder.quarters(i, 1, 2, 3, 4);
		}
		return builder;
	}

	@Test
	public void testDecimalTempo() {
		TGTempo tempo = new TGFactory().newTempo();
		tempo.setValueBase(92.5, TGDuration.QUARTER, false);
		assertEquals(92.5, tempo.getPreciseQuarterValue());
		assertEquals(92, tempo.getQuarterValue());
		assertEquals("92.5", tempo.getRawValueLabel());
		assertEquals(648648, tempo.getInUSQ());
		tempo.setValueBase(60.5, TGDuration.EIGHTH, true);
		assertEquals(45.375, tempo.getPreciseQuarterValue());
		tempo.setQuarterValue(100);
		assertEquals("100", tempo.getRawValueLabel());

		SongBuilder builder = builder(1);
		builder.measure(1).getTempo().setQuarterValue(92.5);
		assertEquals(Arrays.asList(QUARTER + ":92.5"), tempos(builder));
		assertEquals(92.5, SongBuilder.saveAndLoad(builder.getSong()).getMeasureHeader(0).getTempo().getPreciseQuarterValue());
	}

	@Test
	public void testTempoInsideMeasure() {
		SongBuilder builder = builder(2);
		builder.measure(1).getHeader().getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, 2 * QUARTER, 60, false));
		assertEquals(Arrays.asList(QUARTER + ":120", 3 * QUARTER + ":60", 5 * QUARTER + ":120"), tempos(builder));
	}

	@Test
	public void testGradualTempoOverTwoMeasures() {
		SongBuilder builder = builder(3);
		builder.measure(1).getHeader().getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, 0, 120, true));
		builder.measure(3).getTempo().setQuarterValue(80);
		TGAutomationCurve curve = TGAutomationCurve.forTempo(builder.getSong());
		assertEquals(120, curve.getValue(QUARTER));
		assertEquals(100, curve.getValue(5 * QUARTER), 0.001);
		assertEquals(80, curve.getValue(9 * QUARTER));
		List<String> tempos = tempos(builder);
		assertEquals(QUARTER + ":120", tempos.get(0));
		assertTrue(tempos.contains(5 * QUARTER + ":100"));
		assertEquals(9 * QUARTER + ":80", tempos.get(tempos.size() - 1));
		assertTrue(tempos.size() > 20);
	}

	@Test
	public void testTempoWithRepeat() {
		SongBuilder builder = builder(1);
		builder.measure(1).getHeader().setRepeatOpen(true);
		builder.measure(1).getHeader().setRepeatClose(1);
		builder.measure(1).getHeader().getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, 2 * QUARTER, 60, false));
		assertEquals(Arrays.asList(QUARTER + ":120", 3 * QUARTER + ":60", 5 * QUARTER + ":120", 7 * QUARTER + ":60"), tempos(builder));
	}

	@Test
	public void testFermata() {
		SongBuilder builder = builder(2);
		builder.beat(1, 2).setMark(TGBeatMark.FERMATA, true);
		builder.beat(2, 4).setMark(TGBeatMark.FERMATA_LONG, true);
		assertEquals(Arrays.asList(QUARTER + ":120", 2 * QUARTER + ":60", 3 * QUARTER + ":120", 8 * QUARTER + ":40"), tempos(builder));
	}

	@Test
	public void testVolume() {
		SongBuilder builder = builder(3);
		assertTrue(builder.controlChanges(MidiControllers.VOLUME, MidiSequenceParser.DEFAULT_PLAY_FLAGS).isEmpty());
		builder.measure(2).getAutomations().add(new TGAutomation(TGAutomationType.VOLUME, 0, 100, true));
		builder.measure(3).getAutomations().add(new TGAutomation(TGAutomationType.VOLUME, 0, 20, false));
		List<String> events = builder.controlChanges(MidiControllers.VOLUME, MidiSequenceParser.DEFAULT_PLAY_FLAGS);
		int volume = builder.getSong().getChannel(0).getVolume();
		assertEquals(QUARTER + ":" + volume, events.get(0));
		assertTrue(events.contains(5 * QUARTER + ":100"));
		assertTrue(events.contains(7 * QUARTER + ":60"));
		assertEquals(9 * QUARTER + ":20", events.get(events.size() - 1));
		assertTrue(builder.controlChanges(MidiControllers.VOLUME, MidiSequenceParser.NO_CONTROL_CHANGE_PROGRAM_CHANGE).isEmpty());
	}

	@Test
	public void testPan() {
		SongBuilder builder = builder(1);
		builder.measure(1).getAutomations().add(new TGAutomation(TGAutomationType.PAN, 0, 0, false));
		builder.measure(1).getAutomations().add(new TGAutomation(TGAutomationType.PAN, 2 * QUARTER, 500, false));
		assertEquals(Arrays.asList(QUARTER + ":0", 3 * QUARTER + ":127"), builder.controlChanges(MidiControllers.BALANCE, MidiSequenceParser.DEFAULT_PLAY_FLAGS));
	}

	@Test
	public void testCurveBeforeFirstPoint() {
		SongBuilder builder = builder(2);
		builder.measure(2).getAutomations().add(new TGAutomation(TGAutomationType.PAN, 0, 10, true));
		TGAutomationCurve curve = TGAutomationCurve.forTrack(builder.getSong().getTrack(0), TGAutomationType.PAN);
		assertNull(curve.getValue(QUARTER));
		assertEquals(10, curve.getValue(8 * QUARTER));	// gradual, but there is no target
	}

	@Test
	public void testSaveAndClone() {
		SongBuilder builder = builder(1);
		builder.measure(1).getHeader().getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, 960, 61.25, true));
		builder.measure(1).getAutomations().add(new TGAutomation(TGAutomationType.PAN, 480, 12, false));
		for (TGSong song : Arrays.asList(SongBuilder.saveAndLoad(builder.getSong()), builder.getSong().clone(new TGFactory()))) {
			TGAutomation tempo = song.getMeasureHeader(0).getAutomations().get(TGAutomationType.TEMPO, 960);
			assertEquals(61.25, tempo.getValue());
			assertTrue(tempo.isGradual());
			TGAutomation pan = song.getTrack(0).getMeasure(0).getAutomations().get(TGAutomationType.PAN, 480);
			assertEquals(12, pan.getValue());
			assertTrue(!pan.isGradual());
		}
	}
}
