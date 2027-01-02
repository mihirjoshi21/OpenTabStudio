import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Scale;
import org.eclipse.swt.widgets.Shell;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.file.TGReadURLAction;
import app.tuxguitar.app.action.impl.file.TGWriteFileAction;
import app.tuxguitar.app.document.TGDocumentListManager;
import app.tuxguitar.app.view.dialog.effects.TGEffectsDialog;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.io.synth.TGSynthAudioSettings;
import app.tuxguitar.io.synth.TGSynthRenderer;
import app.tuxguitar.midi.synth.TGSynthesizer;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.util.TGContext;

/** amplifier and pedals: changed in their window while the song is played, saved in the song, and heard in exported sounds */
public class EffectsScenario {

	private static final int BYTES_PER_SECOND = 44100 * 4;

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app, new File(args[1])));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static TGContext context() {
		return TuxGuitar.getInstance().getContext();
	}

	private static MidiPlayer midi() {
		return TuxGuitar.getInstance().getPlayer();
	}

	private static TGChannel channel(AppDriver app, int track) {
		return TuxGuitar.getInstance().getSongManager().getChannel(app.song(), app.song().getTrack(track - 1).getChannelId());
	}

	private static TGEffectSettings settings(AppDriver app, int track) {
		return TGEffectSettings.get(channel(app, track));
	}

	private static byte[] export(AppDriver app) throws Exception {
		TGSynthRenderer renderer = new TGSynthRenderer(context(), app.song(), new TGSynthAudioSettings());
		renderer.render();
		return renderer.getAudio();
	}

	private static double loudness(byte[] audio, int from, int to) {
		double sum = 0;
		for (int i = from; i + 1 < to; i += 2) {
			double value = ((audio[i] & 0xff) | (audio[i + 1] << 8)) / 32768d;
			sum += value * value;
		}
		return 10 * Math.log10(sum / ((to - from) / 2) + 1e-12);
	}

	private static void choose(AppDriver app, Shell dialog, int index, String item) {
		app.ui(() -> {
			Combo combo = AppDriver.controls(dialog, Combo.class).get(index);
			if (combo.indexOf(item) < 0) {
				throw new IllegalArgumentException("no " + item);
			}
			combo.select(combo.indexOf(item));
			combo.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		app.pause(300);
	}

	private static void toggle(AppDriver app, Shell dialog, String label) {
		app.ui(() -> {
			for (Button button : AppDriver.controls(dialog, Button.class)) {
				if (button.getText().equals(label)) {
					button.setSelection(!button.getSelection());
					button.notifyListeners(SWT.Selection, new Event());
					return null;
				}
			}
			throw new IllegalArgumentException("no " + label);
		});
		app.pause(300);
	}

	private static boolean hasText(AppDriver app, Shell dialog, String text) {
		return app.ui(() -> AppDriver.controls(dialog, Label.class).stream().anyMatch(label -> label.isVisible() && label.getText().contains(text)));
	}

	private static File response(File output) throws Exception {
		byte[] bytes = new byte[4410 * 2];
		for (int i = 0; i < bytes.length / 2; i++) {
			int sample = (int) (20000 * Math.exp(-i / 300d) * Math.cos(i * 0.08));
			bytes[2 * i] = (byte) sample;
			bytes[2 * i + 1] = (byte) (sample >> 8);
		}
		File file = new File(output, "My cabinet.wav");
		AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(bytes), new AudioFormat(44100, 16, 1, true, false), bytes.length / 2), AudioFileFormat.Type.WAVE, file);
		return file;
	}

	public static void run(AppDriver app, File output) throws Exception {
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		byte[] dry = export(app);
		app.check("no effects at first", TGEffectSettings.getText(channel(app, 1)) == null);
		app.check("the usual output is the synthesizer", midi().getOutputPort().getKey().equals("tuxguitar-synth.port"));
		TGSynthesizer synthesizer = (TGSynthesizer) midi().getOutputPort().getSynthesizer();

		// window, preset
		app.click(text("track"), text("amp-effects.menu"));
		String title = text("amp-effects") + " - " + channel(app, 1).getName();
		Shell dialog = app.waitForDialog(title);
		app.capture(dialog, "01-effects-off");
		choose(app, dialog, 0, text("amp-effects.group.drive") + ": " + text("amp-effects.preset.rock"));
		app.check("preset is in the song", app.eventually(() -> settings(app, 1).getPreset().equals("rock") && settings(app, 1).isOn("drive")));
		app.check("song is modified", app.eventually(() -> TGDocumentListManager.getInstance(context()).findCurrentDocument().isUnsaved()));
		app.capture(dialog, "02-rock");
		app.check("other tracks have no effects", app.song().countTracks() < 2 || !settings(app, 2).isOn());

		// while it is played, without a sound
		int volume = midi().getVolume();
		midi().setVolume(0);
		app.click(text("transport"), text("transport.start"));
		app.check("played", app.eventually(() -> midi().isRunning() && midi().getTickPosition() > 2000));
		app.check("the player has the effects", app.eventually(() -> synthesizer.isRinging()));
		app.ui(() -> {
			Scale drive = AppDriver.controls(dialog, Scale.class).get(4);	// level, threshold, amount, attack, drive
			for (int value = 55; value <= 90; value += 5) {
				drive.setSelection(value);
				drive.notifyListeners(SWT.Selection, new Event());
			}
			return null;
		});
		app.check("drive is changed while the song is played", app.eventually(() -> settings(app, 1).get("drive.gain") == 90));
		toggle(app, dialog, text("amp-effects.delay"));
		app.check("delay is on", app.eventually(() -> settings(app, 1).isOn("delay")));
		app.check("still played", midi().isRunning());
		long tick = midi().getTickPosition();
		app.pause(500);
		app.check("position moves", midi().getTickPosition() > tick);
		app.check("tempo of effects: " + synthesizer.getTempo(), Math.abs(synthesizer.getTempo() - app.song().getMeasureHeader(0).getTempo().getQuarterValue()) < 1);
		app.click(text("transport"), text("transport.stop"));
		app.waitFor("stopped", () -> !midi().isRunning());
		midi().setVolume(volume);

		// undo
		app.click(text("edit"), text("edit.undo"));
		app.check("undo", app.eventually(() -> !settings(app, 1).isOn("delay") && settings(app, 1).get("drive.gain") == 90));
		app.pause(400);
		app.click(text("edit"), text("edit.redo"));
		app.check("redo", app.eventually(() -> settings(app, 1).isOn("delay")));
		app.pause(400);

		// exported sound
		byte[] wet = export(app);
		app.check("exported sound: " + dry.length / BYTES_PER_SECOND + " s, loudness " + Math.round(loudness(dry, 0, dry.length)) + " dB, with effects " + Math.round(loudness(wet, 0, dry.length)),
			wet.length > dry.length && Math.abs(loudness(dry, 0, dry.length) - loudness(wet, 0, dry.length)) < 8);
		double difference = 0;
		for (int i = 0; i < dry.length; i++) {
			difference += (dry[i] == wet[i] ? 0 : 1);
		}
		app.check("exported sound is different: " + Math.round(100 * difference / dry.length) + "%", difference > dry.length / 4d);
		app.check("repetitions are heard after the end: " + (wet.length - dry.length) / (double) BYTES_PER_SECOND + " s", wet.length - dry.length > BYTES_PER_SECOND / 2 && wet.length - dry.length < 8 * BYTES_PER_SECOND);
		app.check("the end is silent", loudness(wet, wet.length - 4000, wet.length) < -75);

		// own cabinet
		File file = response(output);
		app.ui(() -> {
			TGEffectsDialog.getInstance(context()).setCabinet(file);
			return null;
		});
		app.check("cabinet is in the song, without its folder", app.eventually(() -> "My cabinet.wav".equals(settings(app, 1).getNeededFile()))
			&& !TGEffectSettings.getText(channel(app, 1)).contains(output.getName()));
		app.pause(400);
		app.check("name of the cabinet is shown", hasText(app, dialog, "My cabinet.wav"));
		app.capture(dialog, "03-own-cabinet");
		byte[] own = export(app);
		app.check("cabinet is heard", !java.util.Arrays.equals(own, wet));

		// saved and opened again
		File saved = new File(output, "effects.tg");
		saved.delete();
		TGActionProcessor write = new TGActionProcessor(context(), TGWriteFileAction.NAME);
		write.setAttribute(TGWriteFileAction.ATTRIBUTE_FILE_NAME, saved.getAbsolutePath());
		write.process();
		app.check("saved", app.eventually(() -> saved.length() > 0));
		app.pause(500);
		String before = TGEffectSettings.getText(channel(app, 1));
		Files.delete(file.toPath());
		File copy = new File(output, "effects-copy.tg");
		Files.copy(saved.toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		Object song = app.song();
		TGActionProcessor read = new TGActionProcessor(context(), TGReadURLAction.NAME);
		read.setAttribute(TGReadURLAction.ATTRIBUTE_URL, copy.toURI().toURL());
		read.process();
		app.check("opened", app.eventually(() -> app.song() != null && app.song() != song));
		app.pause(700);
		app.check("same settings", before.equals(TGEffectSettings.getText(channel(app, 1))));
		app.check("missing file is told", app.eventually(() -> hasText(app, dialog, text("amp-effects.note.missing-file").substring(3, 20))));
		app.capture(dialog, "04-missing-cabinet");
		app.check("and still heard with another cabinet", loudness(export(app), 0, dry.length) > -50);

		// a guitar which is already distorted
		channel(app, 1).setProgram((short) 30);
		app.ui(() -> {
			TuxGuitar.getInstance().updateCache(true);
			return null;
		});
		app.check("hint for a distorted guitar", app.eventually(() -> hasText(app, dialog, text("amp-effects.note.missing-file").substring(3, 20))));
		choose(app, dialog, 0, text("amp-effects.group.drive") + ": " + text("amp-effects.preset.metal"));
		app.check("hint for a distorted guitar", app.eventually(() -> hasText(app, dialog, text("amp-effects.note.distorted"))));
		app.capture(dialog, "05-distorted-guitar");
		app.clickButton(dialog, text("amp-effects.use-clean-guitar"));
		app.check("clean guitar", app.eventually(() -> channel(app, 1).getProgram() == 27));

		// amp capture: a very small one with any numbers, it is not from a real amplifier
		StringBuilder weights = new StringBuilder();
		for (int i = 0; i < 386; i++) {
			weights.append(i == 0 ? "" : ",").append(0.6 * Math.sin(1.7 * i + (i * i) % 7));
		}
		File capture = new File(output, "My amp.nam");
		Files.write(capture.toPath(), ("{\"architecture\":\"LSTM\",\"config\":{\"input_size\":1,\"hidden_size\":5,\"num_layers\":2},\"weights\":[" + weights + "]}").getBytes("UTF-8"));
		byte[] withoutCapture = export(app);
		app.ui(() -> {
			TGEffectsDialog.getInstance(context()).setCapture(capture);
			return null;
		});
		app.check("capture is in the song, without its folder", app.eventually(() -> "My amp.nam".equals(settings(app, 1).getNeededCapture()))
			&& !TGEffectSettings.getText(channel(app, 1)).contains(output.getName()));
		app.check("name of the capture is shown", app.eventually(() -> hasText(app, dialog, "My amp.nam")));
		app.capture(dialog, "07-amp-capture");
		app.check("tone is not used for a capture: " + app.ui(() -> AppDriver.controls(dialog, org.eclipse.swt.widgets.Scale.class).stream().filter(scale -> !scale.isEnabled()).count()),
			app.ui(() -> AppDriver.controls(dialog, org.eclipse.swt.widgets.Scale.class).stream().filter(scale -> !scale.isEnabled()).count()) == 1);
		byte[] withCapture = export(app);
		app.check("capture is heard", !java.util.Arrays.equals(withCapture, withoutCapture) && loudness(withCapture, 0, dry.length) > -50);

		// off: same sound as before
		toggle(app, dialog, text("amp-effects.on"));
		app.check("off", app.eventually(() -> !settings(app, 1).isOn()));
		app.ui(() -> {
			dialog.close();
			return null;
		});
		app.check("closed", app.eventually(() -> app.dialogs().isEmpty()));

		// button of the mixer
		app.ui(() -> {
			List<Button> buttons = AppDriver.controls(app.shell(), Button.class);
			Button button = buttons.stream().filter(b -> b.getText().startsWith(text("amp-effects.short"))).findFirst().get();
			button.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		Shell again = app.waitForDialog(text("amp-effects") + " - " + channel(app, 1).getName());
		choose(app, again, 0, text("amp-effects.group.clean") + ": " + text("amp-effects.preset.ambient"));
		app.pause(400);
		app.check("button has a mark", app.ui(() -> AppDriver.controls(app.shell(), Button.class).stream().anyMatch(b -> b.getText().startsWith(text("amp-effects.short") + " "))));
		app.capture("06-mixer");
		app.ui(() -> {
			again.close();
			return null;
		});
	}
}
