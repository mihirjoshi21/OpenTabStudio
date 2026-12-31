import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import app.opentabstudio.web.Editor;
import app.opentabstudio.web.Playback;
import app.opentabstudio.web.SongFile;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;

/**
 * Does the same things as engine.mjs, in a usual Java machine and with the usual libraries: both must write the same results.
 * Arguments: folder of files, commands (one for each line), result
 */
public class Compare {

	private static final String[] FORMATS = { "tg", "gp", "gp5", "gp4", "gp3", "mid", "tab", "ly", "musicxml" };

	public static void main(String[] args) throws IOException {
		List<String[]> commands = Files.readAllLines(Path.of(args[1])).stream().map(line -> line.split("\t", -1)).collect(Collectors.toList());
		List<Path> files;
		try (Stream<Path> stream = Files.list(Path.of(args[0]))) {
			files = stream.sorted((a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString())).collect(Collectors.toList());
		}
		// other messages of the readers are not needed
		System.setErr(new java.io.PrintStream(java.io.OutputStream.nullOutputStream()));
		// classes which need each other must not be loaded by several threads at the same time
		new Editor(Editor.createSong()).run("fret", "1");
		List<String> results = files.parallelStream().map(file -> check(file, commands)).collect(Collectors.toList());
		try (PrintWriter writer = new PrintWriter(args[2], StandardCharsets.UTF_8)) {
			results.forEach(writer::print);
		}
	}

	private static String check(Path file, List<String[]> commands) {
		StringBuilder result = new StringBuilder();
		String name = file.getFileName().toString();
		TGSong song;
		try {
			song = SongFile.read(Files.readAllBytes(file));
		} catch (Exception e) {
			return name + "\topen\tERROR\n";
		}
		result.append(name).append("\topen\t").append(clean(SongFile.summary(song))).append('\n');
		Editor editor = new Editor(song);
		String before = SongFile.summary(song);
		result.append(name).append("\tplay\t").append(play(editor)).append('\n');
		write(result, name, "", song);
		boolean valid = isValid(editor);
		int hash = 7;
		for (String[] command : commands) {
			String[] args = new String[command.length - 1];
			System.arraycopy(command, 1, args, 0, args.length);
			String message;
			try {
				message = editor.run(command[0], args);
			} catch (RuntimeException e) {
				message = "This is not possible: " + e;
				System.out.println(name + ": " + String.join(" ", command) + ": " + e + " " + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : ""));
			}
			hash = 31 * hash + editor.getState().hashCode() + (message.isEmpty() ? 0 : 1);
			if (valid && !isValid(editor)) {
				System.out.println(name + ": measures are not valid after " + String.join(" ", command));
				valid = false;
			}
		}
		result.append(name).append("\tedit\t").append(hash).append(' ').append(clean(SongFile.summary(song))).append('\n');
		result.append(name).append("\tplay-edited\t").append(play(editor)).append('\n');
		write(result, name, "-edited", song);
		for (int i = 0; i < 300 && editor.getState().contains("\"undo\":true"); i++) {
			editor.run("undo");
		}
		String undone = SongFile.summary(song);
		if (commands.size() < 200 && !undone.equals(before) && !editor.getState().contains("\"undo\":true")) {
			long songs = commands.size();
			System.out.println(name + ": undo gives another song (" + songs + " commands)");
		}
		result.append(name).append("\tundo\t").append(clean(undone)).append('\n');
		return result.toString();
	}

	private static boolean isValid(Editor editor) {
		for (int t = 0; t < editor.getSong().countTracks(); t++) {
			TGTrack track = editor.getSong().getTrack(t);
			for (int m = 0; m < track.countMeasures(); m++) {
				TGMeasure measure = track.getMeasure(m);
				if (!editor.getManager().getMeasureManager().isMeasureDurationValid(measure)) {
					return false;
				}
			}
		}
		return true;
	}

	private static String play(Editor editor) {
		Playback playback = new Playback(editor.getSong(), editor.getManager(), -1, -1);
		int hash = 7;
		for (double value : playback.getEvents()) {
			hash = 31 * hash + (int) Math.round(value * 1000);
		}
		return playback.getEvents().length / Playback.SIZE + " " + hash + " " + Math.round(playback.getLength() * 1000);
	}

	private static void write(StringBuilder result, String name, String suffix, TGSong song) {
		for (String format : FORMATS) {
			String text;
			try {
				byte[] data = SongFile.write(song, format);
				if (format.equals("ly")) {
					text = String.valueOf(new String(data, StandardCharsets.UTF_8).replaceAll("version \"[^\"]*\"", "").replaceAll("\\s", " ").hashCode());
				} else {
					text = clean(SongFile.summary(SongFile.read(data)));
				}
			} catch (Exception e) {
				text = "ERROR";
			}
			result.append(name).append('\t').append(format).append(suffix).append('\t').append(text).append('\n');
		}
	}

	private static String clean(String text) {
		return text.replaceAll("\\s", " ");
	}
}
