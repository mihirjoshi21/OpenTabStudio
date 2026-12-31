// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGText;
import app.tuxguitar.ui.resource.UIPainter;

public class TGTextImpl extends TGText{

	private static final float CHARACTER_WIDTH = 0.65f;	// average, relative to the height of the font

	private int row;	// texts which overlap are not on the same row

	public void paint(TGLayout layout,UIPainter painter,float fromX, float fromY){
		TGBeatImpl beat = (TGBeatImpl)getBeat();
		TGMeasureImpl measure = beat.getMeasureImpl();
		float x = fromX + beat.getSpacing(layout) + beat.getPosX();
		float y = fromY + measure.getTs().getPosition(TGTrackSpacing.POSITION_TEXT);
		layout.setTextStyle(painter);
		// text can go on in the next measures, but never after the last one of the line
		float right = fromX - measure.getHeaderImpl().getLeftSpacing(layout) + measure.getLineEnd(layout) - measure.getPosX();
		x = Math.max(Math.min(x, right - painter.getFMWidth(getValue())), Math.min(x, fromX));
		painter.drawString(getValue(), x, y + (this.row * layout.getTextSpacing()));
	}

	private float getBeatX(TGLayout layout) {
		TGBeatImpl beat = (TGBeatImpl) getBeat();
		return beat.getSpacing(layout) + beat.getPosX();
	}

	/** position in the measure, measure bar is 0 */
	public float getEstimatedX(TGLayout layout) {
		return ((TGBeatImpl) getBeat()).getMeasureImpl().getHeaderImpl().getLeftSpacing(layout) + getBeatX(layout);
	}

	/** there is no painter yet when rows are defined */
	public float getEstimatedWidth(TGLayout layout) {
		return getValue().length() * layout.getComponent().getStyles().getTextFont().getHeight() * CHARACTER_WIDTH * layout.getScale();
	}

	public int getRow() {
		return this.row;
	}

	public void setRow(int row) {
		this.row = row;
	}
}
