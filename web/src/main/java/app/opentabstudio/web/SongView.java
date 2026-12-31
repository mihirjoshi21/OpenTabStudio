package app.opentabstudio.web;

import app.tuxguitar.graphics.control.TGBeatImpl;
import app.tuxguitar.graphics.control.TGController;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.graphics.control.TGLayoutStyles;
import app.tuxguitar.graphics.control.TGLayoutVertical;
import app.tuxguitar.graphics.control.TGMeasureImpl;
import app.tuxguitar.graphics.control.TGNoteImpl;
import app.tuxguitar.graphics.control.TGResourceBuffer;
import app.tuxguitar.graphics.control.TGTrackSpacing;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.ui.resource.UIColorModel;
import app.tuxguitar.ui.resource.UIFontModel;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.resource.UIRectangle;
import app.tuxguitar.ui.resource.UIResourceFactory;

/** one song on the page, drawn with the layout of the application */
public class SongView implements TGController {

	private static final UIColorModel CARET = new UIColorModel(0xd2, 0x5f, 0x0a);
	private static final UIColorModel SELECTION = new UIColorModel(0x1d, 0x8f, 0xa6);
	private static final UIColorModel PLAYED = new UIColorModel(0xee, 0x7a, 0x2b);

	private final Editor editor;
	private final TGSong song;
	private final TGSongManager manager;
	private final TGResourceBuffer buffer = new TGResourceBuffer();
	private final UIResourceFactory factory = new CanvasPainter.Factory();
	private final TGLayoutStyles styles = createStyles();
	private final TGLayout layout;
	private int track = 1;	// -1 for all of them

	private float scrolled;	// position of the last drawing
	private int playedMeasure = -1;
	private double playedTick;
	private int loopStart = -1;	// indexes of measures
	private int loopEnd = -1;

	public SongView(Editor editor) {
		this.editor = editor;
		this.song = editor.getSong();
		this.manager = editor.getManager();
		this.layout = new TGLayoutVertical(this, TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE | TGLayout.DISPLAY_COMPACT
			| TGLayout.DISPLAY_CHORD_NAME | TGLayout.DISPLAY_CHORD_DIAGRAM);
		this.layout.loadStyles();
		this.layout.updateSong();
	}

	/** computes sizes again after a change */
	public void update() {
		int measure = this.editor.getChangedMeasure();
		if (measure > 0) {
			this.layout.updateMeasureNumber(measure);
		} else if (measure == 0) {
			this.layout.updateSong();
		}
		if (this.track > 0) {
			this.track = this.editor.getTrack().getNumber();
		}
	}

	/** @param all true to see all tracks, else only the one of the caret */
	public void show(boolean all, boolean score, boolean tablature) {
		int style = this.layout.getStyle() & ~(TGLayout.DISPLAY_MULTITRACK | TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE);
		this.track = (all ? -1 : this.editor.getTrack().getNumber());
		this.layout.setStyle(style | (all ? TGLayout.DISPLAY_MULTITRACK : 0) | (score ? TGLayout.DISPLAY_SCORE : 0) | (tablature || !score ? TGLayout.DISPLAY_TABLATURE : 0));
		this.layout.updateSong();
	}

	public void setZoom(float zoom) {
		this.layout.loadStyles(zoom);
		this.layout.updateSong();
	}

	/** @param measure index of the measure which is played, -1 for none */
	public void setPlayed(int measure, double tick) {
		this.playedMeasure = measure;
		this.playedTick = tick;
	}

	/** @param start index of the first measure which is repeated, -1 for none */
	public void setLoop(int start, int end) {
		this.loopStart = start;
		this.loopEnd = end;
	}

	/** @return height of the whole song */
	public float paint(UIPainter painter, float width, float height, float scroll) {
		UIRectangle area = new UIRectangle(0, 0, width, height);
		this.scrolled = scroll;
		this.layout.fillBackground(painter, area);
		this.layout.paint(painter, area, 0, -scroll);
		if (this.playedMeasure >= 0) {
			this.paintPlayed(painter);
		} else {
			this.paintCaret(painter);
		}
		return this.layout.getHeight();
	}

	private float getX(TGBeat beat) {
		TGMeasureImpl measure = (TGMeasureImpl) beat.getMeasure();
		return measure.getPosX() + measure.getHeaderImpl().getLeftSpacing(this.layout) + ((TGBeatImpl) beat).getPosX() + ((TGBeatImpl) beat).getSpacing(this.layout);
	}

	private void fill(UIPainter painter, UIColorModel color, int alpha, float x, float y, float width, float height) {
		painter.setBackground(this.factory.createColor(color));
		painter.setAlpha(alpha);
		painter.initPath(UIPainter.PATH_FILL);
		painter.addRectangle(x, y, width, height);
		painter.closePath();
		painter.setAlpha(255);
	}

	private void paintCaret(UIPainter painter) {
		TGMeasureImpl measure = (TGMeasureImpl) this.editor.getMeasure();
		TGBeatImpl beat = (TGBeatImpl) this.editor.getBeat();
		if (this.editor.isSelection()) {
			for (int i = 0; i < measure.getTrack().countMeasures(); i ++) {
				TGMeasureImpl other = (TGMeasureImpl) measure.getTrack().getMeasure(i);
				if (other.isOutOfBounds() || other.getTs() == null) {
					continue;
				}
				for (TGBeat selected : other.getBeats()) {
					if (this.editor.isSelected(selected)) {
						float left = this.getX(selected) - 6 * this.layout.getScale();
						this.fill(painter, SELECTION, 60, left, other.getPosY(), Math.max(16 * this.layout.getScale(), ((TGBeatImpl) selected).getMinimumWidth()), other.getTs().getSize());
					}
				}
			}
		}
		if (measure.isOutOfBounds() || measure.getTs() == null) {
			return;
		}
		float x = this.getX(beat);
		float size = this.layout.getStringSpacing();
		painter.setLineWidth(1.5f);
		painter.setForeground(this.factory.createColor(CARET));
		if ((this.layout.getStyle(measure.getTrack()) & TGLayout.DISPLAY_TABLATURE) != 0) {
			float y = measure.getPosY() + measure.getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) + (this.editor.getString() - 1) * size;
			float width = size * 1.7f;
			this.fill(painter, CARET, 40, x - width / 2 + 3 * this.layout.getScale(), y - size * 0.75f, width, size * 1.5f);
			painter.initPath();
			painter.addRectangle(x - width / 2 + 3 * this.layout.getScale(), y - size * 0.75f, width, size * 1.5f);
			painter.closePath();
		} else {
			this.fill(painter, CARET, 50, x - 2, measure.getPosY() + measure.getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - size, this.layout.getScoreNoteWidth() + 4,
				this.layout.getScoreLineSpacing() * 4 + size * 2);
		}
		painter.setLineWidth(1);
	}

	/** a line which moves, on all tracks which are visible */
	private void paintPlayed(UIPainter painter) {
		for (int i = 0; i < this.song.countTracks(); i ++) {
			TGMeasureImpl measure = (TGMeasureImpl) this.song.getTrack(i).getMeasure(this.playedMeasure);
			if ((this.track > 0 && this.track != i + 1) || measure.isOutOfBounds() || measure.getTs() == null) {
				continue;
			}
			// between two beats, position depends on time
			float x = measure.getPosX() + measure.getHeaderImpl().getLeftSpacing(this.layout);
			float next = measure.getPosX() + measure.getWidth(this.layout) + measure.getSpacing();
			double start = measure.getStart();
			double end = measure.getStart() + measure.getLength();
			for (TGBeat beat : measure.getBeats()) {
				if (beat.getStart() <= this.playedTick) {
					x = this.getX(beat);
					start = beat.getStart();
				} else {
					next = this.getX(beat);
					end = beat.getStart();
					break;
				}
			}
			x += (next - x) * (float) Math.max(0, Math.min(1, (this.playedTick - start) / Math.max(1, end - start)));
			this.fill(painter, PLAYED, 28, measure.getPosX(), measure.getPosY(), measure.getWidth(this.layout) + measure.getSpacing(), measure.getTs().getSize());
			this.fill(painter, PLAYED, 200, x, measure.getPosY(), Math.max(2, 2 * this.layout.getScale()), measure.getTs().getSize());
		}
	}

	/** @return top and height of the measure which is played, or of the one of the caret, in the whole song */
	public float[] getVisiblePart() {
		int index = (this.playedMeasure >= 0 ? this.playedMeasure : this.editor.getMeasure().getNumber() - 1);
		TGMeasureImpl measure = (TGMeasureImpl) this.editor.getTrack().getMeasure(index);
		if (measure.getTs() == null) {
			return new float[] { 0, 0 };
		}
		return new float[] { measure.getPosY() + this.scrolled, measure.getTs().getSize() };
	}

	/** moves the caret to a point of the last drawing */
	public boolean moveTo(float x, float y, boolean extend) {
		int number = this.layout.getTrackNumberAt(y);
		if (number < 1) {
			return false;
		}
		TGMeasureImpl measure = null;
		for (int i = 0; i < this.song.countMeasureHeaders(); i ++) {
			TGMeasureImpl other = (TGMeasureImpl) this.song.getTrack(number - 1).getMeasure(i);
			if (!other.isOutOfBounds() && other.getTs() != null && y >= other.getPosY() && y <= other.getPosY() + other.getTs().getSize()
				&& (measure == null || x >= other.getPosX())) {
				measure = other;
			}
		}
		if (measure == null) {
			return false;
		}
		TGBeat nearest = null;
		for (TGBeat beat : measure.getBeats()) {
			boolean empty = beat.getVoice(this.editor.getVoice()).isEmpty();
			float distance = Math.abs(x - this.getX(beat) - 3 * this.layout.getScale());
			if (nearest == null || (!empty && distance < Math.abs(x - this.getX(nearest) - 3 * this.layout.getScale()))) {
				nearest = beat;
			}
		}
		int string = this.editor.getString();
		if ((this.layout.getStyle(measure.getTrack()) & TGLayout.DISPLAY_TABLATURE) != 0) {
			float top = measure.getPosY() + measure.getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE);
			if (y >= top - this.layout.getStringSpacing()) {
				string = Math.round((y - top) / this.layout.getStringSpacing()) + 1;
			}
		} else {
			for (int i = 0; i < nearest.countVoices(); i ++) {
				float distance = Float.MAX_VALUE;
				for (TGNote note : nearest.getVoice(i).getNotes()) {
					float noteY = measure.getPosY() + measure.getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) + ((TGNoteImpl) note).getScorePosY();
					if (Math.abs(y - noteY) < distance) {
						distance = Math.abs(y - noteY);
						string = note.getString();
					}
				}
			}
		}
		this.editor.moveTo(measure, nearest, string, extend);
		return true;
	}

	static TGLayoutStyles createStyles() {
		TGLayoutStyles styles = new TGLayoutStyles();
		styles.setBufferEnabled(false);
		styles.setStringSpacing(10);
		styles.setScoreLineSpacing(8);
		styles.setFirstMeasureSpacing(20);
		styles.setMinBufferSeparator(20);
		styles.setMinTopSpacing(30);
		styles.setMinScoreTabSpacing(20);
		styles.setFirstTrackSpacing(20);
		styles.setTrackSpacing(10);
		styles.setFirstNoteSpacing(10);
		styles.setMeasureLeftSpacing(15);
		styles.setMeasureRightSpacing(15);
		styles.setClefSpacing(30);
		styles.setKeySignatureSpacing(15);
		styles.setTimeSignatureSpacing(15);
		styles.setChordFretIndexSpacing(8);
		styles.setChordStringSpacing(5);
		styles.setChordFretSpacing(6);
		styles.setChordNoteSize(4);
		styles.setRepeatEndingSpacing(20);
		styles.setTextSpacing(15);
		styles.setMarkerSpacing(15);
		styles.setLoopMarkerSpacing(5);
		styles.setDivisionTypeSpacing(10);
		styles.setEffectSpacing(8);
		styles.setLineWidths(new float[] { 0, 1, 2, 3, 4, 5 });
		styles.setDurationWidths(new float[] { 30, 25, 21, 20, 19, 18 });
		UIFontModel normal = new UIFontModel("Default", 10, false, false);
		UIFontModel small = new UIFontModel("Default", 8, false, false);
		styles.setDefaultFont(normal);
		styles.setNoteFont(normal);
		styles.setLyricFont(normal);
		styles.setTextFont(normal);
		styles.setMarkerFont(normal);
		styles.setGraceFont(small);
		styles.setChordFont(normal);
		styles.setChordFretFont(small);
		UIColorModel black = new UIColorModel(0, 0, 0);
		UIColorModel dark = new UIColorModel(48, 48, 48);
		UIColorModel line = new UIColorModel(190, 190, 190);
		styles.setForegroundColor(black);
		styles.setBackgroundColor(new UIColorModel(255, 255, 255));
		styles.setLineColor(line);
		styles.setLineColorInvalid(line);
		styles.setScoreNoteColor(dark);
		styles.setTabNoteColor(dark);
		styles.setPlayNoteColor(dark);
		styles.setLoopSMarkerColor(black);
		styles.setLoopEMarkerColor(black);
		styles.setMeasureNumberColor(new UIColorModel(160, 60, 20));
		return styles;
	}

	public UIResourceFactory getResourceFactory() {
		return this.factory;
	}

	public TGResourceBuffer getResourceBuffer() {
		return this.buffer;
	}

	public TGSongManager getSongManager() {
		return this.manager;
	}

	public TGSong getSong() {
		return this.song;
	}

	public TGLayoutStyles getStyles() {
		return this.styles;
	}

	public int getTrackSelection() {
		return this.track;
	}

	public boolean isRunning(TGBeat beat) {
		return false;
	}

	public boolean isRunning(TGMeasure measure) {
		return false;
	}

	public boolean isLoopSHeader(TGMeasureHeader measureHeader) {
		return measureHeader.getNumber() == this.loopStart + 1;
	}

	public boolean isLoopEHeader(TGMeasureHeader measureHeader) {
		return measureHeader.getNumber() == this.loopEnd + 1;
	}
}
