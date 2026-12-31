package app.tuxguitar.player.base;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTimeSignature;

/**
 * Position of the audio track, when the whole song is played.
 * Between 2 synchronization points, tempo of the song is ignored: it is the one of the audio track.
 * Before the first point and after the last one, tempo is adjusted like it is between the nearest points.
 * If there is no point, both start at the same time.
 */
public class MidiAudioSync {

	private static final double MAX_TEMPO = 2000;

	private final TGSong song;
	private final List<long[]> measures;	// index, first tick
	private final TreeMap<Long, TGTempo> tempos;
	private final TreeMap<Long, Double> points = new TreeMap<Long, Double>();	// tick, time in ms

	public MidiAudioSync(TGSong song, TGSongManager songManager) {
		MidiSequenceParser parser = new MidiSequenceParser(song, songManager, 0);
		parser.parse(new EmptySequence(song.countTracks() + 2));
		this.song = song;
		this.measures = parser.getPlayedMeasures();
		this.tempos = parser.getTempoMap();
		this.addPoints();
	}

	private void addPoints() {
		TreeMap<Long, Double> all = new TreeMap<Long, Double>();
		int[] occurrences = new int[this.song.countMeasureHeaders()];
		for (long[] measure : this.measures) {
			TGMeasureHeader header = this.song.getMeasureHeader((int) measure[0]);
			int occurrence = occurrences[(int) measure[0]]++;
			for (TGSyncPoint point : header.getSyncPoints()) {
				if (point.getOccurrence() == occurrence) {
					all.put(measure[1] + Math.round(point.getPosition() * header.getLength()), point.getTime());
				}
			}
		}
		// time cannot go back: this can happen when measures are copied
		for (Map.Entry<Long, Double> point : all.entrySet()) {
			Map.Entry<Long, Double> last = this.points.lastEntry();
			if (last == null || getTempo(point.getKey() - last.getKey(), point.getValue() - last.getValue()) <= MAX_TEMPO) {
				this.points.put(point.getKey(), point.getValue());
			}
		}
	}

	private static double getTempo(long ticks, double time) {
		return (time <= 0 ? Double.MAX_VALUE : ticks * 60000d / TGDuration.QUARTER_TIME / time);
	}

	/** @return tick when the whole song is played. The last known occurrence is used if this one does not exist */
	private long getTick(int measureIndex, int occurrence, long offset) {
		long tick = TGDuration.QUARTER_TIME;
		int count = 0;
		for (long[] measure : this.measures) {
			if (measure[0] == measureIndex && count++ <= occurrence) {
				tick = measure[1];
			}
		}
		return tick + offset;
	}

	/** time between 2 ticks with tempo of the song, in ms */
	private double getWrittenTime(long from, long to) {
		double time = 0;
		long tick = from;
		while (tick < to) {
			Map.Entry<Long, TGTempo> tempo = this.tempos.floorEntry(tick);
			Long next = this.tempos.higherKey(tick);
			long end = (next == null ? to : Math.min(next, to));
			time += (end - tick) * 60000d / TGDuration.QUARTER_TIME / (tempo == null ? this.tempos.firstEntry() : tempo).getValue().getPreciseQuarterValue();
			tick = end;
		}
		return time;
	}

	/** how many times the audio track is faster than the written tempo between 2 points */
	private double getRatio(long from, long to) {
		return this.getWrittenTime(from, to) / (this.points.get(to) - this.points.get(from));
	}

	private double getRatioBefore() {
		return (this.points.size() < 2 ? 1 : this.getRatio(this.points.firstKey(), this.points.higherKey(this.points.firstKey())));
	}

	private double getRatioAfter() {
		return (this.points.size() < 2 ? 1 : this.getRatio(this.points.lowerKey(this.points.lastKey()), this.points.lastKey()));
	}

	/** @param written tempo of the song, in quarters */
	public double getTempo(int measureIndex, int occurrence, long offset, double written) {
		long tick = this.getTick(measureIndex, occurrence, offset);
		Map.Entry<Long, Double> previous = this.points.floorEntry(tick);
		Map.Entry<Long, Double> next = this.points.higherEntry(tick);
		if (previous != null && next != null) {
			return getTempo(next.getKey() - previous.getKey(), next.getValue() - previous.getValue());
		}
		return written * (previous != null ? this.getRatioAfter() : this.getRatioBefore());
	}

	/** positions of the measure where there is a point */
	public List<Long> getChanges(int measureIndex, int occurrence) {
		long start = this.getTick(measureIndex, occurrence, 0);
		long end = start + this.song.getMeasureHeader(measureIndex).getLength();
		List<Long> changes = new ArrayList<Long>();
		for (long tick : this.points.subMap(start, end).keySet()) {
			changes.add(tick - start);
		}
		return changes;
	}

	/** time of the audio track in ms, negative if it is not started */
	public double getTime(int measureIndex, int occurrence, long offset) {
		long tick = this.getTick(measureIndex, occurrence, offset);
		if (this.points.isEmpty()) {
			return this.getWrittenTime(TGDuration.QUARTER_TIME, tick);
		}
		Map.Entry<Long, Double> previous = this.points.floorEntry(tick);
		Map.Entry<Long, Double> next = this.points.higherEntry(tick);
		if (previous == null) {
			return next.getValue() - this.getWrittenTime(tick, next.getKey()) / this.getRatioBefore();
		}
		if (next == null) {
			return previous.getValue() + this.getWrittenTime(previous.getKey(), tick) / this.getRatioAfter();
		}
		return previous.getValue() + (next.getValue() - previous.getValue()) * (tick - previous.getKey()) / (next.getKey() - previous.getKey());
	}

	private static class EmptySequence extends MidiSequenceHandler {
		private EmptySequence(int tracks) {
			super(tracks);
		}
		public void addNoteOn(long tick, int track, int channel, int note, int velocity, int voice, boolean bendMode) {}
		public void addNoteOff(long tick, int track, int channel, int note, int velocity, int voice, boolean bendMode) {}
		public void addPitchBend(long tick, int track, int channel, int value, int voice, boolean bendMode) {}
		public void addControlChange(long tick, int track, int channel, int controller, int value) {}
		public void addProgramChange(long tick, int track, int channel, int instrument) {}
		public void addTempoInUSQ(long tick, int track, int usq) {}
		public void addTrackName(long tick, int track, String name) {}
		public void addTimeSignature(long tick, int track, TGTimeSignature ts) {}
		public void notifyFinish() {}
	}
}
