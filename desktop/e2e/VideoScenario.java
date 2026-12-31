import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Shell;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.file.TGWriteFileAction;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.video.TGVideoSongWriter;

/** exports the song as a video, with the dialog of the application */
public class VideoScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app, new File(args[1])));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static File export(AppDriver app, File output, String name, String... changes) throws Exception {
		File file = new File(output, name + ".mp4");
		file.delete();
		// as the export menu does, after the choice of the file
		TGActionProcessor write = new TGActionProcessor(TuxGuitar.getInstance().getContext(), TGWriteFileAction.NAME);
		write.setAttribute(TGWriteFileAction.ATTRIBUTE_FILE_NAME, file.getAbsolutePath());
		write.setAttribute(TGFileFormat.class.getName(), TGVideoSongWriter.FILE_FORMAT);
		write.process();
		Shell dialog = app.waitForDialog(text("tuxguitar-synth-export.video"));
		app.pause(300);
		app.capture(dialog, name);
		for (String change : changes) {
			app.ui(() -> {
				for (Button button : AppDriver.controls(dialog, Button.class)) {
					if (button.getText().equals(text(change))) {
						button.setSelection(!button.getSelection());
					}
				}
				return null;
			});
		}
		app.clickButton(dialog, text("ok"));
		long[] size = {-1};
		app.waitFor(name, () -> {
			// until it does not grow any more
			boolean finished = (file.length() > 0 && file.length() == size[0]);
			size[0] = file.length();
			app.pause(300);
			return finished;
		});
		return file;
	}

	private static double duration(byte[] file) {
		int position = new String(file, 0, 200, StandardCharsets.ISO_8859_1).indexOf("mvhd") + 4;
		return ByteBuffer.wrap(file).getInt(position + 16) / (double) ByteBuffer.wrap(file).getInt(position + 12);
	}

	public static void run(AppDriver app, File output) throws Exception {
		app.check("export menu", app.ui(() -> Arrays.stream(app.menu(text("file"), text("file.export")).getMenu().getItems()).anyMatch(item -> item.getText().contains("MP4"))));
		byte[] normal = Files.readAllBytes(export(app, output, "video").toPath());
		app.check("video is written", new String(normal, 4, 4, StandardCharsets.US_ASCII).equals("ftyp"));
		app.check("application still answers", app.eventually(() -> app.song().countTracks() > 0));
		byte[] countIn = Files.readAllBytes(export(app, output, "count-in", "transport.count-down", "view.show-fretboard").toPath());
		app.check("count in is longer: " + duration(normal) + " then " + duration(countIn), Math.abs(duration(countIn) - duration(normal) - 2) < 0.1);
		app.check("another picture without fretboard", !Arrays.equals(Arrays.copyOf(normal, normal.length / 2), Arrays.copyOf(countIn, normal.length / 2)));
		app.check("no dialog remains", app.dialogs().isEmpty());
	}
}
