import java.io.File;

import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.caret.TGGoDownAction;
import app.tuxguitar.app.action.impl.caret.TGGoUpAction;
import app.tuxguitar.app.action.impl.edit.TGInsertScoreNoteAction;
import app.tuxguitar.app.action.impl.edit.TGToggleScoreEntryAction;
import app.tuxguitar.app.view.dialog.form.TGFormDialogs;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.measure.TGMergeTiedNotesAction;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;

/** writing with the keyboard on the score, ties, time signatures, durations of the whole song, new instruments */
public class ComposeScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static void action(AppDriver app, String name) {
		app.ui(() -> {
			new TGActionProcessor(TuxGuitar.getInstance().getContext(), name).process();
			return null;
		});
		app.pause(200);
	}

	private static void undo(AppDriver app) {
		app.click(text("edit"), text("edit.undo"));
		app.pause(300);
	}

	private static void check(AppDriver app, Shell dialog, String label, boolean selected) {
		app.ui(() -> {
			for (Button button : AppDriver.controls(dialog, Button.class)) {
				if (button.getText().equals(label)) {
					button.setSelection(selected);
				}
			}
			return null;
		});
	}

	private static void select(AppDriver app, Shell dialog, int combo, String item) {
		app.ui(() -> {
			Combo control = AppDriver.controls(dialog, Combo.class).get(combo);
			control.select(control.indexOf(item));
			return null;
		});
	}

	private static int pitch(AppDriver app, TGVoice voice, int note) {
		return TuxGuitar.getInstance().getSongManager().getMeasureManager().getRealNoteValue(voice.getNote(note));
	}

	private static void run(AppDriver app) throws Exception {
		score(app);
		ties(app);
		timeSignature(app);
		durations(app);
		instruments(app);
	}

	private static void score(AppDriver app) throws Exception {
		TGBeat rest = app.beat(1, 5, 3);
		app.check("score: beat is a rest", rest.isRestBeat());
		app.select(rest, rest);
		String entry = text(TGToggleScoreEntryAction.NAME);
		app.click(text("edit"), entry);
		app.check("score: menu", app.isChecked(text("edit"), entry));
		// from B4 to D5
		action(app, TGGoUpAction.NAME);
		action(app, TGGoUpAction.NAME);
		app.capture("01-score-caret");
		action(app, TGInsertScoreNoteAction.NAME);
		// track may be transposed by an octave clef: only compare with the next note
		app.check("score: note is added", app.eventually(() -> app.beat(1, 5, 3).getVoice(0).countNotes() == 1));
		int first = pitch(app, app.beat(1, 5, 3).getVoice(0), 0);
		action(app, TGGoDownAction.NAME);
		action(app, TGGoDownAction.NAME);
		action(app, TGInsertScoreNoteAction.NAME);
		app.check("score: chord", app.eventually(() -> app.beat(1, 5, 3).getVoice(0).countNotes() == 2));
		int second = pitch(app, app.beat(1, 5, 3).getVoice(0), 0) + pitch(app, app.beat(1, 5, 3).getVoice(0), 1) - first;
		app.check("score: D5 and B4", first == 62 && second == 59);
		app.capture("02-score-chord");
		action(app, TGInsertScoreNoteAction.NAME);
		app.check("score: note is removed", app.eventually(() -> app.beat(1, 5, 3).getVoice(0).countNotes() == 1));
		undo(app);
		app.check("score: undo", app.eventually(() -> app.beat(1, 5, 3).getVoice(0).countNotes() == 2));
		undo(app);
		undo(app);
		app.click(text("edit"), entry);
		app.check("score: end", !app.isChecked(text("edit"), entry));
	}

	private static void ties(AppDriver app) throws Exception {
		app.ui(() -> {
			TGVoice voice = app.beat(1, 1, 2).getVoice(0);
			voice.getNote(0).setString(app.beat(1, 1, 1).getVoice(0).getNote(0).getString());
			voice.getNote(0).setValue(app.beat(1, 1, 1).getVoice(0).getNote(0).getValue());
			voice.getNote(0).setTiedNote(true);
			for (TGBeat beat : app.measure(1, 1).getBeats()) {
				beat.getSpans().stream().collect(java.util.stream.Collectors.toList()).forEach(beat::removeSpan);
			}
			TuxGuitar.getInstance().getEditorManager().updateSong();
			return null;
		});
		int beats = app.measure(1, 1).countBeats();
		int others = app.measure(1, 2).countBeats();
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		app.click(text("measure"), text(TGMergeTiedNotesAction.NAME));
		app.check("ties: one longer note", app.eventually(() -> app.measure(1, 1).countBeats() == beats - 1 && app.beat(1, 1, 1).getVoice(0).getDuration().getValue() == 2));
		app.check("ties: other measures", app.measure(1, 2).countBeats() == others);
		undo(app);
		app.check("ties: undo", app.eventually(() -> app.measure(1, 1).countBeats() == beats));
	}

	private static void timeSignature(AppDriver app) throws Exception {
		int measures = app.song().countMeasureHeaders();
		int second = pitch(app, app.beat(1, 2, 1).getVoice(0), 0);
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		app.click(text("composition"), text("composition.timesignature"));
		Shell dialog = app.waitForDialog(text("composition.timesignature"));
		select(app, dialog, 0, "3");
		check(app, dialog, text("composition.timesignature.to-the-end"), false);
		check(app, dialog, text("composition.timesignature.keep-measures"), true);
		app.capture(dialog, "03-time-signature");
		app.clickButton(dialog, text("ok"));
		app.check("time signature: one measure", app.eventually(() -> app.measure(1, 1).countBeats() == 3 && app.measure(1, 2).getTimeSignature().getNumerator() == 4));
		app.check("time signature: next measures are not modified", pitch(app, app.beat(1, 2, 1).getVoice(0), 0) == second && app.song().countMeasureHeaders() == measures);
		undo(app);
		app.check("time signature: undo", app.eventually(() -> app.measure(1, 1).countBeats() == 4));

		app.click(text("measure"), text("measure.add"));
		Shell add = app.waitForDialog(text("measure.add"));
		select(app, add, 0, "7/8");
		app.clickButton(add, text("measure.add-before-current-position"));
		check(app, add, text("measure.add-at-end"), false);
		check(app, add, text("measure.add-before-current-position"), true);
		app.capture(add, "04-add-measure");
		app.clickButton(add, text("ok"));
		app.check("measure with another time signature", app.eventually(() -> app.song().countMeasureHeaders() == measures + 1 && app.measure(1, 1).getTimeSignature().getNumerator() == 7 && app.measure(1, 2).getTimeSignature().getNumerator() == 4));
		app.check("measure with another time signature: valid song", app.ui(() -> TuxGuitar.getInstance().getSongManager().getMeasureErrors(app.song()).isEmpty()));
		app.capture("05-measures");
		undo(app);
		app.check("measure with another time signature: undo", app.eventually(() -> app.song().countMeasureHeaders() == measures));
	}

	private static void durations(AppDriver app) throws Exception {
		int measures = app.song().countMeasureHeaders();
		app.click(text("tools"), text(TGFormDialogs.SCALE_DURATIONS.getKey()));
		Shell dialog = app.waitForDialog(text(TGFormDialogs.SCALE_DURATIONS.getKey()));
		app.capture(dialog, "06-durations");
		app.clickButton(dialog, text("ok"));
		app.check("longer notes", app.eventually(() -> app.song().countMeasureHeaders() == 2 * measures && app.beat(1, 1, 1).getVoice(0).getDuration().getValue() == 2));
		app.check("longer notes: valid song", app.ui(() -> TuxGuitar.getInstance().getSongManager().getMeasureErrors(app.song()).isEmpty()));
		app.capture("07-durations");
		undo(app);
		app.check("longer notes: undo", app.eventually(() -> app.song().countMeasureHeaders() == measures));
	}

	private static void instruments(AppDriver app) throws Exception {
		int tracks = app.song().countTracks();
		app.click(text("track"), text(TGFormDialogs.ADD_INSTRUMENT_TRACK.getKey()));
		Shell dialog = app.waitForDialog(text(TGFormDialogs.ADD_INSTRUMENT_TRACK.getKey()));
		String bass = app.ui(() -> AppDriver.controls(dialog, Combo.class).get(0).getItem(34));
		select(app, dialog, 0, bass);
		app.ui(() -> {
			AppDriver.controls(dialog, Text.class).get(0).setText("Low end");
			return null;
		});
		app.capture(dialog, "08-instrument");
		app.clickButton(dialog, text("ok"));
		app.check("new instrument", app.eventually(() -> app.song().countTracks() == tracks + 1));
		TGTrack track = app.song().getTrack(tracks);
		app.check("new instrument: bass", track.getName().equals("Low end") && track.stringCount() == 4 && TuxGuitar.getInstance().getSongManager().getChannel(app.song(), track.getChannelId()).getProgram() == 33);
		app.check("new instrument: selected", app.eventually(() -> app.caret().getTrack().getNumber() == tracks + 1 && app.caret().getMeasure().getTrack().getNumber() == tracks + 1));
		app.pause(700);
		app.capture("09-instrument");

		int low = track.getString(4).getValue();
		app.click(text("tools"), text(TGFormDialogs.CHANGE_TUNING.getKey()));
		Shell tuning = app.waitForDialog(text(TGFormDialogs.CHANGE_TUNING.getKey()));
		select(app, tuning, 0, "-2");
		app.clickButton(tuning, text("ok"));
		app.check("tuning of all tracks", app.eventually(() -> app.song().getTrack(tracks).getString(4).getValue() == low - 2 && app.song().getTrack(0).getString(1).getValue() == 62));
		undo(app);
		app.check("tuning of all tracks: undo", app.eventually(() -> app.song().getTrack(0).getString(1).getValue() == 64));
		undo(app);
		app.check("new instrument: undo", app.eventually(() -> app.song().countTracks() == tracks));
	}
}
