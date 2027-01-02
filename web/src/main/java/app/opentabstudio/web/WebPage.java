package app.opentabstudio.web;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.canvas.CanvasRenderingContext2D;

import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGSong;

/** functions which the page calls. Errors are returned as texts: the page shows them */
public class WebPage {

	private static Editor editor;
	private static SongView view;
	private static Playback playback;
	private static boolean all;
	private static boolean score = true;
	private static boolean tablature = true;
	private static float zoom = 1;

	@JSFunctor
	public interface Open extends JSObject {
		/** @param data null for a new song. @return JSON object, with "error" or "summary" */
		String open(byte[] data);
	}

	@JSFunctor
	public interface Run extends JSObject {
		/** @return message for the user, empty if there is nothing to say */
		String run(String command, String[] args);
	}

	@JSFunctor
	public interface GetText extends JSObject {
		String get();
	}

	@JSFunctor
	public interface Save extends JSObject {
		byte[] save(String format);
	}

	@JSFunctor
	public interface Paint extends JSObject {
		double paint(CanvasRenderingContext2D context, double width, double height, double scroll);
	}

	@JSFunctor
	public interface Show extends JSObject {
		void show(boolean all, boolean score, boolean tablature, double zoom);
	}

	@JSFunctor
	public interface Click extends JSObject {
		boolean click(double x, double y, boolean extend);
	}

	@JSFunctor
	public interface GetNumbers extends JSObject {
		double[] get();
	}

	@JSFunctor
	public interface Play extends JSObject {
		/** @return times and values of all events. Length of the song is the last value, time of the caret is the one before */
		double[] prepare(int from, int to);
	}

	@JSFunctor
	public interface DescribeEffects extends JSObject {
		/** @param settings of a track, or any change of them: when a name is there twice, the last value is used. @return JSON object, with the valid settings */
		String describe(String settings, double tempo);
	}

	@JSFunctor
	public interface CheckCabinet extends JSObject {
		/** @return message of the error, empty if this WAV file can be used */
		String check(byte[] data);
	}

	@JSFunctor
	public interface SetTime extends JSObject {
		/** @param time negative when nothing is played. @return index of the measure */
		int set(double time);
	}

	@JSFunctor
	public interface SetLoop extends JSObject {
		void set(int from, int to);
	}

	@JSFunctor
	public interface Print extends JSObject {
		/** @return message of the error, empty if there is not any */
		String print(int track, boolean score, boolean tablature, double zoom, double width, double height, Printer.Pages pages);
	}

	@JSBody(params = { "open", "run", "state", "info", "save", "paint", "show", "click", "visible", "prepare", "setTime", "setLoop", "print", "selection", "effects", "checkCabinet" }, script = "window.OpenTabStudio = { "
		+ "open: open, run: run, state: state, info: info, save: save, paint: paint, show: show, click: click, visible: visible, prepare: prepare, setTime: setTime, setLoop: setLoop, print: print, selection: selection, effects: effects, checkCabinet: checkCabinet };")
	private static native void export(Open open, Run run, GetText state, GetText info, Save save, Paint paint, Show show, Click click, GetNumbers visible, Play prepare,
		SetTime setTime, SetLoop setLoop, Print print, GetNumbers selection, DescribeEffects effects, CheckCabinet checkCabinet);

	@JSBody(params = { "message" }, script = "throw new Error(message);")
	private static native void fail(String message);

	public static void main(String[] args) {
		export(WebPage::open, WebPage::run, () -> editor.getState(), () -> editor.getInfo(), WebPage::save,
			(context, width, height, scroll) -> view.paint(new CanvasPainter(context), (float) width, (float) height, (float) scroll),
			WebPage::show, (x, y, extend) -> view.moveTo((float) x, (float) y, extend), () -> {
				float[] part = view.getVisiblePart();
				return new double[] { part[0], part[1] };
			}, WebPage::prepare, WebPage::setTime, (from, to) -> view.setLoop(from, to), WebPage::print, () -> new double[] { editor.getFirstMeasure() + 1, editor.getLastMeasure() + 1 }, Effects::describe, Effects::checkCabinet);
	}

	private static String open(byte[] data) {
		try {
			TGSong song = (data == null ? Editor.createSong() : SongFile.read(data));
			String summary = SongFile.summary(song);
			Editor newEditor = new Editor(song);
			view = new SongView(newEditor);
			if (editor != null) {
				newEditor.copyFrom(editor);
			}
			editor = newEditor;
			playback = null;
			show(all, score, tablature, zoom);
			return new Json().object(null).add("summary", summary).end().toString();
		} catch (Throwable error) {
			return new Json().object(null).add("error", getMessage(error)).end().toString();
		}
	}

	private static String getMessage(Throwable error) {
		Throwable cause = error;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		return (cause.getMessage() != null && !cause.getMessage().isEmpty() ? cause.getMessage() : cause.toString());
	}

	private static String run(String command, String[] args) {
		try {
			String message = editor.run(command, args);
			view.update();
			return message;
		} catch (Throwable error) {
			view.update();
			return "This is not possible: " + getMessage(error);
		}
	}

	private static byte[] save(String format) {
		try {
			return SongFile.write(editor.getSong(), format);
		} catch (Throwable error) {
			fail(getMessage(error));
			return null;
		}
	}

	private static void show(boolean allTracks, boolean showScore, boolean showTablature, double newZoom) {
		all = allTracks;
		score = showScore;
		tablature = showTablature;
		zoom = (float) newZoom;
		if (view != null) {
			view.setZoom(zoom);
			view.show(all, score, tablature);
		}
	}

	private static double[] prepare(int from, int to) {
		playback = new Playback(editor.getSong(), editor.getManager(), from, to);
		double[] events = playback.getEvents();
		double[] result = new double[events.length + 2];
		System.arraycopy(events, 0, result, 0, events.length);
		TGBeat beat = editor.getBeat();
		result[events.length] = playback.findTime(editor.getMeasure().getNumber() - 1, beat.getStart());
		result[events.length + 1] = playback.getLength();
		return result;
	}

	private static int setTime(double time) {
		double[] position = (time < 0 || playback == null ? null : playback.findPosition(time));
		if (position == null) {
			view.setPlayed(-1, 0);
			return -1;
		}
		view.setPlayed((int) position[0], position[1]);
		return (int) position[0];
	}

	private static String print(int track, boolean showScore, boolean showTablature, double pageZoom, double width, double height, Printer.Pages pages) {
		try {
			Printer.print(editor.getSong(), track, showScore, showTablature, (float) pageZoom, (float) width, (float) height, pages);
			return "";
		} catch (Throwable error) {
			return getMessage(error);
		}
	}
}
