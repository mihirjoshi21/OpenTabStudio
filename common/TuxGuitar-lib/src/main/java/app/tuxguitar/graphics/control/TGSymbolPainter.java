package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.ui.resource.UIPainter;

/**
 * Symbols are drawn with paths, not with a music font: rendering is the same on screen, in pdf and in svg.
 * x: horizontal position of note, y: top of the row
 */
public class TGSymbolPainter {

	private TGSymbolPainter() {
		super();
	}

	private static void begin(TGLayout layout, UIPainter painter, int style) {
		painter.setLineWidth(layout.getLineWidth(1));
		if ((style & UIPainter.PATH_FILL) != 0) {
			painter.setBackground(layout.getDarkColor(layout.getResources().getScoreNoteColor()));
		}
		painter.initPath(style);
	}

	private static void lines(TGLayout layout, UIPainter painter, float x, float y, float... points) {
		float scale = layout.getScale();
		begin(layout, painter, UIPainter.PATH_DRAW);
		painter.moveTo(x + points[0] * scale, y + points[1] * scale);
		for (int i = 2; i < points.length; i += 2) {
			painter.lineTo(x + points[i] * scale, y + points[i + 1] * scale);
		}
		painter.closePath();
	}

	private static void dot(TGLayout layout, UIPainter painter, float x, float y, float size) {
		begin(layout, painter, UIPainter.PATH_FILL);
		painter.moveTo(x, y);
		painter.addCircle(x, y, size * layout.getScale());
		painter.closePath();
	}

	private static void circle(TGLayout layout, UIPainter painter, float x, float y, float size) {
		begin(layout, painter, UIPainter.PATH_DRAW);
		painter.addCircle(x, y, size * layout.getScale());
		painter.closePath();
	}

	private static void text(TGLayout layout, UIPainter painter, String text, float x, float y) {
		painter.drawString(text, x, y + painter.getFMTopLine() + (2f * layout.getScale()));
	}

	public static void paint(TGLayout layout, UIPainter painter, TGArticulation articulation, float x, float y) {
		float scale = layout.getScale();
		switch (articulation) {
			case LEFT_HAND_TAPPING:
				circle(layout, painter, x + 4f * scale, y + 5f * scale, 8.5f);
				lines(layout, painter, x, y, 1.8f, 3f, 6.2f, 3f);
				lines(layout, painter, x, y, 4f, 3f, 4f, 7.6f);
				break;
			case FADE_OUT:
				lines(layout, painter, x, y, 0f, 2f, 10f, 5f, 0f, 8f);
				break;
			case VOLUME_SWELL:
				lines(layout, painter, x, y, 6f, 2f, 0f, 5f, 6f, 8f);
				lines(layout, painter, x, y, 8f, 2f, 14f, 5f, 8f, 8f);
				break;
			case UPPER_MORDENT:
				paintMordent(layout, painter, x, y);
				break;
			case LOWER_MORDENT:
				paintMordent(layout, painter, x, y);
				lines(layout, painter, x, y, 4f, 1f, 4f, 9f);
				break;
			case TURN:
				paintTurn(layout, painter, x, y);
				break;
			case INVERTED_TURN:
				paintTurn(layout, painter, x, y);
				lines(layout, painter, x, y, 5f, 1f, 5f, 9f);
				break;
			case PICK_SCRAPE_DOWN:
				paintPickScrape(layout, painter, x, y, true);
				break;
			case PICK_SCRAPE_UP:
				paintPickScrape(layout, painter, x, y, false);
				break;
			case TENUTO:
				lines(layout, painter, x, y, 0f, 6f, 8f, 6f);
				break;
			case WIDE_VIBRATO:
				lines(layout, painter, x, y, 0f, 8f, 3f, 2f, 6f, 8f, 9f, 2f, 12f, 8f, 15f, 2f);
				break;
			default:
				break;
		}
	}

	/** slides from or to nothing. xLeft and xRight: edges of the note, y: center of the note */
	public static void paintSlides(TGLayout layout, UIPainter painter, TGNoteEffect effect, float xLeft, float xRight, float y) {
		if (effect.hasArticulation(TGArticulation.SLIDE_IN_BELOW)) lines(layout, painter, xLeft, y, -8f, 4f, -1f, -1f);
		if (effect.hasArticulation(TGArticulation.SLIDE_IN_ABOVE)) lines(layout, painter, xLeft, y, -8f, -4f, -1f, 1f);
		if (effect.hasArticulation(TGArticulation.SLIDE_OUT_DOWN)) lines(layout, painter, xRight, y, 1f, -1f, 8f, 4f);
		if (effect.hasArticulation(TGArticulation.SLIDE_OUT_UP)) lines(layout, painter, xRight, y, 1f, 1f, 8f, -4f);
	}

	/** note of slash notation. x, y: top left corner of the space that a normal note uses */
	public static void paintSlash(TGLayout layout, UIPainter painter, float x, float y, boolean fill) {
		float height = layout.getScoreLineSpacing();
		float width = layout.getScoreNoteWidth();
		float thickness = width * (fill ? 0.3f : 0.55f);
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath(fill ? UIPainter.PATH_FILL | UIPainter.PATH_DRAW : UIPainter.PATH_DRAW);
		painter.moveTo(x, y + 1.5f * height);
		painter.lineTo(x + width - thickness, y - 0.5f * height);
		painter.lineTo(x + width, y - 0.5f * height);
		painter.lineTo(x + thickness, y + 1.5f * height);
		painter.lineTo(x, y + 1.5f * height);
		painter.closePath();
	}

	public static void paint(TGLayout layout, UIPainter painter, TGBeatMark mark, float x, float y) {
		float scale = layout.getScale();
		switch (mark) {
			case FERMATA:
				begin(layout, painter, UIPainter.PATH_DRAW);
				painter.moveTo(x - 2f * scale, y + 8f * scale);
				painter.cubicTo(x - 2f * scale, y, x + 10f * scale, y, x + 10f * scale, y + 8f * scale);
				painter.closePath();
				dot(layout, painter, x + 4f * scale, y + 6.5f * scale, 2f);
				break;
			case FERMATA_SHORT:
				lines(layout, painter, x, y, -1f, 8f, 4f, 1f, 9f, 8f);
				dot(layout, painter, x + 4f * scale, y + 6.5f * scale, 2f);
				break;
			case FERMATA_LONG:
				lines(layout, painter, x, y, -2f, 8f, -2f, 2f, 10f, 2f, 10f, 8f);
				dot(layout, painter, x + 4f * scale, y + 6.5f * scale, 2f);
				break;
			case GOLPE_FINGER:
				lines(layout, painter, x, y, 0.5f, 1.5f, 7.5f, 1.5f, 7.5f, 8.5f, 0.5f, 8.5f, 0.5f, 1.5f);
				break;
			case GOLPE_THUMB:
				begin(layout, painter, UIPainter.PATH_FILL);
				painter.addRectangle(x + 0.5f * scale, y + 1.5f * scale, 7f * scale, 7f * scale);
				painter.closePath();
				break;
			case DEAD_SLAP:
				circle(layout, painter, x + 4f * scale, y + 5f * scale, 8.5f);
				lines(layout, painter, x, y, 2f, 3f, 6f, 7f);
				lines(layout, painter, x, y, 2f, 7f, 6f, 3f);
				break;
			case WAH_OPEN:
				circle(layout, painter, x + 4f * scale, y + 5f * scale, 6f);
				break;
			case WAH_CLOSED:
				lines(layout, painter, x, y, 1f, 5f, 7f, 5f);
				lines(layout, painter, x, y, 4f, 2f, 4f, 8f);
				break;
			case RASGUEADO:
				text(layout, painter, "rasg.", x, y);
				break;
		}
	}

	private static void paintMordent(TGLayout layout, UIPainter painter, float x, float y) {
		lines(layout, painter, x, y, -2f, 6.5f, 0f, 3.5f, 3f, 6.5f, 5f, 3.5f, 8f, 6.5f, 10f, 3.5f);
	}

	private static void paintTurn(TGLayout layout, UIPainter painter, float x, float y) {
		float scale = layout.getScale();
		begin(layout, painter, UIPainter.PATH_DRAW);
		painter.moveTo(x + 2f * scale, y + 6f * scale);
		painter.cubicTo(x - 3f * scale, y + 8f * scale, x - 1f * scale, y + 1f * scale, x + 5f * scale, y + 5f * scale);
		painter.cubicTo(x + 11f * scale, y + 9f * scale, x + 13f * scale, y + 2f * scale, x + 8f * scale, y + 4f * scale);
		painter.closePath();
	}

	private static void paintPickScrape(TGLayout layout, UIPainter painter, float x, float y, boolean down) {
		float scale = layout.getScale();
		text(layout, painter, "P.S.", x, y);
		float xArrow = x + painter.getFMWidth("P.S.") + 3f * scale;
		if (down) {
			lines(layout, painter, xArrow, y, 0f, 2f, 7f, 8f, 3.5f, 8f);
			lines(layout, painter, xArrow, y, 7f, 8f, 7f, 4.5f);
		} else {
			lines(layout, painter, xArrow, y, 0f, 8f, 7f, 2f, 3.5f, 2f);
			lines(layout, painter, xArrow, y, 7f, 2f, 7f, 5.5f);
		}
	}

	public static void paintParentheses(TGLayout layout, UIPainter painter, float x1, float x2, float y1, float y2) {
		float width = 2.5f * layout.getScale();
		begin(layout, painter, UIPainter.PATH_DRAW);
		painter.moveTo(x1, y1);
		painter.cubicTo(x1 - width, y1 + (y2 - y1) / 3f, x1 - width, y2 - (y2 - y1) / 3f, x1, y2);
		painter.moveTo(x2, y1);
		painter.cubicTo(x2 + width, y1 + (y2 - y1) / 3f, x2 + width, y2 - (y2 - y1) / 3f, x2, y2);
		painter.closePath();
	}

	/** @return width of the sign */
	public static float paintSign(TGLayout layout, UIPainter painter, TGDirection sign, float x, float y) {
		float scale = layout.getScale();
		boolean twice = (sign == TGDirection.SEGNO_SEGNO || sign == TGDirection.DOUBLE_CODA);
		boolean segno = (sign == TGDirection.SEGNO || sign == TGDirection.SEGNO_SEGNO);
		float width = 14f * scale;
		for (int i = 0; i < (twice ? 2 : 1); i++) {
			if (segno) {
				paintSegno(layout, painter, x + i * width, y);
			} else {
				paintCoda(layout, painter, x + i * width, y);
			}
		}
		return (twice ? 2 : 1) * width;
	}

	private static void paintSegno(TGLayout layout, UIPainter painter, float x, float y) {
		float scale = layout.getScale();
		painter.setLineWidth(layout.getLineWidth(2));
		painter.initPath(UIPainter.PATH_DRAW);
		painter.moveTo(x + 9f * scale, y + 3.5f * scale);
		painter.cubicTo(x + 9f * scale, y, x + 2f * scale, y, x + 2f * scale, y + 3.5f * scale);
		painter.cubicTo(x + 2f * scale, y + 7f * scale, x + 9f * scale, y + 6f * scale, x + 9f * scale, y + 9.5f * scale);
		painter.cubicTo(x + 9f * scale, y + 13f * scale, x + 2f * scale, y + 13f * scale, x + 2f * scale, y + 9.5f * scale);
		painter.closePath();
		lines(layout, painter, x, y, 0.5f, 12f, 10.5f, 1f);
		dot(layout, painter, x + 1f * scale, y + 7f * scale, 1.8f);
		dot(layout, painter, x + 10f * scale, y + 6f * scale, 1.8f);
	}

	private static void paintCoda(TGLayout layout, UIPainter painter, float x, float y) {
		circle(layout, painter, x + 5.5f * layout.getScale(), y + 6.5f * layout.getScale(), 8f);
		lines(layout, painter, x, y, 5.5f, 0.5f, 5.5f, 12.5f);
		lines(layout, painter, x, y, -0.5f, 6.5f, 11.5f, 6.5f);
	}

	public static String getLabel(TGDirection direction) {
		switch (direction) {
			case FINE: return "Fine";
			case TO_CODA: return "To Coda";
			case TO_DOUBLE_CODA: return "To Double Coda";
			default:
				if (!direction.isJump()) return "";
				String label = (direction.getTarget() == null ? "D.C." : (direction.getTarget() == TGDirection.SEGNO ? "D.S." : "D.S.S."));
				if (direction.isAlFine()) label += " al Fine";
				if (direction.getCoda() == TGDirection.CODA) label += " al Coda";
				if (direction.getCoda() == TGDirection.DOUBLE_CODA) label += " al Double Coda";
				return label;
		}
	}
}
