package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGColor;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

/** color of selected notes, or background of their beats. No color: both are back to default ones */
public class TGSetNoteColorAction extends TGActionBase {

	public static final String NAME = "action.note.color";

	public static final String ATTRIBUTE_COLOR = "noteColor";
	public static final String ATTRIBUTE_BACKGROUND = "noteColorBackground";

	public TGSetNoteColorAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGNoteRange noteRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE);
		TGColor color = context.getAttribute(ATTRIBUTE_COLOR);
		boolean background = Boolean.TRUE.equals(context.getAttribute(ATTRIBUTE_BACKGROUND));
		if (noteRange != null && !noteRange.isEmpty()) {
			for (TGNote note : noteRange.getNotes()) {
				TGColor copy = (color == null ? null : color.clone(getSongManager(context).getFactory()));
				if (background || color == null) {
					note.getVoice().getBeat().setBackgroundColor(copy);
				}
				if (!background || color == null) {
					note.setColor(copy);
				}
			}
		}
	}
}
