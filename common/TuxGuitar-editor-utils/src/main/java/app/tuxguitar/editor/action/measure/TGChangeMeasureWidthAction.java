package app.tuxguitar.editor.action.measure;

import java.util.LinkedHashSet;
import java.util.Set;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.util.TGBeatRange;
import app.tuxguitar.util.TGContext;

/** Makes the selected measures wider or narrower on the score */
public class TGChangeMeasureWidthAction extends TGActionBase {

	public static final String NAME_WIDER = "action.measure.width.wider";
	public static final String NAME_NARROWER = "action.measure.width.narrower";
	public static final String NAME_DEFAULT = "action.measure.width.default";

	private static final int STEP = 10;

	private final int step;

	private TGChangeMeasureWidthAction(TGContext context, String name, int step) {
		super(context, name);
		this.step = step;
	}

	public static TGChangeMeasureWidthAction[] createAll(TGContext context) {
		return new TGChangeMeasureWidthAction[] {
			new TGChangeMeasureWidthAction(context, NAME_WIDER, STEP),
			new TGChangeMeasureWidthAction(context, NAME_NARROWER, -STEP),
			new TGChangeMeasureWidthAction(context, NAME_DEFAULT, 0)
		};
	}

	protected void processAction(TGActionContext context) {
		Set<TGMeasureHeader> headers = new LinkedHashSet<TGMeasureHeader>();
		headers.add((TGMeasureHeader) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_HEADER));
		TGBeatRange beats = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT_RANGE);
		if (beats != null) {
			for (TGBeat beat : beats.getBeats()) {
				headers.add(beat.getMeasure().getHeader());
			}
		}
		for (TGMeasureHeader header : headers) {
			header.setWidthPercent(this.step == 0 ? TGMeasureHeader.DEFAULT_WIDTH_PERCENT : header.getWidthPercent() + this.step);
		}
	}
}
