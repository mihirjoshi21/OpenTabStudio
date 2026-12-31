import java.io.File;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.layout.TGToggleLayoutStyleAction;
import app.tuxguitar.app.system.config.TGConfigKeys;
import app.tuxguitar.app.system.config.TGConfigManager;
import app.tuxguitar.app.action.impl.settings.TGReloadSettingsAction;
import app.tuxguitar.app.view.dialog.fretboard.TGFretBoardConfig;
import app.tuxguitar.app.view.dialog.fretboard.TGFretBoardEditor;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.track.TGToggleTrackDisplayAction;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.graphics.control.TGMeasureImpl;
import app.tuxguitar.graphics.control.TGNoteImpl;
import app.tuxguitar.graphics.control.TGTextImpl;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGText;
import app.tuxguitar.song.models.effects.TGEffectBend;

/** options of the score and of the tablature, dark sheet, fretboard */
public class DisplayScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static TGNoteImpl note(AppDriver app, int measure, int beat) {
		return (TGNoteImpl) app.beat(1, measure, beat).getVoice(0).getNote(0);
	}

	private static TGLayout layout(AppDriver app) {
		return app.tablature().getViewLayout();
	}

	private static void toggle(AppDriver app, TGToggleLayoutStyleAction.Option option) {
		app.click(text("view"), text(option.getActionName()));
	}

	private static void update(AppDriver app, Runnable change) {
		app.ui(() -> {
			change.run();
			TuxGuitar.getInstance().getEditorManager().updateSong();
			return null;
		});
		app.pause(300);
	}

	private static void run(AppDriver app) throws Exception {
		String score = text(TGToggleTrackDisplayAction.NAME_SCORE);
		String tablature = text(TGToggleTrackDisplayAction.NAME_TABLATURE);
		TGSongManager manager = TuxGuitar.getInstance().getSongManager();

		// one track
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		float height = app.ui(() -> ((TGMeasureImpl) app.measure(1, 1)).getTs().getSize());
		app.click(text("track"), score);
		app.check("score of a track is hidden", app.eventually(() -> ((TGMeasureImpl) app.measure(1, 1)).getTs().getSize() < height));
		app.check("score of a track: menu", !app.isChecked(text("track"), score) && app.isChecked(text("track"), tablature));
		app.capture("01-tablature-only");
		app.click(text("track"), tablature);
		app.check("score comes back when tablature is hidden", app.eventually(() -> app.song().getTrack(0).isScoreVisible() && !app.song().getTrack(0).isTablatureVisible()));
		app.capture("02-score-only");
		app.click(text("edit"), text("edit.undo"));
		app.click(text("edit"), text("edit.undo"));
		app.check("hidden score: undo", app.eventually(() -> app.song().getTrack(0).isScoreVisible() && app.song().getTrack(0).isTablatureVisible() && ((TGMeasureImpl) app.measure(1, 1)).getTs().getSize() == height));

		// tablature
		int string = note(app, 1, 1).getString();
		int strings = app.song().getTrack(0).stringCount();
		float before = note(app, 1, 1).getTabPosY();
		toggle(app, TGToggleLayoutStyleAction.Option.FLIP_TABLATURE);
		app.check("flipped tablature", app.eventually(() -> Math.abs(note(app, 1, 1).getTabPosY() - layout(app).getStringSpacing() * (strings - string)) < 0.1f));
		toggle(app, TGToggleLayoutStyleAction.Option.STRING_COLORS);
		app.check("string colors: menu", app.isChecked(text("view"), text(TGToggleLayoutStyleAction.Option.STRING_COLORS.getActionName())));
		TGConfigManager config = TGConfigManager.getInstance(TuxGuitar.getInstance().getContext());
		config.setValue(TGConfigKeys.FRETBOARD_STYLE, 0);
		app.click(text("view"), text("view.show-fretboard"));
		app.pause(500);
		app.ui(() -> {
			Display.getCurrent().asyncExec(() -> TGFretBoardEditor.getInstance(TuxGuitar.getInstance().getContext()).getFretBoard().configure());
			return null;
		});
		Shell settings = app.waitForDialog(text("fretboard.settings"));
		select(app, settings, text("fretboard.display-fret-number"));
		select(app, settings, text("fretboard.display-bends"));
		app.capture(settings, "10-fretboard-settings");
		app.clickButton(settings, text("ok"));
		app.pause(500);
		app.check("fretboard: options are saved", (config.getIntegerValue(TGConfigKeys.FRETBOARD_STYLE) & (TGFretBoardConfig.DISPLAY_FRET_NUMBER | TGFretBoardConfig.DISPLAY_BENDS)) == (TGFretBoardConfig.DISPLAY_FRET_NUMBER | TGFretBoardConfig.DISPLAY_BENDS));
		app.capture("03-flipped-colors");
		toggle(app, TGToggleLayoutStyleAction.Option.FLIP_TABLATURE);
		app.check("usual tablature", app.eventually(() -> note(app, 1, 1).getTabPosY() == before));
		update(app, () -> {
			TGEffectBend bend = manager.getFactory().newEffectBend();
			bend.addPoint(0, 0);
			bend.addPoint(6, 4);
			note(app, 1, 2).getEffect().setBend(bend);
		});
		app.select(app.beat(1, 1, 2), app.beat(1, 1, 2));
		app.capture("04-fretboard");
		app.click(text("view"), text("view.show-fretboard"));

		// capo
		int value = note(app, 1, 2).getValue() + app.song().getTrack(0).getString(note(app, 1, 2).getString()).getValue();
		update(app, () -> app.song().getTrack(0).setCapo(3));
		app.check("capo is ignored by default", layout(app).getScoreNoteValue(note(app, 1, 2)) == value);
		toggle(app, TGToggleLayoutStyleAction.Option.SOUNDING_SCORE);
		app.check("score with real pitch", app.eventually(() -> layout(app).getScoreNoteValue(note(app, 1, 2)) == value + 3));
		app.capture("05-capo");
		toggle(app, TGToggleLayoutStyleAction.Option.SOUNDING_SCORE);
		update(app, () -> app.song().getTrack(0).setCapo(0));

		// clef on another line
		float scoreY = note(app, 2, 1).getScorePosY();
		app.select(app.beat(1, 2, 1), app.beat(1, 2, 1));
		app.click(text("composition"), text("composition.clef"));
		Shell dialog = app.waitForDialog(text("composition.clef"));
		app.ui(() -> {
			AppDriver.controls(dialog, Combo.class).get(1).select(TGMeasure.MAX_CLEF_SHIFT + 2);
			return null;
		});
		app.capture(dialog, "06-clef");
		app.clickButton(dialog, text("ok"));
		app.check("clef is lower", app.eventually(() -> app.measure(1, 2).getClefShift() == -2));
		app.check("notes follow the clef", app.eventually(() -> Math.abs(note(app, 2, 1).getScorePosY() - scoreY - layout(app).getScoreLineSpacing()) < 0.1f));
		app.capture("07-clef");
		app.click(text("edit"), text("edit.undo"));
		app.check("clef: undo", app.eventually(() -> app.measure(1, 2).getClefShift() == 0));

		// texts
		update(app, () -> {
			for (int beat = 1; beat <= 3; beat++) {
				TGText text = manager.getFactory().newText();
				text.setValue("Text number " + beat + " which is quite long");
				app.beat(1, 3, beat).setText(text);
			}
		});
		app.capture("08-texts");
		app.check("texts don't overlap", row(app, 1) == 0 && row(app, 2) == 1 && row(app, 3) == 2);

		// dark sheet
		app.ui(() -> {
			config.setValue(TGConfigKeys.SKIN, "Breeze-dark");
			return null;
		});
		reloadSettings(app);
		app.check("sheet is white by default", brightness(app) > 200);
		app.ui(() -> {
			config.setValue(TGConfigKeys.SKIN_DARK_SHEET, true);
			return null;
		});
		reloadSettings(app);
		app.capture("09-dark");
		app.check("dark sheet", brightness(app) < 60);
		app.ui(() -> {
			config.setValue(TGConfigKeys.SKIN, "Breeze");
			return null;
		});
		reloadSettings(app);
		app.check("never dark with a light skin", brightness(app) > 200);

		// drums
		int[] sounds = {36, 42, 38, 46};
		update(app, () -> {
			for (TGChannel channel : manager.getChannels(app.song())) {
				channel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
			}
			app.song().getTrack(0).setStrings(manager.createPercussionStrings(6));
			for (int beat = 1; beat <= 4; beat++) {
				note(app, 1, beat).setValue(sounds[beat - 1]);
				note(app, 1, beat).setString(beat);
				note(app, 1, beat).getEffect().setBend(null);
			}
		});
		toggle(app, TGToggleLayoutStyleAction.Option.DRUM_LABELS);
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		app.click(text("track"), score);
		app.pause(500);
		app.capture("11-drums");
		app.click(text("view"), text("view.show-matrix"));
		Shell matrix = app.waitForDialog(text("matrix.editor"));
		app.ui(() -> {
			for (Button button : AppDriver.controls(matrix, Button.class)) {
				if (button.getText().equals(text("matrix.used-sounds"))) {
					button.setSelection(true);
					button.notifyListeners(SWT.Selection, new Event());
				}
			}
			return null;
		});
		app.pause(500);
		app.capture(matrix, "12-matrix");
	}

	private static void select(AppDriver app, Shell dialog, String label) {
		app.ui(() -> {
			for (Button button : AppDriver.controls(dialog, Button.class)) {
				if (button.getText().equals(label)) {
					button.setSelection(true);
				}
			}
			return null;
		});
	}

	private static int row(AppDriver app, int beat) {
		return ((TGTextImpl) app.beat(1, 3, beat).getText()).getRow();
	}

	private static void reloadSettings(AppDriver app) {
		app.ui(() -> {
			new TGActionProcessor(TuxGuitar.getInstance().getContext(), TGReloadSettingsAction.NAME).process();
			return null;
		});
		app.pause(1000);
	}

	private static int brightness(AppDriver app) {
		return app.ui(() -> layout(app).getResources().getBackgroundColor().getRed());
	}
}
