package app.opentabstudio.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import app.tuxguitar.player.base.MidiSequenceHandler;
import app.tuxguitar.player.base.MidiSequenceParser;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;

/** what has to be played, in seconds from the start of the song: repeats are played, tempo changes are applied */
public class Playback {

	/** number of values of an event: time, type, track, channel, first value, second value, voice */
	public static final int SIZE = 7;
	public static final int NOTE_ON = 0;
	public static final int NOTE_OFF = 1;
	public static final int BEND = 2;
	public static final int CONTROL = 3;
	public static final int PROGRAM = 4;

	private static final int METRONOME = 1000;
	private static final int TEMPO = 5;

	private final TGSong song;
	private final double[] events;
	private final double[] tempoTicks;
	private final double[] tempoTimes;
	private final double[] tempoSeconds;	// duration of a tick
	private final List<long[]> measures;

	/** @param from first and last number of measures, or -1 for the whole song */
	public Playback(TGSong song, TGSongManager manager, int from, int to) {
		this.song = song;
		// the page mutes tracks, so that it can be changed while the song is played
		boolean[] mute = new boolean[song.countTracks()];
		boolean[] solo = new boolean[song.countTracks()];
		for (int i = 0; i < mute.length; i ++) {
			TGTrack track = song.getTrack(i);
			mute[i] = track.isMute();
			solo[i] = track.isSolo();
			track.setMute(false);
			track.setSolo(false);
		}
		List<double[]> list = new ArrayList<double[]>();
		MidiSequenceParser parser = new MidiSequenceParser(song, manager, MidiSequenceParser.ADD_METRONOME | MidiSequenceParser.ADD_MIXER_MESSAGES | MidiSequenceParser.ADD_GUITAR_NOISES);
		try {
			parser.setMetronomeChannelId(METRONOME);
			parser.setSHeader(from);
			parser.setEHeader(to);
			parser.parse(new Handler(song.countTracks() + 2, list));
		} finally {
			for (int i = 0; i < mute.length; i ++) {
				song.getTrack(i).setMute(mute[i]);
				song.getTrack(i).setSolo(solo[i]);
			}
		}
		this.measures = parser.getPlayedMeasures();
		// notes which end are handled before the ones which start at the same time, and settings before notes
		Collections.sort(list, new Comparator<double[]>() {
			public int compare(double[] a, double[] b) {
				return (a[0] != b[0] ? Double.compare(a[0], b[0]) : order(a) - order(b));
			}

			private int order(double[] event) {
				return (event[1] == NOTE_OFF ? 0 : event[1] == NOTE_ON ? 2 : 1);
			}
		});

		double start = this.getStartTick();
		List<double[]> tempos = new ArrayList<double[]>();
		tempos.add(new double[] { start, 0, 60d / 120 / TGDuration.QUARTER_TIME });
		int count = 0;
		for (double[] event : list) {
			if (event[1] == TEMPO) {
				double[] last = tempos.get(tempos.size() - 1);
				double tick = Math.max(start, event[0]);
				double[] tempo = { tick, last[1] + (tick - last[0]) * last[2], event[4] / 1000000d / TGDuration.QUARTER_TIME };
				if (tick == last[0]) {
					tempos.remove(tempos.size() - 1);
				}
				tempos.add(tempo);
			} else {
				count ++;
			}
		}
		this.tempoTicks = new double[tempos.size()];
		this.tempoTimes = new double[tempos.size()];
		this.tempoSeconds = new double[tempos.size()];
		for (int i = 0; i < tempos.size(); i ++) {
			this.tempoTicks[i] = tempos.get(i)[0];
			this.tempoTimes[i] = tempos.get(i)[1];
			this.tempoSeconds[i] = tempos.get(i)[2];
		}
		this.events = new double[count * SIZE];
		int position = 0;
		for (double[] event : list) {
			if (event[1] != TEMPO) {
				event[0] = this.getTime(event[0]);
				System.arraycopy(event, 0, this.events, position, SIZE);
				position += SIZE;
			}
		}
	}

	private double getStartTick() {
		return (this.measures.isEmpty() ? TGDuration.QUARTER_TIME : this.measures.get(0)[1]);
	}

	public double[] getEvents() {
		return this.events;
	}

	public double getTime(double tick) {
		int i = this.tempoTicks.length - 1;
		while (i > 0 && this.tempoTicks[i] > tick) {
			i --;
		}
		return Math.max(0, this.tempoTimes[i] + (tick - this.tempoTicks[i]) * this.tempoSeconds[i]);
	}

	private double getTick(double time) {
		int i = this.tempoTimes.length - 1;
		while (i > 0 && this.tempoTimes[i] > time) {
			i --;
		}
		return this.tempoTicks[i] + (time - this.tempoTimes[i]) / this.tempoSeconds[i];
	}

	public double getLength() {
		if (this.measures.isEmpty()) {
			return 0;
		}
		long[] last = this.measures.get(this.measures.size() - 1);
		return this.getTime(last[1] + this.song.getMeasureHeader((int) last[0]).getLength());
	}

	/** @return time when this position is played for the first time, 0 if it is never played */
	public double findTime(int measure, long tick) {
		for (long[] played : this.measures) {
			if (played[0] == measure) {
				return this.getTime(played[1] + tick - this.song.getMeasureHeader(measure).getStart());
			}
		}
		return 0;
	}

	/** @return index of the measure played at this time, and position in the song */
	public double[] findPosition(double time) {
		double tick = this.getTick(time) + 0.5;
		for (int i = this.measures.size() - 1; i >= 0; i --) {
			long[] played = this.measures.get(i);
			if (played[1] <= tick || i == 0) {
				TGMeasureHeader header = this.song.getMeasureHeader((int) played[0]);
				double position = Math.max(0, Math.min(header.getLength() - 1, tick - played[1]));
				return new double[] { played[0], header.getStart() + position };
			}
		}
		return null;
	}

	private static class Handler extends MidiSequenceHandler {

		private final List<double[]> list;

		private Handler(int tracks, List<double[]> list) {
			super(tracks);
			this.list = list;
		}

		private void add(double tick, int type, int track, int channel, int first, int second, int voice) {
			this.list.add(new double[] { tick, type, channel == METRONOME ? 0 : track, channel, first, second, voice });
		}

		public void addNoteOn(long tick, int track, int channel, int note, int velocity, int voice, boolean bendMode) {
			this.add(tick, NOTE_ON, track, channel, note, velocity, bendMode ? voice : -1);
		}

		public void addNoteOff(long tick, int track, int channel, int note, int velocity, int voice, boolean bendMode) {
			this.add(tick, NOTE_OFF, track, channel, note, velocity, bendMode ? voice : -1);
		}

		public void addPitchBend(long tick, int track, int channel, int value, int voice, boolean bendMode) {
			this.add(tick, BEND, track, channel, value, 0, bendMode ? voice : -1);
		}

		public void addControlChange(long tick, int track, int channel, int controller, int value) {
			this.add(tick, CONTROL, track, channel, controller, value, -1);
		}

		public void addProgramChange(long tick, int track, int channel, int instrument) {
			this.add(tick, PROGRAM, track, channel, instrument, 0, -1);
		}

		public void addTempoInUSQ(long tick, int track, int usq) {
			this.add(tick, TEMPO, track, 0, usq, 0, -1);
		}

		public void addTrackName(long tick, int track, String name) {
		}

		public void addTimeSignature(long tick, int track, TGTimeSignature ts) {
		}

		public void notifyFinish() {
		}
	}
}
