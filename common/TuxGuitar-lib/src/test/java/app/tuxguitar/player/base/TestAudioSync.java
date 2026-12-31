package app.tuxguitar.player.base;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.song.models.TGTempo;

/** songs have 4 quarters per measure, at 120: a measure is 2 seconds */
public class TestAudioSync {

	private static final long MEASURE = 4 * SongBuilder.QUARTER;

	private static SongBuilder song(int measures) {
		SongBuilder s = new SongBuilder(measures);
		for (int m = 1; m <= measures; m++) {
			s.quarters(m, 1, 2, 3, 4);
			s.getSong().getMeasureHeader(m - 1).getTempo().setQuarterValue(120);
		}
		return s;
	}

	private static void sync(SongBuilder s, int measure, int occurrence, double position, double time) {
		s.getSong().getMeasureHeader(measure - 1).getSyncPoints().add(new TGSyncPoint(occurrence, position, time));
	}

	private static MidiAudioSync create(SongBuilder s) {
		return new MidiAudioSync(s.getSong(), s.getManager());
	}

	@Test
	public void withoutPoint() {
		MidiAudioSync sync = create(song(3));
		assertEquals(0, sync.getTime(0, 0, 0), 0.01);
		assertEquals(5000, sync.getTime(2, 0, MEASURE / 2), 0.01);
		assertEquals(120, sync.getTempo(1, 0, 0, 120), 0.01);
	}

	@Test
	public void onePointIsAnOffset() {
		SongBuilder s = song(3);
		sync(s, 2, 0, 0, 3500);
		MidiAudioSync sync = create(s);
		assertEquals(1500, sync.getTime(0, 0, 0), 0.01);
		assertEquals(5500, sync.getTime(2, 0, 0), 0.01);
		assertEquals(120, sync.getTempo(2, 0, 0, 120), 0.01);
	}

	@Test
	public void tempoOfTheRecording() {
		SongBuilder s = song(5);
		sync(s, 2, 0, 0, 1000);
		sync(s, 3, 0, 0, 5000);			// 60
		sync(s, 3, 0, 0.5, 5500);		// 240
		MidiAudioSync sync = create(s);
		assertEquals(60, sync.getTempo(1, 0, 0, 120), 0.01);
		assertEquals(3000, sync.getTime(1, 0, MEASURE / 2), 0.01);
		assertEquals(240, sync.getTempo(2, 0, 0, 120), 0.01);
		// after the last point: still twice faster than written. Before the first one: twice slower
		assertEquals(240, sync.getTempo(3, 0, 0, 120), 0.01);
		assertEquals(200, sync.getTempo(3, 0, 0, 100), 0.01);
		assertEquals(6000, sync.getTime(3, 0, 0), 0.01);
		assertEquals(60, sync.getTempo(0, 0, 0, 120), 0.01);
		assertEquals(-3000, sync.getTime(0, 0, 0), 0.01);
		assertEquals(1, sync.getChanges(1, 0).size());
		assertEquals(MEASURE / 2, sync.getChanges(2, 0).get(1));
	}

	@Test
	public void repeatedMeasures() {
		SongBuilder s = song(3);
		s.getSong().getMeasureHeader(0).setRepeatOpen(true);
		s.getSong().getMeasureHeader(1).setRepeatClose(1);
		sync(s, 1, 0, 0, 0);
		sync(s, 1, 1, 0, 8000);			// 60 the first time
		sync(s, 3, 0, 0, 10000);		// 240 the second time
		MidiAudioSync sync = create(s);
		assertEquals(4000, sync.getTime(1, 0, 0), 0.01);
		assertEquals(9000, sync.getTime(1, 1, 0), 0.01);
		assertEquals(60, sync.getTempo(1, 0, 0, 120), 0.01);
		assertEquals(240, sync.getTempo(1, 1, 0, 120), 0.01);
	}

	/** e.g. after a measure was copied */
	@Test
	public void timeNeverGoesBack() {
		SongBuilder s = song(4);
		sync(s, 1, 0, 0, 0);
		sync(s, 2, 0, 0, 2000);
		sync(s, 3, 0, 0, 2000);
		sync(s, 4, 0, 0, 6000);
		MidiAudioSync sync = create(s);
		assertEquals(4000, sync.getTime(2, 0, 0), 0.01);
		assertTrue(sync.getChanges(2, 0).isEmpty());
	}

	/** what the sequencer plays takes the same time as the audio track, even if only some measures are played */
	@Test
	public void sequenceFollowsAudio() {
		for (int first : new int[] {-1, 3}) {
			SongBuilder s = song(6);
			s.getSong().getMeasureHeader(4).getTempo().setQuarterValue(90);
			s.getSong().getMeasureHeader(5).getTempo().setQuarterValue(90);
			sync(s, 2, 0, 0.25, 777);
			sync(s, 4, 0, 0, 5123.4);
			sync(s, 5, 0, 0.5, 9000);
			MidiAudioSync sync = create(s);
			MidiSequenceParser parser = new MidiSequenceParser(s.getSong(), s.getManager(), MidiSequenceParser.DEFAULT_PLAY_FLAGS);
			final TreeMap<Long, Integer> tempos = new TreeMap<Long, Integer>();
			parser.setAudioSync(sync);
			parser.setSHeader(first);
			parser.setEHeader(first < 0 ? -1 : 6);
			parser.setMetronomeChannelId(-1);
			parser.parse(new app.tuxguitar.player.impl.sequencer.MidiSequenceHandlerImpl(new app.tuxguitar.player.impl.sequencer.MidiSequencerImpl(new app.tuxguitar.util.TGContext()), 3) {
				@Override
				public void addTempoInUSQ(long tick, int track, int usq) {
					tempos.put(tick, usq);
				}
			});
			long[] start = parser.getPlayedMeasures().get(0);
			assertEquals(first < 0 ? 0 : first - 1, start[0]);
			for (long[] measure : parser.getPlayedMeasures()) {
				double time = 0;
				for (long tick = start[1]; tick < measure[1]; tick++) {
					time += tempos.floorEntry(tick).getValue() / 1000d / SongBuilder.QUARTER;
				}
				assertEquals(sync.getTime((int) measure[0], 0, 0) - sync.getTime((int) start[0], 0, 0), time, 0.5, "measure " + measure[0]);
			}
		}
	}

	@Test
	public void withoutAudioNothingChanges() {
		SongBuilder s = song(2);
		sync(s, 2, 0, 0, 100);
		MidiSequenceParser parser = new MidiSequenceParser(s.getSong(), s.getManager(), 0);
		parser.parse(new app.tuxguitar.player.impl.sequencer.MidiSequenceHandlerImpl(new app.tuxguitar.player.impl.sequencer.MidiSequencerImpl(new app.tuxguitar.util.TGContext()), 3));
		for (Map.Entry<Long, TGTempo> tempo : parser.getTempoMap().entrySet()) {
			assertEquals(120, tempo.getValue().getPreciseQuarterValue());
		}
	}

	@Test
	public void saveAndClone() {
		SongBuilder s = song(3);
		byte[] data = new byte[1000];
		for (int i = 0; i < data.length; i++) {
			data[i] = (byte) (i * 7);
		}
		s.getSong().setAudioTrack(new TGAudioTrack("\u00c9t\u00e9 & co.mp3", data, false, 70));
		sync(s, 2, 1, 0.123456789, -12.5);
		for (TGSong song : new TGSong[] {SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(new TGFactory())}) {
			TGAudioTrack audio = song.getAudioTrack();
			assertEquals("\u00c9t\u00e9 & co.mp3", audio.getName());
			assertArrayEquals(data, audio.getData());
			assertFalse(audio.isEnabled());
			assertEquals(70, audio.getVolume());
			assertTrue(song.getMeasureHeader(0).getSyncPoints().isEmpty());
			TGSyncPoint point = song.getMeasureHeader(1).getSyncPoints().get(0);
			assertEquals(1, point.getOccurrence());
			assertEquals(0.123456789, point.getPosition());
			assertEquals(-12.5, point.getTime());
		}
		// new measures are not synchronized
		s.getManager().addNewMeasure(s.getSong(), 3);
		assertTrue(s.getSong().getMeasureHeader(2).getSyncPoints().isEmpty());
	}
}
