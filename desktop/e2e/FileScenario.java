import java.io.File;
import java.net.URL;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.file.TGReadURLAction;
import app.tuxguitar.app.action.impl.file.TGWriteFileAction;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.note.TGSetNoteFretNumberAction;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGTrack;

/** notes are entered in four voices, then the song is written with other formats and opened again */
public class FileScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app, new File(args[1])));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static TGActionProcessor action(String name) {
		return new TGActionProcessor(TuxGuitar.getInstance().getContext(), name);
	}

	/** what has to be the same after conversion */
	private static String describe(TGSong song) {
		StringBuilder text = new StringBuilder();
		for (int t = 0; t < song.countTracks(); t++) {
			TGTrack track = song.getTrack(t);
			text.append("track " + track.getName() + " capo " + track.getCapo() + "\n");
			for (int m = 0; m < track.countMeasures(); m++) {
				text.append(m + 1).append(" ").append(track.getMeasure(m).getHeader().getDirections()).append(": ");
				for (TGBeat beat : track.getMeasure(m).getBeats()) {
					for (int v = 0; v < beat.countVoices(); v++) {
						for (TGNote note : beat.getVoice(v).getNotes()) {
							text.append(beat.getStart() + "/" + v + "/" + note.getString() + "/" + note.getValue() + " ");
						}
					}
					text.append(beat.isInSpan(TGSpan.SLUR) ? "slur " : "");
				}
				text.append("\n");
			}
		}
		return text.toString();
	}

	public static void run(AppDriver app, File output) throws Exception {
		// voices
		for (int voice = 3; voice <= 4; voice++) {
			String[] path = {text("edit"), text("edit.voice-" + voice)};
			int index = voice - 1;
			app.select(app.beat(1, 8, 1), app.beat(1, 8, 1));
			app.click(path);
			app.check("voice " + voice + " is selected", app.eventually(() -> app.caret().getVoice() == index) && app.isChecked(path));
			app.ui(() -> {
				app.caret().moveTo(app.caret().getTrack(), app.caret().getMeasure(), app.caret().getSelectedBeat(), index + 2);
				return null;
			});
			action(TGSetNoteFretNumberAction.getActionName(voice)).process();
			app.check("note is added in voice " + voice, app.eventually(() -> app.beat(1, 8, 1).getVoice(index).countNotes() == 1 && app.beat(1, 8, 1).getVoice(index).getNote(0).getValue() == index + 1));
		}
		app.capture("01-voices");
		app.click(text("edit"), text("edit.voice-1"));
		app.waitFor("first voice", () -> app.caret().getVoice() == 0);

		String expected = describe(app.song());
		for (String extension : new String[] {"gp", "musicxml"}) {
			TGSong original = app.song();
			File file = new File(output, "exported." + extension);
			file.delete();
			TGActionProcessor write = action(TGWriteFileAction.NAME);
			write.setAttribute(TGWriteFileAction.ATTRIBUTE_FILE_NAME, file.getAbsolutePath());
			write.process();
			app.check(extension + ": file is written", app.eventually(() -> file.length() > 0));
			app.pause(500);
			TGActionProcessor read = action(TGReadURLAction.NAME);
			read.setAttribute(TGReadURLAction.ATTRIBUTE_URL, file.toURI().toURL());
			read.process();
			app.check(extension + ": file is opened", app.eventually(() -> app.song() != null && app.song() != original));
			app.pause(1000);
			app.check(extension + ": no error dialog", app.dialogs().isEmpty());
			// MusicXML has only one kind of segno, and one kind of coda
			boolean simpleSigns = extension.equals("musicxml");
			String reference = (simpleSigns ? expected.replace("SEGNO_SEGNO]", "SEGNO]").replace("DOUBLE_CODA]", "CODA]") : expected);
			String actual = describe(app.song());
			app.check(extension + ": same content", reference.equals(actual));
			if (!reference.equals(actual)) {
				System.out.println(reference + "------\n" + actual);
			}
			app.capture("02-" + extension);
		}

		// text tablature
		File exported = new File(output, "exported.tab");
		exported.delete();
		TGActionProcessor write = action(TGWriteFileAction.NAME);
		write.setAttribute(TGWriteFileAction.ATTRIBUTE_FILE_NAME, exported.getAbsolutePath());
		write.process();
		app.check("tab: file is written", app.eventually(() -> exported.length() > 0));
		app.pause(500);
		String notes = describeNotes(app.song());
		openText(app, exported, "tab");
		app.check("tab: same notes", notes.equals(describeNotes(app.song())));
		if (!notes.equals(describeNotes(app.song()))) {
			System.out.println(notes + "------\n" + describeNotes(app.song()));
		}
		app.capture("03-tab");

		File text = new File(output, "internet.txt");
		java.nio.file.Files.write(text.toPath(), String.join("\n", "Title: Text tablature", "Capo: 2", "", "[Intro]", "   Am              C",
				"e|-0---------------0---3p1---0-----|", "B|-1-----1---------1-------3---1/3-|", "G|-2---2---2-------0---------------|",
				"D|-2-2-------2-----2---------------|", "A|-0---------------3---------------|", "E|---------------------------------|", "").getBytes("UTF-8"));
		openText(app, text, "txt");
		app.check("txt: title, capo and section", app.song().getName().equals("Text tablature") && app.song().getTrack(0).getCapo() == 2 && app.song().getMeasureHeader(0).getMarker().getTitle().equals("Intro"));
		app.capture("04-txt");
	}

	private static void openText(AppDriver app, File file, String label) throws Exception {
		TGSong original = app.song();
		TGActionProcessor read = action(TGReadURLAction.NAME);
		read.setAttribute(TGReadURLAction.ATTRIBUTE_URL, file.toURI().toURL());
		read.process();
		app.check(label + ": file is opened", app.eventually(() -> app.song() != null && app.song() != original));
		app.pause(1000);
		app.check(label + ": no error dialog", app.dialogs().isEmpty());
	}

	/** there is only one voice in a text tablature */
	private static String describeNotes(TGSong song) {
		StringBuilder text = new StringBuilder();
		for (int m = 0; m < song.countMeasureHeaders(); m++) {
			for (TGBeat beat : song.getTrack(0).getMeasure(m).getBeats()) {
				java.util.TreeSet<String> notes = new java.util.TreeSet<String>();
				for (int v = 0; v < beat.countVoices(); v++) {
					for (TGNote note : beat.getVoice(v).getNotes()) {
						notes.add(note.getString() + "/" + note.getValue());
					}
				}
				text.append(notes.isEmpty() ? "" : beat.getStart() + "" + notes + " ");
			}
			text.append("\n");
		}
		return text.toString();
	}
}
