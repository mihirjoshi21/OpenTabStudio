package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

public class TGToggleCautionaryAccidentalAction extends TGActionBase {

	public static final String NAME = "action.note.general.toggle-cautionary-accidental";

	public TGToggleCautionaryAccidentalAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGNoteRange noteRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE);
		if (noteRange != null && !noteRange.isEmpty()) {
			boolean value = !noteRange.getNotes().stream().allMatch(TGNote::isCautionaryAccidental);
			for (TGNote note : noteRange.getNotes()) {
				note.setCautionaryAccidental(value);
			}
		}
	}
}
