// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.editor.action.composition;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGContext;

public class TGChangeClefAction extends TGActionBase {

	public static final String NAME = "action.composition.change-clef";

	public static final String ATTRIBUTE_CLEF = "clef";
	public static final String ATTRIBUTE_CLEF_SHIFT = "clefShift";	// optional
	public static final String ATTRIBUTE_APPLY_TO_END = "applyToEnd";

	public TGChangeClefAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		int clef = ((Integer) context.getAttribute(ATTRIBUTE_CLEF)).intValue();
		boolean applyToEnd = ((Boolean) context.getAttribute(ATTRIBUTE_APPLY_TO_END)).booleanValue();

		TGTrack track = ((TGTrack) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK));
		TGMeasure measure = ((TGMeasure) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE));

		Integer shift = context.getAttribute(ATTRIBUTE_CLEF_SHIFT);

		getSongManager(context).getTrackManager().changeClef(track, measure, clef, (shift == null ? 0 : shift), applyToEnd);
	}
}
