package app.opentabstudio.web;

import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.canvas.CanvasRenderingContext2D;

import app.tuxguitar.graphics.control.TGFactoryImpl;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.graphics.control.print.TGPrintController;
import app.tuxguitar.graphics.control.print.TGPrintDocument;
import app.tuxguitar.graphics.control.print.TGPrintLayout;
import app.tuxguitar.graphics.control.print.TGPrintSettings;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.ui.resource.UIInset;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.resource.UISize;

/** pages of a song, one canvas for each */
public class Printer implements TGPrintDocument {

	private static final float MARGIN = 34;

	@JSFunctor
	public interface Pages extends JSObject {
		/** @return where the next page is drawn */
		CanvasRenderingContext2D add();
	}

	private final Pages pages;
	private final UISize size;
	private final CanvasPainter painter;

	private Printer(Pages pages, float width, float height) {
		this.pages = pages;
		this.size = new UISize(width, height);
		this.painter = new CanvasPainter(pages.add());
	}

	/** @param track number of the track, 0 for all of them */
	public static void print(TGSong song, int track, boolean score, boolean tablature, float zoom, float width, float height, Pages pages) {
		TGSongManager manager = new TGSongManager(new TGFactoryImpl());
		TGSong copy = song.clone(manager.getFactory());
		int style = TGLayout.DISPLAY_CHORD_NAME | TGLayout.DISPLAY_CHORD_DIAGRAM | TGLayout.DISPLAY_COMPACT | TGLayout.DISPLAY_MODE_BLACK_WHITE
			| (score ? TGLayout.DISPLAY_SCORE : 0) | (tablature || !score ? TGLayout.DISPLAY_TABLATURE : 0);
		TGPrintSettings settings = new TGPrintSettings(track == 0 ? TGPrintSettings.ALL_TRACKS : track, 1, song.countMeasureHeaders(), style);
		TGPrintLayout layout = new TGPrintLayout(new TGPrintController(copy, manager, new CanvasPainter.Factory(), SongView.createStyles()), settings);
		layout.loadStyles(zoom);
		layout.updateSong();
		layout.makeDocument(new Printer(pages, width, height));
	}

	public void start() {
	}

	public void finish() {
	}

	public void pageStart() {
		this.painter.setContext(this.pages.add());
	}

	public void pageFinish() {
	}

	public boolean isPaintable(int page) {
		return true;
	}

	public boolean isTransparentBackground() {
		return true;
	}

	public UIPainter getPainter() {
		return this.painter;
	}

	public UISize getSize() {
		return this.size;
	}

	public UIInset getMargins() {
		return new UIInset(MARGIN, MARGIN, MARGIN, MARGIN);
	}
}
