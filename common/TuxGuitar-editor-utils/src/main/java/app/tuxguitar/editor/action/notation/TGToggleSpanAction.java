package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.util.TGBeatRange;
import app.tuxguitar.util.TGContext;

public class TGToggleSpanAction extends TGActionBase {

	public static final String NAME_PREFIX = "action.beat.span.";

	private final TGSpan span;

	public TGToggleSpanAction(TGContext context, TGSpan span) {
		super(context, getActionName(span));
		this.span = span;
	}

	public static String getActionName(TGSpan span) {
		return NAME_PREFIX + span.getCode();
	}

	protected void processAction(TGActionContext context) {
		TGBeatRange beatRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT_RANGE);
		if (beatRange == null || beatRange.isEmpty()) {
			return;
		}
		boolean value = !beatRange.getBeats().stream().allMatch(b -> b.isInSpan(this.span));
		boolean start = true;
		for (TGBeat beat : beatRange.getBeats()) {
			if (value) {
				beat.addSpan(this.span, start);
				start = false;
			} else {
				beat.removeSpan(this.span);
			}
		}
	}
}
