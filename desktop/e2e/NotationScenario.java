import java.io.File;
import java.io.FileInputStream;

import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.track.TGOpenTrackTuningDialogAction;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.tg.TGSongReaderImpl;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.editor.action.notation.TGToggleArticulationAction;
import app.tuxguitar.editor.action.notation.TGToggleBeatMarkAction;
import app.tuxguitar.editor.action.notation.TGToggleDirectionAction;
import app.tuxguitar.editor.action.notation.TGToggleFingeringAction;
import app.tuxguitar.editor.action.notation.TGToggleSpanAction;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSpan;

/** every notation symbol is set from the menu, undone, and redone */
public class NotationScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app, new File(args[0])));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static TGNote note(AppDriver app) {
		return app.beat(1, 1, 1).getVoice(0).getNote(0);
	}

	private static void toggle(AppDriver app, java.util.function.BooleanSupplier state, String... path) {
		String label = path[path.length - 1];
		boolean before = state.getAsBoolean();
		app.click(path);
		app.check(label + ": set", app.eventually(() -> state.getAsBoolean() != before));
		app.check(label + ": checked in menu", app.isChecked(path) == !before);
		app.click(text("edit"), text("edit.undo"));
		app.check(label + ": undo", app.eventually(() -> state.getAsBoolean() == before));
		app.click(text("edit"), text("edit.redo"));
		app.check(label + ": redo", app.eventually(() -> state.getAsBoolean() != before));
		app.click(text("edit"), text("edit.undo"));
		app.waitFor("undo", () -> state.getAsBoolean() == before);
		app.pause(100);
	}

	public static void run(AppDriver app, File file) throws Exception {
		app.capture("01-loaded");

		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		for (TGArticulation value : TGArticulation.values()) {
			toggle(app, () -> note(app).getEffect().hasArticulation(value), text("beat"), text("notation.articulations"), text(TGToggleArticulationAction.getActionName(value)));
		}
		for (TGFingering value : TGFingering.values()) {
			toggle(app, () -> note(app).getFinger(value.isLeftHand()) == value, text("beat"), text("notation.fingering"), text(TGToggleFingeringAction.getActionName(value)));
		}
		for (TGBeatMark value : TGBeatMark.values()) {
			toggle(app, () -> app.beat(1, 1, 1).hasMark(value), text("beat"), text("notation.marks"), text(TGToggleBeatMarkAction.getActionName(value)));
		}
		for (TGDirection value : TGDirection.values()) {
			toggle(app, () -> app.measure(1, 1).getHeader().hasDirection(value), text("measure"), text("notation.directions"), text(TGToggleDirectionAction.getActionName(value)));
		}
		toggle(app, () -> note(app).isCautionaryAccidental(), text("beat"), text("action.note.general.toggle-cautionary-accidental"));

		// lines, over a selection which crosses a barline
		for (TGSpan value : TGSpan.values()) {
			app.select(app.beat(1, 6, 3), app.beat(1, 7, 2));
			String[] path = {text("beat"), text("notation.spans"), text(TGToggleSpanAction.getActionName(value))};
			app.click(path);
			app.check(value.getCode() + ": set on whole selection", app.eventually(() -> app.beat(1, 6, 3).isSpanStart(value) && app.beat(1, 6, 4).isInSpan(value) && app.beat(1, 7, 2).isInSpan(value)));
			app.check(value.getCode() + ": not outside", !app.beat(1, 6, 2).isInSpan(value) && !app.beat(1, 7, 3).isInSpan(value));
			app.click(text("edit"), text("edit.undo"));
			app.check(value.getCode() + ": undo", app.eventually(() -> !app.beat(1, 6, 3).isInSpan(value) && !app.beat(1, 7, 2).isInSpan(value)));
		}

		// capo, from tuning dialog
		app.check("capo of loaded song", app.song().getTrack(0).getCapo() == 2);
		TGActionProcessor openTuning = new TGActionProcessor(TuxGuitar.getInstance().getContext(), TGOpenTrackTuningDialogAction.NAME);
		openTuning.process();
		Shell tuning = app.waitForDialog(text("tuning"));
		app.ui(() -> {
			for (Spinner spinner : AppDriver.controls(tuning, Spinner.class)) {
				if (spinner.getMinimum() == 0 && spinner.getMaximum() == TGTrack.MAX_CAPO) spinner.setSelection(5);
			}
			return null;
		});
		app.capture(tuning, "02-tuning");
		app.clickButton(tuning, text("apply"));
		app.check("capo set from dialog", app.eventually(() -> app.song().getTrack(0).getCapo() == 5));
		app.check("fret numbers are not changed", app.beat(1, 1, 2).getVoice(0).getNote(0).getValue() == 2);
		app.click(text("edit"), text("edit.undo"));
		app.check("capo: undo", app.eventually(() -> app.song().getTrack(0).getCapo() == 2));

		// dynamics
		String[] dynamics = {text("view"), text("view.layout.dynamics")};
		app.check("dynamics displayed", app.isChecked(dynamics));
		app.click(dynamics);
		app.check("dynamics hidden", app.eventually(() -> !app.isChecked(dynamics)));
		app.capture("03-no-dynamics");
		app.click(dynamics);
		app.check("dynamics displayed again", app.eventually(() -> app.isChecked(dynamics)));
		app.capture("04-end");

		// save, then read the file again
		app.select(app.beat(1, 1, 4), app.beat(1, 1, 4));
		app.click(text("beat"), text("notation.marks"), text(TGToggleBeatMarkAction.getActionName(TGBeatMark.DEAD_SLAP)));
		app.waitFor("mark", () -> app.beat(1, 1, 4).hasMark(TGBeatMark.DEAD_SLAP));
		long before = file.lastModified();
		app.click(text("file"), text("file.save"));
		app.check("file saved", app.eventually(() -> file.lastModified() != before));
		app.pause(500);
		TGSongReaderHandle handle = new TGSongReaderHandle();
		handle.setFactory(new TGFactory());
		handle.setContext(new TGSongStreamContext());
		handle.setInputStream(new FileInputStream(file));
		new TGSongReaderImpl().read(handle);
		TGMeasure measure = handle.getSong().getTrack(0).getMeasure(0);
		app.check("saved file has new symbol", measure.getBeat(3).hasMark(TGBeatMark.DEAD_SLAP));
		app.check("saved file has former symbols", measure.getBeat(0).isSpanStart(TGSpan.SLUR) && handle.getSong().getTrack(0).getCapo() == 2);
	}
}
