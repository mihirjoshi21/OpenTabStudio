import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Text;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.tools.audio.TGAudioData;
import app.tuxguitar.app.tools.audio.TGAudioPlayer;
import app.tuxguitar.app.tools.audio.TGSyncPointList;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.song.TGSetAudioTrackAction;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSyncPoint;

/** audio track: files are decoded, played at the same time as the score, and synchronized in the dialog */
public class AudioScenario {

	private static final int RATE = 44100;
	private static final double QUARTER = 2000 / 3d;	// ms, tempo of the recording is 90
	private static final double START = 500;

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), AudioScenario::run);
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static MidiPlayer midi() {
		return TuxGuitar.getInstance().getPlayer();
	}

	private static TGAudioPlayer audio() {
		return TGAudioPlayer.getInstance(TuxGuitar.getInstance().getContext());
	}

	/** a short sound for each quarter */
	private static byte[] recording() throws Exception {
		byte[] bytes = new byte[RATE * 40 * 2];
		for (int i = 0; i < bytes.length / 2; i++) {
			double time = i * 1000d / RATE - START;
			double phase = (time < 0 ? QUARTER : time % QUARTER);
			int sample = (int) (4000 * Math.exp(-phase / 30) * Math.sin(2 * Math.PI * 880 * i / RATE));
			bytes[2 * i] = (byte) sample;
			bytes[2 * i + 1] = (byte) (sample >> 8);
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
		AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(bytes), format, bytes.length / 2), AudioFileFormat.Type.WAVE, out);
		return out.toByteArray();
	}

	private static void decode(AppDriver app, String name) throws Exception {
		byte[] file = Files.readAllBytes(new File(System.getProperty("e2e.files"), name).toPath());
		TGAudioData data = audio().getData(file);
		app.check(name + " is supported", data != null);
		int count = 0;
		int second = Math.round(data.getFrameRate());
		for (int i = second / 2 + 1; i < second * 3 / 2; i++) {
			if (data.getSample(i - 1, 0) < 0 && data.getSample(i, 0) >= 0) count++;
		}
		app.check(name + " is decoded: " + count + " Hz, " + Math.round(data.getDuration()) + " ms", Math.abs(count - 440) <= 2 && Math.abs(data.getDuration() - 2000) < 100);
	}

	/** plays the song, and compares positions of the audio track and of the score */
	private static void play(AppDriver app, String label, int percent) {
		midi().getMode().setSimplePercent(percent);
		midi().getMode().reset();
		app.click(text("transport"), text("transport.start"));
		app.check(label + ": audio track is played", app.eventually(() -> audio().getTime() != null));
		app.pause(800);
		double max = 0;
		long clock = System.nanoTime();
		Double first = midi().getAudioTime();
		long firstTick = midi().getTickPosition();
		for (int i = 0; i < 60; i++) {
			app.pause(50);
			Double played = audio().getTime();
			Double expected = midi().getAudioTime();
			max = Math.max(max, played == null || expected == null ? 10000 : Math.abs(played - expected));
		}
		double elapsed = (System.nanoTime() - clock) / 1000000d;
		double speed = (midi().getAudioTime() - first) / elapsed;
		double tempo = (midi().getTickPosition() - firstTick) / 960d / elapsed * 60000;
		app.check(label + ": greatest difference with the score is " + Math.round(max) + " ms", max < 60);
		app.check(label + ": speed is " + Math.round(speed * 100) + "%", Math.abs(speed * 100 - percent) < 3);
		app.check(label + ": tempo of the recording: " + Math.round(tempo), Math.abs(tempo - 0.9 * percent) < 3);
		app.click(text("transport"), text("transport.stop"));
		app.check(label + ": stopped", app.eventually(() -> audio().getTime() == null && !midi().isRunning()));
	}

	public static void run(AppDriver app) throws Exception {
		decode(app, "tone.mp3");
		decode(app, "tone.ogg");
		app.check("other files are refused", audio().getData("text".getBytes()) == null);

		TGSyncPointList points = new TGSyncPointList();
		points.set(0, new TGSyncPoint(0, 0, START));
		points.set(2, new TGSyncPoint(0, 0, START + 8 * QUARTER));
		TGActionProcessor action = new TGActionProcessor(TuxGuitar.getInstance().getContext(), TGSetAudioTrackAction.NAME);
		action.setAttribute(TGSetAudioTrackAction.ATTRIBUTE_AUDIO_TRACK, new TGAudioTrack("recording.wav", recording(), true, 80));
		action.setAttribute(TGSetAudioTrackAction.ATTRIBUTE_SYNC_POINTS, points.getPoints());
		action.process();
		app.check("audio track is set", app.eventually(() -> app.song().getAudioTrack() != null && app.song().getMeasureHeader(2).getSyncPoints().size() == 1));

		// silent
		int volume = midi().getVolume();
		midi().setVolume(0);
		play(app, "normal speed", 100);
		play(app, "half speed", 50);
		midi().getMode().setSimplePercent(100);
		midi().getMode().reset();
		midi().setVolume(volume);

		dialog(app);
	}

	private static void dialog(AppDriver app) throws Exception {
		app.click(text("track"), text("audio-track"));
		Shell dialog = app.waitForDialog(text("audio-track"));
		app.check("dialog: points", app.ui(() -> AppDriver.controls(dialog, org.eclipse.swt.widgets.List.class).get(0).getItemCount()) == 2);
		app.ui(() -> {
			org.eclipse.swt.widgets.List list = AppDriver.controls(dialog, org.eclipse.swt.widgets.List.class).get(0);
			list.setSelection(1);
			list.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		app.check("dialog: selected point", app.ui(() -> AppDriver.controls(dialog, Text.class).get(0).getText()).equals(TGSyncPointList.formatTime(START + 8 * QUARTER)));
		app.capture(dialog, "01-dialog");

		// a point is typed
		app.ui(() -> {
			List<Spinner> spinners = AppDriver.controls(dialog, Spinner.class);
			spinners.get(1).setSelection(5);
			AppDriver.controls(dialog, Text.class).get(0).setText("0:11.200");
			return null;
		});
		app.clickButton(dialog, text("audio-track.set-point"));

		// other points are tapped
		app.ui(() -> {
			AppDriver.controls(dialog, Spinner.class).get(1).setSelection(6);
			return null;
		});
		app.clickButton(dialog, text("audio-track.listen"));
		app.check("dialog: file is played", app.eventually(() -> audio().getTime() != null && audio().getTime() > 11300));
		app.clickButton(dialog, text("audio-track.tap"));
		app.pause(500);
		app.clickButton(dialog, text("audio-track.tap"));
		app.capture(dialog, "02-tap");
		app.clickButton(dialog, text("audio-track.stop"));
		app.check("dialog: stopped", app.eventually(() -> audio().getTime() == null));
		app.clickButton(dialog, text("ok"));
		app.check("dialog: typed point", app.eventually(() -> time(app, 5) == 11200));
		app.check("dialog: tapped points", time(app, 6) > 11200 && time(app, 7) > time(app, 6) + 500 && time(app, 7) < time(app, 6) + 2000);
		app.click(text("edit"), text("edit.undo"));
		app.check("undo", app.eventually(() -> time(app, 5) < 0 && app.song().getAudioTrack() != null));
		app.click(text("edit"), text("edit.redo"));
		app.check("redo", app.eventually(() -> time(app, 5) == 11200));

		app.click(text("track"), text("audio-track"));
		Shell again = app.waitForDialog(text("audio-track"));
		app.clickButton(again, text("audio-track.remove"));
		app.clickButton(again, text("ok"));
		app.check("audio track is removed", app.eventually(() -> app.song().getAudioTrack() == null));
	}

	private static double time(AppDriver app, int measure) {
		List<TGSyncPoint> points = app.song().getMeasureHeader(measure - 1).getSyncPoints();
		return (points.isEmpty() ? -1 : points.get(0).getTime());
	}
}
