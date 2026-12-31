package app.tuxguitar.io.video;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;

import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGTrack;

/** Neck of the guitar, with the notes of a beat */
class TGVideoFretBoard {

	private static final Color BACKGROUND = new Color(0x3b, 0x2a, 0x20);
	private static final Color FRETS = new Color(0xb8, 0xb8, 0xb0);
	private static final Color NUT = new Color(0xee, 0xe8, 0xd8);
	private static final Color INLAYS = new Color(0x8c, 0x7a, 0x68);
	private static final Color STRINGS = new Color(0xe0, 0xd8, 0xc0);
	private static final Color NOTES = new Color(0xff, 0x9a, 0x1f);
	private static final int MIN_FRETS = 12;

	private final TGTrack track;
	private final int frets;

	TGVideoFretBoard(TGTrack track) {
		this.track = track;
		int highest = MIN_FRETS;
		for (int m = 0; m < track.countMeasures(); m++) {
			TGMeasure measure = track.getMeasure(m);
			for (TGBeat beat : measure.getBeats()) {
				for (int v = 0; v < beat.countVoices(); v++) {
					for (TGNote note : beat.getVoice(v).getNotes()) {
						highest = Math.max(highest, note.getValue());
					}
				}
			}
		}
		this.frets = highest;
	}

	void paint(Graphics2D graphics, TGBeat beat, double x, double y, double width, double height) {
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		graphics.setColor(BACKGROUND);
		graphics.fill(new Rectangle2D.Double(x, y, width, height));

		// notes of open strings are before the nut
		double nut = x + width / (this.frets + 1.5);
		double end = x + width - 4;
		int strings = this.track.stringCount();
		double numbers = height * 0.12;
		double stringSpacing = (height - numbers) / strings;

		for (int fret = 1; fret <= this.frets; fret++) {
			double center = (getFret(fret - 1, nut, end) + getFret(fret, nut, end)) / 2;
			double size = stringSpacing * 0.35;
			graphics.setColor(INLAYS);
			if (fret % 12 == 0) {
				double offset = (height - numbers) * 0.25;
				graphics.fill(new Ellipse2D.Double(center - size / 2, y + (height - numbers) / 2 - offset - size / 2, size, size));
				graphics.fill(new Ellipse2D.Double(center - size / 2, y + (height - numbers) / 2 + offset - size / 2, size, size));
			} else if (fret % 12 == 3 || fret % 12 == 5 || fret % 12 == 7 || fret % 12 == 9) {
				graphics.fill(new Ellipse2D.Double(center - size / 2, y + (height - numbers) / 2 - size / 2, size, size));
			}
			if (fret % 12 == 0 || fret % 12 == 3 || fret % 12 == 5 || fret % 12 == 7 || fret % 12 == 9) {
				graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, (int) Math.max(8, numbers * 0.8)));
				drawCentered(graphics, String.valueOf(fret), center, y + height - numbers * 0.6);
			}
			graphics.setColor(FRETS);
			graphics.setStroke(new BasicStroke(2f));
			graphics.draw(new Line2D.Double(getFret(fret, nut, end), y + 2, getFret(fret, nut, end), y + height - numbers));
		}
		graphics.setColor(NUT);
		graphics.setStroke(new BasicStroke(5f));
		graphics.draw(new Line2D.Double(nut, y + 2, nut, y + height - numbers));
		for (int string = 1; string <= strings; string++) {
			graphics.setColor(STRINGS);
			graphics.setStroke(new BasicStroke(1f + 2.5f * (string - 1) / Math.max(1, strings - 1)));
			double position = y + (string - 0.5) * stringSpacing;
			graphics.draw(new Line2D.Double(nut, position, x + width, position));
		}
		if (beat == null) {
			return;
		}
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote note : beat.getVoice(v).getNotes()) {
				double size = Math.min(stringSpacing * 0.9, (getFret(this.frets, nut, end) - getFret(this.frets - 1, nut, end)) * 1.3);
				double center = (note.getValue() == 0 ? (x + nut) / 2 : (getFret(note.getValue() - 1, nut, end) + getFret(note.getValue(), nut, end)) / 2);
				double position = y + (note.getString() - 0.5) * stringSpacing;
				graphics.setColor(NOTES);
				graphics.fill(new Ellipse2D.Double(center - size / 2, position - size / 2, size, size));
				graphics.setColor(Color.BLACK);
				graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.max(8, size * 0.6)));
				drawCentered(graphics, note.getEffect().isDeadNote() ? "X" : String.valueOf(note.getValue()), center, position);
			}
		}
	}

	private static void drawCentered(Graphics2D graphics, String text, double x, double y) {
		FontMetrics metrics = graphics.getFontMetrics();
		graphics.drawString(text, (float) (x - metrics.stringWidth(text) / 2.0), (float) (y + (metrics.getAscent() - metrics.getDescent()) / 2.0));
	}

	/** frets are closer near the body, less than on a real guitar: numbers stay readable */
	private double getFret(int fret, double nut, double end) {
		double ratio = 40;
		return nut + (end - nut) * (1 - Math.pow(2, -fret / ratio)) / (1 - Math.pow(2, -this.frets / ratio));
	}
}
