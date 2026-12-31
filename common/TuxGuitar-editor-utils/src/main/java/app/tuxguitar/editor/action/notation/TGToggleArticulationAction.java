package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

public class TGToggleArticulationAction extends TGActionBase {

	public static final String NAME_PREFIX = "action.note.articulation.";

	private final TGArticulation articulation;

	public TGToggleArticulationAction(TGContext context, TGArticulation articulation) {
		super(context, getActionName(articulation));
		this.articulation = articulation;
	}

	public static String getActionName(TGArticulation articulation) {
		return NAME_PREFIX + articulation.getCode();
	}

	protected void processAction(TGActionContext context) {
		TGNoteRange noteRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE);
		if (noteRange == null || noteRange.isEmpty()) {
			return;
		}
		TGTrack track = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK);
		if (track.isPercussion() && !this.articulation.isPercussionAllowed()) {
			return;
		}
		boolean value = !noteRange.getNotes().stream().allMatch(n -> n.getEffect().hasArticulation(this.articulation));
		for (TGNote note : noteRange.getNotes()) {
			note.getEffect().setArticulation(this.articulation, value);
		}
	}
}
