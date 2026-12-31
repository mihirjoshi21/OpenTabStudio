package app.tuxguitar.app.tools.input;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/** Notes of a chord are never received exactly at the same time: groups the ones which are close */
public class TGChordCollector {

	public interface Listener {
		/** @param channels midi channel of each pitch, from 0 */
		void onChord(int[] pitches, int[] channels);
	}

	private final Listener listener;
	private final long delay;
	private final ScheduledExecutorService executor;
	private List<int[]> notes = new ArrayList<int[]>();

	/** @param delay maximum time between the first note and the last one, in milliseconds */
	public TGChordCollector(Listener listener, long delay) {
		this.listener = listener;
		this.delay = delay;
		this.executor = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
			public Thread newThread(Runnable runnable) {
				Thread thread = new Thread(runnable, "midi-input");
				thread.setDaemon(true);
				return thread;
			}
		});
	}

	public synchronized void addNote(int pitch, int channel) {
		if (this.executor.isShutdown()) {
			return;
		}
		if (this.notes.isEmpty()) {
			this.executor.schedule(new Runnable() {
				public void run() {
					TGChordCollector.this.flush();
				}
			}, this.delay, TimeUnit.MILLISECONDS);
		}
		this.notes.add(new int[] {pitch, channel});
	}

	private void flush() {
		List<int[]> chord;
		synchronized (this) {
			chord = this.notes;
			this.notes = new ArrayList<int[]>();
		}
		int[] pitches = new int[chord.size()];
		int[] channels = new int[chord.size()];
		for (int i = 0; i < pitches.length; i++) {
			pitches[i] = chord.get(i)[0];
			channels[i] = chord.get(i)[1];
		}
		this.listener.onChord(pitches, channels);
	}

	public synchronized void close() {
		this.executor.shutdownNow();
		this.notes.clear();
	}
}
