import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;


import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Scale;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.transport.TGTransport;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.synth.TGSynthAudioSettings;
import app.tuxguitar.io.synth.TGSynthSongWriter;
import app.tuxguitar.player.base.MidiChannel;
import app.tuxguitar.player.base.MidiOutputPort;
import app.tuxguitar.player.base.MidiOutputPortProvider;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.base.MidiSynthesizer;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;

/** tools used to practice: loop, speed, selection, metronome. Notes are recorded instead of being played */
public class PracticeScenario {

	private static final List<Played> PLAYED = Collections.synchronizedList(new ArrayList<Played>());

	private static class Played {
		private final long time = System.nanoTime() / 1000000;
		private final int channel;
		private final String type;
		private final int key;
		private final int value;

		private String port;

		private Played(int channel, String type, int key, int value, String port) {
			this(channel, type, key, value);
			this.port = port;
		}

		private Played(int channel, String type, int key, int value) {
			this.channel = channel;
			this.type = type;
			this.key = key;
			this.value = value;
		}
	}

	/** remembers what it receives */
	private static class Recorder implements MidiOutputPort, MidiSynthesizer {
		private final String key;
		private Recorder(String key) {
			this.key = key;
		}
		public MidiSynthesizer getSynthesizer() {
			return this;
		}
		public void open() {}
		public void close() {}
		public void check() {}
		public String getKey() {
			return this.key;
		}
		public String getName() {
			return this.key + " name";
		}
		public boolean isBusy() {
			return false;
		}
		public boolean isChannelOpen(MidiChannel channel) {
			return true;
		}
		public void closeChannel(MidiChannel channel) {}
		public MidiChannel openChannel(final int channelId) {
			return new MidiChannel() {
				public void sendParameter(String key, String value) {}
				public void sendNoteOn(int key, int velocity, int voice, boolean bendMode) {
					PLAYED.add(new Played(channelId, "on", key, velocity, Recorder.this.key));
				}
				public void sendNoteOff(int key, int velocity, int voice, boolean bendMode) {
					PLAYED.add(new Played(channelId, "off", key, velocity));
				}
				public void sendAllNotesOff() {
					PLAYED.add(new Played(channelId, "alloff", 0, 0));
				}
				public void sendPitchBend(int value, int voice, boolean bendMode) {}
				public void sendProgramChange(int value) {}
				public void sendControlChange(int controller, int value) {
					PLAYED.add(new Played(channelId, "cc", controller, value));
				}
			};
		}
	}

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app, new File(args[1])));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static MidiPlayer player() {
		return TuxGuitar.getInstance().getPlayer();
	}

	private static boolean isMetronome(Played played) {
		return (played.channel == MidiPlayer.METRONOME_CHANNEL_ID);
	}

	private static List<Played> notes(String type, boolean metronome) {
		List<Played> notes = new ArrayList<Played>();
		synchronized (PLAYED) {
			for (Played played : PLAYED) {
				if (played.type.equals(type) && isMetronome(played) == metronome) notes.add(played);
			}
		}
		return notes;
	}

	private static List<Integer> keys() {
		List<Integer> keys = new ArrayList<Integer>();
		for (Played played : notes("on", false)) keys.add(played.key);
		return keys;
	}

	private static void play(AppDriver app) {
		PLAYED.clear();
		app.click(text("transport"), text("transport.start"));
	}

	private static void stop(AppDriver app) {
		if (player().isRunning()) app.click(text("transport"), text("transport.stop"));
		app.waitFor("player stopped", () -> !player().isRunning());
		app.pause(200);
	}

	private static Combo speed(AppDriver app) {
		return app.ui(() -> {
			for (Combo combo : AppDriver.controls(app.shell(), Combo.class)) {
				if (combo.getText().endsWith("%")) return combo;
			}
			return null;
		});
	}

	private static void selectSpeed(AppDriver app, String label) {
		Combo combo = speed(app);
		app.ui(() -> {
			combo.setText(label);
			combo.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		app.pause(200);
	}

	private static void selection(AppDriver app) {
		// measure 1: open string 2, then 2nd fret, then string 3
		app.select(app.beat(1, 1, 2), app.beat(1, 1, 3));
		play(app);
		app.waitFor("end of selection", () -> !player().isRunning() && !notes("on", false).isEmpty());
		List<Integer> keys = keys();
		app.check("selection: only two notes are played " + keys, keys.size() == 2);
		play(app);
		app.waitFor("end of selection", () -> !player().isRunning() && !notes("on", false).isEmpty());
		app.check("selection: same notes the second time", keys().equals(keys));

		app.click(text("transport"), text("transport.loop"));
		app.check("loop: menu is checked", app.isChecked(text("transport"), text("transport.loop")));
		app.capture("01-loop");
		play(app);
		app.check("loop: selection is repeated", app.eventually(() -> keys().size() >= 7));
		List<Integer> looped = keys();
		boolean same = true;
		for (int i = 0; i < 6; i++) same &= looped.get(i).equals(keys.get(i % 2));
		app.check("loop: only selected notes are played " + looped, same);
		app.click(text("transport"), text("transport.loop"));
		app.check("loop: stops at the end when it is switched off", app.eventually(() -> !player().isRunning()));

		// whole song
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		app.click(text("transport"), text("transport.loop"));
		app.check("loop: no range without a selection", player().getMode().isLoop() && player().getMode().getLoopSHeader() == -1);
		app.click(text("transport"), text("transport.loop"));
	}

	private static long interval(int first) {
		List<Played> notes = notes("on", false);
		return notes.get(first + 1).time - notes.get(first).time;
	}

	private static void changeSpeed(AppDriver app) {
		app.check("speed: 100 % is displayed", app.ui(() -> speed(app).getText()).equals("100%"));
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		play(app);
		app.waitFor("two notes", () -> keys().size() >= 2);
		long normal = interval(0);
		selectSpeed(app, "50%");
		int size = keys().size();
		app.check("speed: still playing", player().isRunning());
		app.waitFor("next notes", () -> keys().size() >= size + 2);
		long slow = interval(size);
		app.check("speed: twice slower while playing, " + normal + " then " + slow + " ms", Math.abs(slow - 2 * normal) < 80);
		app.click(text("transport"), text("transport.speed-increase"));
		app.check("speed: menu", player().getMode().getCurrentPercent() == 55 && app.eventually(() -> app.ui(() -> speed(app).getText()).equals("55%")));
		app.click(text("transport"), text("transport.speed-decrease"));
		app.click(text("transport"), text("transport.speed-decrease"));
		app.check("speed: menu, slower", player().getMode().getCurrentPercent() == 45);
		app.check("speed: still playing after several changes", player().isRunning());
		stop(app);
		app.capture("02-speed");
		selectSpeed(app, "100%");
	}

	private static void moveScale(AppDriver app, String tip, int value) {
		app.ui(() -> {
			for (Scale scale : AppDriver.controls(app.shell(), Scale.class)) {
				if (scale.getMaximum() == (tip.equals("metronome") ? 100 : MidiPlayer.MAX_VOLUME)) {
					scale.setSelection(value);
					scale.notifyListeners(SWT.Selection, new Event());
					return null;
				}
			}
			throw new IllegalArgumentException("no scale " + tip);
		});
	}

	private static void volumes(AppDriver app) {
		int percussion = player().getPercussionChannelId();
		if (percussion != MidiPlayer.METRONOME_CHANNEL_ID) {
			player().getSongManager().removeChannel(app.song(), player().getSongManager().getChannel(app.song(), percussion));
		}
		app.check("metronome: song has no percussion track", player().getPercussionChannelId() == MidiPlayer.METRONOME_CHANNEL_ID);
		app.click(text("transport"), text("transport.metronome"));
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		play(app);
		app.check("metronome: played without percussion track", app.eventually(() -> notes("on", true).size() >= 2));
		int before = notes("on", true).get(0).value;
		moveScale(app, "metronome", 30);
		app.waitFor("metronome volume", () -> player().getMetronomeVolume() == 30);
		int size = notes("on", true).size();
		app.waitFor("next click", () -> notes("on", true).size() > size + 1);
		int after = notes("on", true).get(size + 1).value;
		app.check("metronome: volume is changed while playing, " + before + " then " + after, before == 95 && after == 38);

		PLAYED.clear();
		moveScale(app, "master", 5);
		app.check("master: volume of channels is changed while playing", app.eventually(() -> notes("cc", false).stream().anyMatch(cc -> cc.key == 7 && cc.value == 63)));
		stop(app);
		app.capture("03-volumes");
		app.click(text("transport"), text("transport.metronome"));
		moveScale(app, "master", 10);
		moveScale(app, "metronome", 75);
		app.waitFor("master volume", () -> player().getVolume() == 10 && player().getMetronomeVolume() == 75);
	}

	/** issue 77: preview of a note, played when it is selected, stopped the first note of the song */
	private static void firstNote(AppDriver app) {
		int missing = 0;
		for (int i = 0; i < 12; i++) {
			app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
			player().playBeat(app.beat(1, 1, 1));
			app.pause(20 + 35 * i);
			play(app);
			app.waitFor("two notes", () -> keys().size() >= 2 && notes("on", false).size() >= 2);
			List<Played> all = new ArrayList<Played>(PLAYED);
			List<Played> on = notes("on", false);
			Played first = on.get(0);
			long end = on.get(1).time;
			for (Played played : all) {
				boolean off = (played.type.equals("alloff") || (played.type.equals("off") && played.key == first.key));
				if (off && all.indexOf(played) > all.indexOf(first) && played.time < end - 60) {
					missing++;
					break;
				}
			}
			stop(app);
		}
		app.check("first note: never stopped too early, " + missing + " of 12", missing == 0);
	}

	private static void tapTempo(AppDriver app) {
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		app.click(text("composition"), text("composition.tempo"));
		Shell dialog = app.waitForDialog(text("composition.tempo"));
		for (int i = 0; i < 6; i++) {
			long start = System.nanoTime();
			app.ui(() -> {
				for (Button button : AppDriver.controls(dialog, Button.class)) {
					if (button.getText().equals(text("composition.tempo.tap"))) button.notifyListeners(SWT.Selection, new Event());
				}
				return null;
			});
			app.pause(Math.max(1, 400 - (System.nanoTime() - start) / 1000000));
		}
		int tempo = app.ui(() -> AppDriver.controls(dialog, Spinner.class).get(0).getSelection());
		app.check("tap: about 150, " + tempo, Math.abs(tempo - 15000) < 500);
		app.capture(dialog, "04-tap");
		app.clickButton(dialog, text("cancel"));
	}

	private static void severalTracks(AppDriver app) throws Exception {
		player().addOutputPortProvider(new MidiOutputPortProvider() {
			public List<MidiOutputPort> listPorts() {
				return Arrays.asList(new Recorder("recorder"), new Recorder("second"));
			}
			public void closeAll() {}
		});
		app.click(text("track"), text("track.add"));
		app.waitFor("second track", () -> app.song().countTracks() == 2);
		// eighths in second track, on another output
		app.ui(() -> {
			TGSongManager manager = player().getSongManager();
			TGMeasure measure = app.measure(2, 1);
			while (measure.countBeats() > 0) measure.removeBeat(measure.getBeat(0));
			for (int i = 0; i < 8; i++) {
				TGBeat beat = manager.getFactory().newBeat();
				beat.setPreciseStart(measure.getPreciseStart() + i * TGDuration.toPreciseTime(TGDuration.QUARTER_TIME / 2));
				beat.getVoice(0).setEmpty(false);
				beat.getVoice(0).getDuration().setValue(TGDuration.EIGHTH);
				TGNote note = manager.getFactory().newNote();
				note.setString(1);
				note.setValue(10 + i);
				beat.getVoice(0).addNote(note);
				measure.addBeat(beat);
			}
			TuxGuitar.getInstance().getEditorManager().updateSong();
			return null;
		});
		app.click(text("view"), text("view.show-instruments"));
		Shell dialog = app.waitForDialog(text("instruments.dialog-title"));
		int channel = app.song().getTrack(1).getChannelId();
		app.ui(() -> {
			Combo last = null;
			for (Combo combo : AppDriver.controls(dialog, Combo.class)) {
				if (Arrays.asList(combo.getItems()).contains("second name")) last = combo;
			}
			last.setText("second name");
			last.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		app.check("output: stored in the instrument of the second track", MidiPlayer.getOutputPortKey(player().getSongManager().getChannel(app.song(), channel)).equals("second"));
		app.capture(dialog, "05-instruments");
		app.ui(() -> {
			dialog.close();
			return null;
		});
		app.click(text("view"), text("view.layout.multitrack"));
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		selectSpeed(app, "50%");
		play(app);
		app.waitFor("notes of both tracks", () -> notes("on", false).size() >= 6);
		boolean routed = true;
		for (Played note : notes("on", false)) routed &= note.port.equals(note.channel == channel ? "second" : "recorder");
		app.check("output: each track uses its own one", routed && notes("on", false).stream().anyMatch(note -> note.channel == channel));
		TGBeat line = TGTransport.getInstance(TuxGuitar.getInstance().getContext()).getCache().getLineBeat();
		app.check("playback line: there is one", line != null);
		app.capture("06-playback-line");
		app.waitFor("playback line goes on", () -> {	// the picture can take less time than a beat
			TGBeat next = TGTransport.getInstance(TuxGuitar.getInstance().getContext()).getCache().getLineBeat();
			return next != null && next != line;
		});
		app.check("playback line: goes on", true);
		stop(app);
		app.click(text("transport"), text("transport.playback-line"));
		play(app);
		app.waitFor("notes", () -> notes("on", false).size() >= 4);
		app.check("playback line: hidden", TGTransport.getInstance(TuxGuitar.getInstance().getContext()).getCache().getLineBeat() == null);
		stop(app);
		app.click(text("transport"), text("transport.playback-line"));
		selectSpeed(app, "100%");
	}

	private static double[] export(AppDriver app, File output, boolean metronome, boolean countIn) throws Exception {
		File file = new File(output, "export-" + metronome + "-" + countIn + ".wav");
		TGSynthAudioSettings settings = new TGSynthAudioSettings();
		settings.setMetronome(metronome);
		settings.setCountIn(countIn);
		TGSongStreamContext context = new TGSongStreamContext();
		context.setAttribute(TGSynthAudioSettings.class.getName(), settings);
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setContext(context);
		handle.setSong(app.song());
		handle.setFactory(new TGFactory());
		try (FileOutputStream stream = new FileOutputStream(file)) {
			handle.setOutputStream(stream);
			new TGSynthSongWriter(TuxGuitar.getInstance().getContext()).write(handle);
		}
		// energy of the first two seconds, and duration
		try (AudioInputStream stream = AudioSystem.getAudioInputStream(file)) {
			byte[] bytes = stream.readAllBytes();
			double energy = 0;
			for (int i = 0; i < 2 * 44100 * 4; i += 4) {
				double sample = (short) ((bytes[i] & 0xff) | (bytes[i + 1] << 8));
				energy += sample * sample;
			}
			return new double[] {Math.sqrt(energy / 88200), bytes.length / 4 / 44100d};
		}
	}

	private static void audioExport(AppDriver app, File output) throws Exception {
		double[] normal = export(app, output, false, false);
		double[] metronome = export(app, output, true, false);
		double[] countIn = export(app, output, false, true);
		app.check("audio export: metronome is heard, " + normal[0] + " then " + metronome[0], normal[0] > 1 && metronome[0] > normal[0] * 1.01);
		app.check("audio export: same duration", Math.abs(normal[1] - metronome[1]) < 1);
		app.check("audio export: count in is one measure longer, " + normal[1] + " then " + countIn[1], Math.abs(countIn[1] - normal[1] - 2) < 0.1);
		app.check("audio export: count in is heard, " + countIn[0], countIn[0] > 1);
	}

	public static void run(AppDriver app, File output) throws Exception {
		player().loadOutputPort(new Recorder("recorder"));
		player().resetChannels();
		selection(app);
		changeSpeed(app);
		volumes(app);
		firstNote(app);
		tapTempo(app);
		audioExport(app, output);
		severalTracks(app);
	}
}
