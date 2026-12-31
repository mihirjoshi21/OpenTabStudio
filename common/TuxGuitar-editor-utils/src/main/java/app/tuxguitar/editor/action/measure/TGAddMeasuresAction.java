package app.tuxguitar.editor.action.measure;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.util.TGContext;

/** new measures with their own time signature. Other measures are not modified */
public class TGAddMeasuresAction extends TGActionBase {

	public static final String NAME = "action.measure.add-with-time-signature";

	public static final String ATTRIBUTE_MEASURE_NUMBER = "measureNumber";
	public static final String ATTRIBUTE_MEASURE_COUNT = "measureCount";

	public TGAddMeasuresAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSong song = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG);
		TGTimeSignature timeSignature = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_TIME_SIGNATURE);
		int number = context.getAttribute(ATTRIBUTE_MEASURE_NUMBER);
		int count = context.getAttribute(ATTRIBUTE_MEASURE_COUNT);
		if (count > 0 && number > 0 && number <= song.countMeasureHeaders() + 1) {
			TGSongManager manager = getSongManager(context);
			for (int i = 0; i < count; i++) {
				manager.addNewMeasure(song, number + i);
			}
			manager.changeTimeSignatureOfMeasures(song, song.getMeasureHeader(number - 1), timeSignature, count);
		}
	}
}
