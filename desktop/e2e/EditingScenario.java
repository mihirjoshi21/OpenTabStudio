import java.io.File;

import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Text;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.tools.input.TGMidiInput;
import app.tuxguitar.app.view.component.tab.edit.MouseKit;
import app.tuxguitar.graphics.control.TGMeasureImpl;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.ui.event.UIMouseEvent;
import app.tuxguitar.ui.resource.UIPosition;

/** tools which help to edit a song */
public class EditingScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static Shell openPalette(AppDriver app, String typed) {
		app.click(text("tools"), text("command-palette"));
		Shell palette = app.waitForDialog(text("command-palette"));
		app.ui(() -> {
			AppDriver.controls(palette, Text.class).get(0).setText(typed);
			return null;
		});
		app.pause(200);
		return palette;
	}

	private static String selected(AppDriver app, Shell palette) {
		return app.ui(() -> {
			Table table = AppDriver.controls(palette, Table.class).get(0);
			return table.getSelectionCount() == 0 ? "" : table.getSelection()[0].getText(0);
		});
	}

	private static void commandPalette(AppDriver app) throws Exception {
		int tracks = app.song().countTracks();
		String name = text("action.track.add-new");
		Shell palette = openPalette(app, name.toUpperCase());
		app.check("palette: command is found", selected(app, palette).equals(name));
		app.capture(palette, "01-palette");
		app.clickButton(palette, text("command-palette.execute"));
		app.check("palette: command is executed", app.eventually(() -> app.song().countTracks() == tracks + 1));
		app.check("palette: closed", app.ui(() -> palette.isDisposed()));
		app.click(text("edit"), text("edit.undo"));
		app.check("palette: command can be undone", app.eventually(() -> app.song().countTracks() == tracks));

		Shell second = openPalette(app, "");
		app.check("palette: last command comes first", selected(app, second).equals(name));
		app.ui(() -> {
			Event event = new Event();
			event.keyCode = SWT.ARROW_DOWN;
			AppDriver.controls(second, Text.class).get(0).notifyListeners(SWT.KeyDown, event);
			return null;
		});
		app.check("palette: next command with keyboard", !selected(app, second).isEmpty() && !selected(app, second).equals(name));
		app.ui(() -> {
			AppDriver.controls(second, Text.class).get(0).setText("nothing has this name");
			return null;
		});
		app.check("palette: nothing found", selected(app, second).isEmpty());
		app.clickButton(second, text("command-palette.execute"));
		app.check("palette: nothing to execute", !app.ui(() -> second.isDisposed()));
		app.clickButton(second, text("cancel"));
		app.check("palette: cancelled", app.eventually(() -> second.isDisposed()));
	}

	private static String notes(AppDriver app, int measure, int beat, int voice) {
		java.util.TreeSet<String> notes = new java.util.TreeSet<String>();
		app.beat(1, measure, beat).getVoice(voice).getNotes().forEach(note -> notes.add(note.getString() + ":" + note.getValue()));
		return notes.toString();
	}

	/** no device is needed: messages are sent to the receiver that a device would use */
	private static void midiInput(AppDriver app) throws Exception {
		app.click(text("tools"), text("midi-input"));
		Shell dialog = app.waitForDialog(text("midi-input"));
		app.capture(dialog, "02-midi-input");
		app.clickButton(dialog, text("cancel"));
		app.waitFor("dialog closed", () -> dialog.isDisposed());

		TGMidiInput input = TGMidiInput.getInstance(TuxGuitar.getInstance().getContext());
		Receiver receiver = input.createReceiver();
		app.select(app.beat(1, 11, 4), app.beat(1, 11, 4));
		String before = notes(app, 11, 4, 0);
		for (int pitch : new int[] {50, 57, 62, 66}) {	// 2 semitones higher than C: there is a capo
			receiver.send(new ShortMessage(ShortMessage.NOTE_ON, 0, pitch, 100), -1);
		}
		for (int pitch : new int[] {50, 57, 62, 66}) {
			receiver.send(new ShortMessage(ShortMessage.NOTE_ON, 0, pitch, 0), -1);
		}
		app.check("midi input: chord is written", app.eventually(() -> notes(app, 11, 4, 0).equals("[1:0, 2:1, 3:0, 5:3]")));
		app.check("midi input: caret goes to next beat", app.eventually(() -> app.caret().getMeasure().getNumber() == 12 && app.caret().getSelectedBeat() == app.beat(1, 12, 1)));
		app.pause(300);
		receiver.send(new ShortMessage(ShortMessage.NOTE_ON, 0, 67, 100), -1);
		app.check("midi input: next note", app.eventually(() -> notes(app, 12, 1, 0).equals("[1:1]")));
		app.pause(300);
		app.capture("03-midi-input");
		app.click(text("edit"), text("edit.undo"));
		app.click(text("edit"), text("edit.undo"));
		app.check("midi input: undo", app.eventually(() -> notes(app, 11, 4, 0).equals(before)));
		receiver.close();
		input.close();
		receiver.send(new ShortMessage(ShortMessage.NOTE_ON, 0, 67, 100), -1);
		app.pause(300);
		app.check("midi input: nothing after it is closed", !input.isOpen() && notes(app, 11, 4, 0).equals(before));
	}

	private static float width(AppDriver app, int measure) {
		return app.ui(() -> ((TGMeasureImpl) app.measure(1, measure)).getWidth(app.tablature().getViewLayout()));
	}

	private static void drag(AppDriver app, UIPosition from, float move) {
		MouseKit mouse = app.tablature().getEditorKit().getMouseKit();
		app.ui(() -> {
			mouse.onMouseDown(new UIMouseEvent(null, from.clone(), 1, false));
			mouse.onMouseDrag(new UIMouseEvent(null, new UIPosition(move / 2, 0), 1, false));
			mouse.onMouseDrag(new UIMouseEvent(null, new UIPosition(move, 0), 1, false));
			mouse.onMouseUp(new UIMouseEvent(null, from.clone(), 1, false));
			return null;
		});
		app.pause(500);
	}

	private static void designMode(AppDriver app) throws Exception {
		String[] wider = {text("measure"), text("measure.width"), text("action.measure.width.wider")};
		app.select(app.beat(1, 2, 1), app.beat(1, 2, 1));
		float before = width(app, 2);
		float next = width(app, 3);
		app.click(wider);
		app.check("width: wider", app.eventually(() -> app.measure(1, 2).getHeader().getWidthPercent() == 110 && width(app, 2) > before));
		app.check("width: other measures do not change", width(app, 3) == next);
		app.click(text("edit"), text("edit.undo"));
		app.check("width: undo", app.eventually(() -> width(app, 2) == before));
		app.select(app.beat(1, 2, 1), app.beat(1, 3, 2));
		app.click(text("measure"), text("measure.width"), text("action.measure.width.narrower"));
		app.check("width: all selected measures", app.eventually(() -> width(app, 2) < before && width(app, 3) < next));
		app.click(text("measure"), text("measure.width"), text("action.measure.width.default"));
		app.check("width: default", app.eventually(() -> width(app, 2) == before && width(app, 3) == next));

		app.select(app.beat(1, 2, 1), app.beat(1, 2, 1));
		app.pause(500);
		UIPosition end = app.ui(() -> {
			TGMeasureImpl measure = (TGMeasureImpl) app.measure(1, 2);
			return new UIPosition(measure.getPosX() + measure.getWidth(app.tablature().getViewLayout()) + measure.getSpacing(), measure.getPosY() + measure.getTs().getSize() / 2);
		});
		drag(app, end, 60);
		app.check("design mode: nothing is moved when it is off", app.measure(1, 2).getHeader().getWidthPercent() == 100);
		String[] mode = {text("measure"), text("measure.width"), text("action.edit.toggle-design-mode")};
		app.click(mode);
		app.check("design mode: on", app.eventually(() -> app.isChecked(mode)));
		drag(app, end, 60);
		app.check("design mode: bar line is moved", app.eventually(() -> Math.abs(width(app, 2) - before - 60) < 3));
		app.check("design mode: only one measure", app.measure(1, 1).getHeader().getWidthPercent() == 100 && app.measure(1, 3).getHeader().getWidthPercent() == 100);
		app.capture("04-design-mode");
		app.click(text("edit"), text("edit.undo"));
		app.check("design mode: undo", app.eventually(() -> width(app, 2) == before));
		app.click(text("edit"), text("edit.redo"));
		app.click(text("measure"), text("measure.width"), text("action.measure.reset-layout"));
		app.check("design mode: reset", app.eventually(() -> width(app, 2) == before));
		app.click(mode);
		app.check("design mode: off", app.eventually(() -> !app.isChecked(mode)));
	}

	private static void otherNotations(AppDriver app) throws Exception {
		app.select(app.beat(1, 1, 2), app.beat(1, 2, 4));
		app.click(text("beat"), text("notation.marks"), text("action.beat.mark.slash"));
		app.check("slash notation: whole selection", app.eventually(() -> app.beat(1, 1, 2).hasMark(TGBeatMark.SLASH) && app.beat(1, 2, 4).hasMark(TGBeatMark.SLASH)) && !app.beat(1, 2, 5).hasMark(TGBeatMark.SLASH));
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		String[] numbered = {text("view"), text("view.layout.numbered")};
		float height = height(app);
		app.check("numbered notation: hidden", !app.isChecked(numbered));
		app.click(numbered);
		app.check("numbered notation: displayed", app.eventually(() -> app.isChecked(numbered) && height(app) > height));
		app.pause(500);
		app.capture("05-notations");
		app.click(numbered);
		app.check("numbered notation: hidden again", app.eventually(() -> height(app) == height));
	}

	private static void nestedTuplets(AppDriver app) throws Exception {
		String nested = text("duration.nested-division-type");
		String triplet = text("duration.division-type.3");
		int count = app.measure(1, 4).countBeats();
		app.select(app.beat(1, 4, 1), app.beat(1, 4, 1));
		app.check("nested tuplet: needs a tuplet", !app.isEnabled(text("beat"), text("duration"), nested, triplet));
		app.click(text("beat"), text("duration"), text("duration.eighth"));
		app.click(text("beat"), text("duration"), text("duration.division-type"), triplet);
		app.check("triplet", app.eventually(() -> app.measure(1, 4).countBeats() == count + 2));
		app.select(app.beat(1, 4, 2), app.beat(1, 4, 2));
		app.click(text("beat"), text("duration"), text("duration.sixteenth"));
		app.check("nested tuplet: available in a tuplet", app.eventually(() -> app.isEnabled(text("beat"), text("duration"), nested, triplet)));
		app.click(text("beat"), text("duration"), nested, triplet);
		app.check("nested tuplet: set", app.eventually(() -> app.beat(1, 4, 2).getVoice(0).getDuration().isNested()));
		app.check("nested tuplet: measure is still complete", app.ui(() -> app.tablature().getSongManager().getMeasureManager().isMeasureDurationValid(app.measure(1, 4))));
		app.pause(500);
		app.capture("06-nested-tuplet");
		app.click(text("edit"), text("edit.undo"));
		app.check("nested tuplet: undo", app.eventually(() -> !app.beat(1, 4, 2).getVoice(0).getDuration().isNested()));
		app.click(text("edit"), text("edit.redo"));
		app.check("nested tuplet: redo", app.eventually(() -> app.beat(1, 4, 2).getVoice(0).getDuration().isNested()));
	}

	private static float height(AppDriver app) {
		return app.ui(() -> ((TGMeasureImpl) app.measure(1, 1)).getTs().getSize());
	}

	public static void run(AppDriver app) throws Exception {
		commandPalette(app);
		midiInput(app);
		designMode(app);
		otherNotations(app);
		nestedTuplets(app);
	}
}
