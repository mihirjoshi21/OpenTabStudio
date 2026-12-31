// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.editor.action.composition;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.util.TGContext;

public class TGChangeTimeSignatureAction extends TGActionBase {

	public static final String NAME = "action.composition.change-time-signature";

	public static final String ATTRIBUTE_APPLY_TO_END = "applyToEnd";
	public static final String ATTRIBUTE_KEEP_MEASURES = "keepMeasures";	// notes stay in their measure

	public TGChangeTimeSignatureAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		TGSongManager songManager = getSongManager(context);
		TGSong song = ((TGSong) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG));
		TGMeasureHeader header = ((TGMeasureHeader) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_HEADER));
		TGTimeSignature timeSignature = ((TGTimeSignature) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_TIME_SIGNATURE));
		boolean applyToEnd = ((Boolean) context.getAttribute(ATTRIBUTE_APPLY_TO_END)).booleanValue();

		if (Boolean.TRUE.equals(context.getAttribute(ATTRIBUTE_KEEP_MEASURES))) {
			int count = (applyToEnd ? song.countMeasureHeaders() - header.getNumber() + 1 : 1);
			songManager.changeTimeSignatureOfMeasures(song, header, timeSignature, count);
		} else {
			songManager.changeTimeSignature(song, header, timeSignature, applyToEnd);
		}
	}
}
