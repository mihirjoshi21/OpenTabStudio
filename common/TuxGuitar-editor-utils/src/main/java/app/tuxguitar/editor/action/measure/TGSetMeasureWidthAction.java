package app.tuxguitar.editor.action.measure;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.util.TGContext;

/** Changes the space that one measure takes on the score */
public class TGSetMeasureWidthAction extends TGActionBase {

	public static final String NAME = "action.measure.set-width";

	/** Integer, 100 is the default width */
	public static final String ATTRIBUTE_PERCENT = NAME + "-percent";

	public TGSetMeasureWidthAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGMeasureHeader header = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_HEADER);
		Integer percent = context.getAttribute(ATTRIBUTE_PERCENT);
		header.setWidthPercent(percent);
	}
}
