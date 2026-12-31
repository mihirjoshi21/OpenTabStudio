import java.io.File;

import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Shell;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.notation.TGSetFadeLengthAction;
import app.tuxguitar.editor.action.notation.TGSetNoteColorAction;
import app.tuxguitar.editor.action.notation.TGToggleArticulationAction;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGColor;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.effects.TGEffectBend;

/** effects which can be combined, chords, colors, slides which cross a barline */
public class NoteEffectScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static TGNote note(AppDriver app, int measure, int beat) {
		return app.beat(1, measure, beat).getVoice(0).getNote(0);
	}

	private static void articulation(AppDriver app, TGArticulation articulation) {
		app.click(text("beat"), text("notation.articulations"), text(TGToggleArticulationAction.getActionName(articulation)));
	}

	private static void color(AppDriver app, TGColor color, boolean background) {
		app.ui(() -> {
			TGActionProcessor action = new TGActionProcessor(TuxGuitar.getInstance().getContext(), TGSetNoteColorAction.NAME);
			action.setAttribute(TGSetNoteColorAction.ATTRIBUTE_COLOR, color);
			action.setAttribute(TGSetNoteColorAction.ATTRIBUTE_BACKGROUND, background);
			action.process();
			return null;
		});
	}

	private static void run(AppDriver app) throws Exception {
		// chord on the first beat
		app.ui(() -> {
			TGSongManager manager = TuxGuitar.getInstance().getSongManager();
			TGNote note = manager.getFactory().newNote();
			note.setString(note(app, 1, 1).getString() + 1);
			note.setValue(2);
			app.beat(1, 1, 1).getVoice(0).addNote(note);
			TuxGuitar.getInstance().getEditorManager().updateSong();
			return null;
		});
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		TGNoteEffect first = note(app, 1, 1).getEffect();
		app.click(text("beat"), text("effects"), text("effects.staccato"));
		app.check("chord: staccato on both notes", app.eventually(() -> app.beat(1, 1, 1).getVoice(0).getNotes().stream().allMatch(n -> n.getEffect().isStaccato())));
		app.click(text("beat"), text("effects"), text("effects.palm-mute"));
		app.check("palm mute and staccato together", app.eventually(() -> note(app, 1, 1).getEffect().isPalmMute() && note(app, 1, 1).getEffect().isStaccato()));

		app.select(app.beat(1, 2, 1), app.beat(1, 2, 2));
		articulation(app, TGArticulation.PALM_MUTE_LIGHT);
		app.check("light palm mute", app.eventually(() -> note(app, 2, 2).getEffect().isPalmMute() && note(app, 2, 2).getEffect().hasArticulation(TGArticulation.PALM_MUTE_LIGHT)));
		app.select(app.beat(1, 2, 3), app.beat(1, 2, 4));
		articulation(app, TGArticulation.PALM_MUTE_MEDIUM);

		// slide and hammer-on to the next measure
		app.select(app.beat(1, 1, 4), app.beat(1, 1, 4));
		app.click(text("beat"), text("effects"), text("effects.hammer"));
		app.select(app.beat(1, 2, 8), app.beat(1, 2, 8));
		articulation(app, TGArticulation.LEGATO_SLIDE);
		app.check("legato slide is a slide", app.eventually(() -> note(app, 2, 8).getEffect().isSlide()));

		// string is already bent when it is played
		app.ui(() -> {
			TGEffectBend bend = TuxGuitar.getInstance().getSongManager().getFactory().newEffectBend();
			bend.addPoint(0, 1);
			bend.addPoint(TGEffectBend.MAX_POSITION_LENGTH, 1);
			note(app, 3, 2).getEffect().setBend(bend);
			TuxGuitar.getInstance().getEditorManager().updateSong();
			return null;
		});

		app.select(app.beat(1, 3, 4), app.beat(1, 3, 4));
		app.click(text("beat"), text("effects"), text("effects.fade-in"));
		app.waitFor("fade in", () -> note(app, 3, 4).getEffect().isFadeIn());
		String length = text(TGSetFadeLengthAction.getActionName(25));
		app.click(text("beat"), text("notation.fade-length"), length);
		app.check("fade length", app.eventually(() -> note(app, 3, 4).getEffect().getFadeLength() == 25));
		app.check("fade length: checked in menu", app.isChecked(text("beat"), text("notation.fade-length"), length));
		app.click(text("edit"), text("edit.undo"));
		app.check("fade length: undo", app.eventually(() -> note(app, 3, 4).getEffect().getFadeLength() == 100));

		// grace note on another string
		app.select(app.beat(1, 1, 3), app.beat(1, 1, 3));
		app.click(text("beat"), text("effects"), text("effects.grace"));
		Shell dialog = app.waitForDialog(text("effects.grace-editor"));
		app.capture(dialog, "01-grace");
		app.ui(() -> {
			AppDriver.controls(dialog, Combo.class).get(0).select(1);
			return null;
		});
		app.clickButton(dialog, text("ok"));
		app.check("grace note: string", app.eventually(() -> note(app, 1, 3).getEffect().isGrace() && note(app, 1, 3).getEffect().getGrace().getString() == 1));

		app.select(app.beat(1, 4, 1), app.beat(1, 4, 2));
		color(app, TGColor.newColor(0, 90, 220), false);
		app.check("note color", app.eventually(() -> note(app, 4, 2).getColor() != null && note(app, 4, 2).getColor().getB() == 220));
		app.select(app.beat(1, 4, 2), app.beat(1, 4, 3));
		color(app, TGColor.newColor(255, 230, 120), true);
		app.check("background color", app.eventually(() -> app.beat(1, 4, 3).getBackgroundColor() != null));
		app.select(app.beat(1, 5, 1), app.beat(1, 5, 1));
		app.capture("02-effects");
		app.select(app.beat(1, 4, 2), app.beat(1, 4, 2));
		app.click(text("beat"), text("notation.color"), text("notation.color.default"));
		app.check("default colors", app.eventually(() -> note(app, 4, 2).getColor() == null && app.beat(1, 4, 2).getBackgroundColor() == null && note(app, 4, 1).getColor() != null));
		app.click(text("edit"), text("edit.undo"));
		app.check("default colors: undo", app.eventually(() -> app.beat(1, 4, 2).getBackgroundColor() != null));
	}
}
