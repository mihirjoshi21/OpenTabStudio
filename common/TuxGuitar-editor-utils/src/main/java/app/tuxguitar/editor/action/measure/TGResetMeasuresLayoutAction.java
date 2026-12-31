package app.tuxguitar.editor.action.measure;

import java.util.Iterator;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

/** Removes the widths and line breaks which were chosen in the whole song */
public class TGResetMeasuresLayoutAction extends TGActionBase {

	public static final String NAME = "action.measure.reset-layout";

	public TGResetMeasuresLayoutAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSong song = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG);
		Iterator<TGMeasureHeader> headers = song.getMeasureHeaders();
		while (headers.hasNext()) {
			TGMeasureHeader header = headers.next();
			header.setWidthPercent(TGMeasureHeader.DEFAULT_WIDTH_PERCENT);
			header.setLineBreak(false);
		}
	}
}
