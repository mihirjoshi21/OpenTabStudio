package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.util.TGBeatRange;
import app.tuxguitar.util.TGContext;

public class TGToggleBeatMarkAction extends TGActionBase {

	public static final String NAME_PREFIX = "action.beat.mark.";

	private final TGBeatMark mark;

	public TGToggleBeatMarkAction(TGContext context, TGBeatMark mark) {
		super(context, getActionName(mark));
		this.mark = mark;
	}

	public static String getActionName(TGBeatMark mark) {
		return NAME_PREFIX + mark.getCode();
	}

	protected void processAction(TGActionContext context) {
		TGBeatRange beatRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT_RANGE);
		if (beatRange == null || beatRange.isEmpty()) {
			return;
		}
		boolean value = !beatRange.getBeats().stream().allMatch(b -> b.hasMark(this.mark));
		for (TGBeat beat : beatRange.getBeats()) {
			beat.setMark(this.mark, value);
		}
	}
}
