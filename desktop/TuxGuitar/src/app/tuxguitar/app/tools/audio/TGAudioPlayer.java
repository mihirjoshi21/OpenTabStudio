package app.tuxguitar.app.tools.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

import app.tuxguitar.document.TGDocumentManager;
import app.tuxguitar.editor.TGEditorManager;
import app.tuxguitar.editor.event.TGUpdateEvent;
import app.tuxguitar.event.TGEvent;
import app.tuxguitar.event.TGEventListener;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.base.MidiPlayerEvent;
import app.tuxguitar.player.base.MidiPlayerMode;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.singleton.TGSingletonFactory;
import app.tuxguitar.util.singleton.TGSingletonUtil;

/** Plays the audio track of the song: it follows the position of the MIDI player */
public class TGAudioPlayer implements TGEventListener {

	private static final double BUFFER = 0.08;		// seconds
	private static final long WAIT = 5;

	private final TGContext context;
	private byte[] file;			// last decoded file
	private TGAudioData data;		// null if this file cannot be decoded
	private volatile Thread thread;
	private volatile Double time;
	private volatile boolean preview;

	private TGAudioPlayer(TGContext context) {
		this.context = context;
		MidiPlayer.getInstance(context).addListener(this);
		TGEditorManager.getInstance(context).addUpdateListener(this);
	}

	public void processEvent(TGEvent event) {
		if (MidiPlayerEvent.EVENT_TYPE.equals(event.getEventType())) {
			Integer type = event.getAttribute(MidiPlayerEvent.PROPERTY_NOTIFICATION_TYPE);
			if (type == MidiPlayerEvent.NOTIFY_STARTED) {
				this.stopPreview();
				this.play();
			}
		} else if (TGUpdateEvent.EVENT_TYPE.equals(event.getEventType())) {
			Integer type = event.getAttribute(TGUpdateEvent.PROPERTY_UPDATE_MODE);
			if (type == TGUpdateEvent.SONG_LOADED || type == TGUpdateEvent.SONG_UPDATED) {
				this.prepare();
			}
		}
	}

	private TGAudioTrack getTrack() {
		TGSong song = TGDocumentManager.getInstance(this.context).getSong();
		return (song == null ? null : song.getAudioTrack());
	}

	/** decodes the file before it is needed */
	private void prepare() {
		final TGAudioTrack track = this.getTrack();
		if (track != null) {
			this.start(new Runnable() {
				public void run() {
					TGAudioPlayer.this.getData(track.getData());
				}
			});
		}
	}

	private Thread start(Runnable runnable) {
		Thread thread = new Thread(runnable, "audio-track");
		thread.setDaemon(true);
		thread.start();
		return thread;
	}

	/** @return null if this file is not supported */
	public synchronized TGAudioData getData(byte[] file) {
		if (this.file != file) {
			this.file = file;
			this.data = null;
			try {
				this.data = TGAudioData.decode(file);
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
		return this.data;
	}

	/** position of the audio track which is played, in ms. Null if nothing is played */
	public Double getTime() {
		return this.time;
	}

	private synchronized void play() {
		final TGAudioTrack track = this.getTrack();
		if (track != null && track.isEnabled()) {
			this.thread = this.start(new Runnable() {
				public void run() {
					TGAudioData data = TGAudioPlayer.this.getData(track.getData());
					if (data != null) {
						TGAudioPlayer.this.follow(data);
					}
				}
			});
		}
	}

	private void follow(TGAudioData data) {
		MidiPlayer player = MidiPlayer.getInstance(this.context);
		TGAudioStretcher stretcher = new TGAudioStretcher(data);
		double framesPerMs = data.getFrameRate() / 1000d;
		try (Output output = new Output(data)) {
			while (player.isRunning() && this.thread == Thread.currentThread()) {
				Double playerTime = player.getAudioTime();
				if (playerTime == null) {
					// count down, or change of position
					this.time = null;
					sleep();
					continue;
				}
				TGAudioTrack track = this.getTrack();
				double speed = player.getMode().getCurrentPercent() / (double) MidiPlayerMode.SIMPLE_DEFAULT_TEMPO_PERCENT;
				double latency = output.getLatency() * speed;
				double volume = (track == null ? 0 : track.getVolume() / (double) TGAudioTrack.MAX_VOLUME) * player.getVolume() / MidiPlayer.MAX_VOLUME;
				stretcher.read(playerTime * framesPerMs + latency, speed, output.samples);
				this.time = (stretcher.getPosition() - stretcher.getHop() * speed - latency) / framesPerMs;
				output.write(volume);
			}
		} catch (LineUnavailableException e) {
			e.printStackTrace();
		} finally {
			if (this.thread == Thread.currentThread()) {
				this.time = null;
			}
		}
	}

	/** plays the file alone */
	public synchronized void startPreview(final TGAudioData data, final double from) {
		this.preview = true;
		this.thread = this.start(new Runnable() {
			public void run() {
				TGAudioPlayer.this.preview(data, from);
			}
		});
	}

	public void stopPreview() {
		this.preview = false;
	}

	public boolean isPreview() {
		return this.preview;
	}

	private void preview(TGAudioData data, double from) {
		TGAudioStretcher stretcher = new TGAudioStretcher(data);
		double framesPerMs = data.getFrameRate() / 1000d;
		double frame = from * framesPerMs;
		try (Output output = new Output(data)) {
			while (this.preview && this.thread == Thread.currentThread() && frame < data.getFrameCount()) {
				this.time = Math.max(from, (frame - output.getLatency()) / framesPerMs);
				stretcher.read(frame, 1, output.samples);
				frame += stretcher.getHop();
				output.write(1);
			}
		} catch (LineUnavailableException e) {
			e.printStackTrace();
		} finally {
			if (this.thread == Thread.currentThread()) {
				this.time = null;
				this.preview = false;
			}
		}
	}

	private static void sleep() {
		try {
			Thread.sleep(WAIT);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static class Output implements AutoCloseable {

		private final SourceDataLine line;
		private final short[] samples;
		private final byte[] bytes;
		private long written;

		private Output(TGAudioData data) throws LineUnavailableException {
			AudioFormat format = new AudioFormat(data.getFrameRate(), 16, data.getChannels(), true, false);
			try {
				this.line = AudioSystem.getSourceDataLine(format);
			} catch (IllegalArgumentException e) {	// no sound card
				throw new LineUnavailableException(e.getMessage());
			}
			this.line.open(format, (int) (BUFFER * data.getFrameRate()) * format.getFrameSize());
			this.line.start();
			this.samples = new short[new TGAudioStretcher(data).getHop() * data.getChannels()];
			this.bytes = new byte[this.samples.length * 2];
		}

		/** frames which are written, but not heard yet */
		private double getLatency() {
			return Math.max(0, this.written - this.line.getLongFramePosition());
		}

		private void write(double volume) {
			for (int i = 0; i < this.samples.length; i++) {
				int sample = (int) Math.round(this.samples[i] * volume);
				this.bytes[2 * i] = (byte) sample;
				this.bytes[2 * i + 1] = (byte) (sample >> 8);
			}
			this.written += this.line.write(this.bytes, 0, this.bytes.length) / this.line.getFormat().getFrameSize();
		}

		public void close() {
			this.line.stop();
			this.line.flush();
			this.line.close();
		}
	}

	public static TGAudioPlayer getInstance(TGContext context) {
		return TGSingletonUtil.getInstance(context, TGAudioPlayer.class.getName(), new TGSingletonFactory<TGAudioPlayer>() {
			public TGAudioPlayer createInstance(TGContext context) {
				return new TGAudioPlayer(context);
			}
		});
	}
}
