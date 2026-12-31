package app.tuxguitar.io.video;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import app.tuxguitar.awt.graphics.AWTPainter;
import app.tuxguitar.awt.graphics.AWTResourceFactory;
import app.tuxguitar.graphics.control.TGBeatImpl;
import app.tuxguitar.graphics.control.TGController;
import app.tuxguitar.graphics.control.TGFactoryImpl;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.graphics.control.TGLayoutHorizontal;
import app.tuxguitar.graphics.control.TGLayoutStyles;
import app.tuxguitar.graphics.control.TGLayoutVertical;
import app.tuxguitar.graphics.control.TGMeasureImpl;
import app.tuxguitar.graphics.control.TGResourceBuffer;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.ui.resource.UIColorModel;
import app.tuxguitar.ui.resource.UIFontModel;
import app.tuxguitar.ui.resource.UIRectangle;
import app.tuxguitar.ui.resource.UIResourceFactory;

/** Creates the pictures of the video: score, and neck of the guitar */
class TGVideoRenderer implements TGController {

	private static final float REFERENCE_WIDTH = 960;	// a page has this width when scale is 1
	private static final Color TITLE_BACKGROUND = new Color(0x20, 0x24, 0x2c);

	private final TGVideoSettings settings;
	private final TGSongManager songManager;
	private final TGSong song;
	private final TGResourceBuffer resourceBuffer = new TGResourceBuffer();
	private final UIResourceFactory resourceFactory = new AWTResourceFactory();
	private final TGLayoutStyles styles;
	private final TGLayout layout;
	private final int track;
	private final TGVideoFretBoard fretBoard;
	private final BufferedImage page;		// without played beat
	private final BufferedImage picture;
	private final int top;
	private final int bottom;

	private float scrollX;
	private float scrollY;
	private boolean painted;
	private int measureIndex = -1;			// what is played
	private long tick;

	TGVideoRenderer(TGSong song, TGVideoSettings settings) {
		this.settings = settings;
		this.songManager = new TGSongManager(new TGFactoryImpl());
		this.song = song.clone(this.songManager.getFactory());
		this.track = this.findTrack();
		float scale = settings.getWidth() / REFERENCE_WIDTH * settings.getZoom() / 100f;
		this.styles = createStyles();
		int style = (settings.isScore() ? TGLayout.DISPLAY_SCORE : 0)
			| (settings.isTablature() ? TGLayout.DISPLAY_TABLATURE : 0)
			| (settings.isCompact() ? TGLayout.DISPLAY_COMPACT : 0)
			| (settings.isChordName() ? TGLayout.DISPLAY_CHORD_NAME : 0)
			| (settings.isChordDiagram() ? TGLayout.DISPLAY_CHORD_DIAGRAM : 0)
			| (settings.isMultiTrack() ? TGLayout.DISPLAY_MULTITRACK : 0)
			| TGLayout.HIGHLIGHT_PLAYED_BEAT;
		this.layout = (settings.isLinear() ? new TGLayoutHorizontal(this, style) : new TGLayoutVertical(this, style));
		this.layout.loadStyles(scale);
		this.layout.updateSong();
		TGTrack tgTrack = this.song.getTrack(this.track - 1);
		this.fretBoard = (settings.isFretBoard() && !tgTrack.isPercussion() && tgTrack.stringCount() > 0 ? new TGVideoFretBoard(tgTrack) : null);
		this.page = new BufferedImage(settings.getWidth(), settings.getHeight(), BufferedImage.TYPE_INT_RGB);
		this.picture = new BufferedImage(settings.getWidth(), settings.getHeight(), BufferedImage.TYPE_INT_RGB);
		this.top = (getTitle().isEmpty() ? 0 : Math.round(settings.getHeight() * 0.055f));
		this.bottom = settings.getHeight() - (this.fretBoard == null ? 0 : Math.round(settings.getHeight() * 0.24f));
	}

	private int findTrack() {
		if (this.settings.getTrack() > this.song.countTracks()) {
			throw new IllegalArgumentException("there are only " + this.song.countTracks() + " tracks");
		}
		if (this.settings.getTrack() > 0) {
			return this.settings.getTrack();
		}
		for (int i = 0; i < this.song.countTracks(); i++) {
			if (!this.song.getTrack(i).isPercussion()) {
				return i + 1;
			}
		}
		return 1;
	}

	private String getTitle() {
		String title = (this.song.getName() == null ? "" : this.song.getName().trim());
		String artist = (this.song.getArtist() == null ? "" : this.song.getArtist().trim());
		return (title.isEmpty() || artist.isEmpty() ? title + artist : title + " - " + artist);
	}

	/** @param measureIndex -1 if nothing is played. @return the same array is used for all pictures */
	int[] paint(int measureIndex, long tick) {
		this.measureIndex = -1;
		int index = Math.max(0, measureIndex);
		if (!this.painted) {
			this.paintPage();
		}
		if (this.scrollTo((TGMeasureImpl) this.song.getTrack(this.track - 1).getMeasure(index))) {
			this.paintPage();
		}
		Graphics2D graphics = this.picture.createGraphics();
		graphics.drawImage(this.page, 0, 0, null);
		if (measureIndex >= 0) {
			this.measureIndex = measureIndex;
			this.tick = tick;
			AWTPainter painter = this.createPainter(this.picture);
			for (int i = 0; i < this.song.countTracks(); i++) {
				TGTrack tgTrack = this.song.getTrack(i);
				if (this.settings.isMultiTrack() || tgTrack.getNumber() == this.track) {
					TGMeasureImpl measure = (TGMeasureImpl) tgTrack.getMeasure(measureIndex);
					if (!measure.isOutOfBounds()) {
						measure.paintMeasure(this.layout, painter);	// with stems, they are not painted by play mode
						this.layout.paintPlayMode(painter, measure, (TGBeatImpl) this.getPlayedBeat(measure));
					}
				}
			}
			painter.dispose();
		}
		if (this.fretBoard != null) {
			TGBeat beat = (measureIndex < 0 ? null : this.getPlayedBeat(this.song.getTrack(this.track - 1).getMeasure(measureIndex)));
			this.fretBoard.paint(graphics, beat, 0, this.bottom, this.settings.getWidth(), this.settings.getHeight() - this.bottom);
		}
		graphics.dispose();
		return ((java.awt.image.DataBufferInt) this.picture.getRaster().getDataBuffer()).getData();
	}

	private TGBeat getPlayedBeat(TGMeasure measure) {
		TGBeat played = null;
		for (TGBeat beat : measure.getBeats()) {
			if (beat.getStart() <= this.tick && (played == null || beat.getStart() > played.getStart())) {
				played = beat;
			}
		}
		return played;
	}

	/** only the area between the title and the neck */
	private AWTPainter createPainter(BufferedImage image) {
		Graphics2D graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		graphics.clipRect(0, this.top, this.settings.getWidth(), this.bottom - this.top);
		graphics.translate(0, this.top);
		return new AWTPainter(graphics);
	}

	private void paintPage() {
		Graphics2D graphics = this.page.createGraphics();
		graphics.setColor(Color.WHITE);
		graphics.fillRect(0, 0, this.page.getWidth(), this.page.getHeight());
		if (this.top > 0) {
			graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			graphics.setColor(TITLE_BACKGROUND);
			graphics.fillRect(0, 0, this.page.getWidth(), this.top);
			graphics.setColor(Color.WHITE);
			graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.round(this.top * 0.55f)));
			FontMetrics metrics = graphics.getFontMetrics();
			graphics.drawString(getTitle(), Math.max(4, (this.page.getWidth() - metrics.stringWidth(getTitle())) / 2), (this.top + metrics.getAscent() - metrics.getDescent()) / 2);
		}
		graphics.dispose();
		AWTPainter painter = this.createPainter(this.page);
		this.layout.paint(painter, new UIRectangle(0, 0, this.settings.getWidth(), this.bottom - this.top), -this.scrollX, -this.scrollY);
		painter.dispose();
		this.painted = true;
	}

	/** @return true if page has to be painted again */
	private boolean scrollTo(TGMeasureImpl measure) {
		float x = measure.getPosX();
		float y = measure.getPosY();
		float width = measure.getWidth(this.layout);
		float height = measure.getTs().getSize();
		boolean scroll = false;
		if (this.settings.isLinear()) {
			// next measure has to be visible too
			if (x < 0 || (x + width > this.settings.getWidth() && x > this.layout.getFirstMeasureSpacing() + 1)) {
				this.scrollX = Math.max(0, this.scrollX + x - this.layout.getFirstMeasureSpacing());
				scroll = true;
			}
		}
		if (!this.settings.isLinear() || !this.settings.isMultiTrack()) {
			if (y < 0 || (y + height > this.bottom - this.top && y > this.layout.getFirstTrackSpacing() + 1)) {
				this.scrollY = Math.max(0, this.scrollY + y - this.layout.getFirstTrackSpacing());
				scroll = true;
			}
		}
		return scroll;
	}

	void dispose() {
		this.resourceBuffer.disposeAllResources();
	}

	private static TGLayoutStyles createStyles() {
		TGLayoutStyles styles = new TGLayoutStyles();
		styles.setBufferEnabled(true);
		styles.setStringSpacing(10);
		styles.setScoreLineSpacing(8);
		styles.setFirstMeasureSpacing(20);
		styles.setMinBufferSeparator(20);
		styles.setMinTopSpacing(30);
		styles.setMinScoreTabSpacing(20);
		styles.setFirstTrackSpacing(20);
		styles.setTrackSpacing(10);
		styles.setFirstNoteSpacing(10f);
		styles.setMeasureLeftSpacing(15f);
		styles.setMeasureRightSpacing(15f);
		styles.setClefSpacing(30f);
		styles.setKeySignatureSpacing(15f);
		styles.setTimeSignatureSpacing(15f);
		styles.setChordFretIndexSpacing(8);
		styles.setChordStringSpacing(5);
		styles.setChordFretSpacing(6);
		styles.setChordNoteSize(4);
		styles.setChordLineWidth(1);
		styles.setRepeatEndingSpacing(20);
		styles.setTextSpacing(15);
		styles.setMarkerSpacing(15);
		styles.setLoopMarkerSpacing(5);
		styles.setDivisionTypeSpacing(10);
		styles.setEffectSpacing(8);
		styles.setPickStrokeSpacing(8);
		styles.setBendSpacing(8);
		styles.setLineWidths(new float[] {0, 1, 2, 3, 4, 5});
		styles.setDurationWidths(new float[] {30f, 25f, 21f, 20f, 19f, 18f});
		styles.setDefaultFont(new UIFontModel("SansSerif", 10, false, false));
		styles.setNoteFont(new UIFontModel("SansSerif", 10, false, false));
		styles.setLyricFont(new UIFontModel("SansSerif", 10, false, false));
		styles.setTextFont(new UIFontModel("SansSerif", 10, false, false));
		styles.setMarkerFont(new UIFontModel("SansSerif", 10, false, false));
		styles.setGraceFont(new UIFontModel("SansSerif", 8, false, false));
		styles.setChordFont(new UIFontModel("SansSerif", 10, false, false));
		styles.setChordFretFont(new UIFontModel("SansSerif", 8, false, false));
		styles.setForegroundColor(new UIColorModel(0, 0, 0));
		styles.setBackgroundColor(new UIColorModel(255, 255, 255));
		styles.setBackgroundColorPlaying(new UIColorModel(255, 252, 235));
		styles.setLineColor(new UIColorModel(160, 160, 160));
		styles.setLineColorInvalid(new UIColorModel(160, 160, 160));
		styles.setScoreNoteColor(new UIColorModel(20, 20, 20));
		styles.setTabNoteColor(new UIColorModel(20, 20, 20));
		styles.setPlayNoteColor(new UIColorModel(220, 60, 0));
		styles.setSelectionColor(new UIColorModel(0, 0, 255));
		styles.setLoopSMarkerColor(new UIColorModel(0, 0, 0));
		styles.setLoopEMarkerColor(new UIColorModel(0, 0, 0));
		styles.setMeasureNumberColor(new UIColorModel(200, 0, 0));
		return styles;
	}

	// ---- TGController

	public UIResourceFactory getResourceFactory() {
		return this.resourceFactory;
	}

	public TGResourceBuffer getResourceBuffer() {
		return this.resourceBuffer;
	}

	public TGSongManager getSongManager() {
		return this.songManager;
	}

	public TGSong getSong() {
		return this.song;
	}

	public TGLayoutStyles getStyles() {
		return this.styles;
	}

	public int getTrackSelection() {
		return (this.settings.isMultiTrack() ? -1 : this.track);
	}

	public boolean isRunning(TGBeat beat) {
		return (this.isRunning(beat.getMeasure()) && this.getPlayedBeat(beat.getMeasure()) == beat);
	}

	public boolean isRunning(TGMeasure measure) {
		return (this.measureIndex >= 0 && measure.getNumber() == this.measureIndex + 1);
	}

	public boolean isLoopSHeader(TGMeasureHeader measureHeader) {
		return false;
	}

	public boolean isLoopEHeader(TGMeasureHeader measureHeader) {
		return false;
	}
}
