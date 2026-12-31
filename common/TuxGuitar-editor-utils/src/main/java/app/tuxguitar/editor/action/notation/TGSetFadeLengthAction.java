package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

/** length of fade in and fade out, in percents of the note */
public class TGSetFadeLengthAction extends TGActionBase {

	public static final String NAME_PREFIX = "action.note.fade-length.";
	public static final int[] LENGTHS = {10, 25, 50, 75, 100};

	private final int length;

	public TGSetFadeLengthAction(TGContext context, int length) {
		super(context, getActionName(length));
		this.length = length;
	}

	public static String getActionName(int length) {
		return NAME_PREFIX + length;
	}

	protected void processAction(TGActionContext context) {
		TGNoteRange noteRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE);
		if (noteRange != null && !noteRange.isEmpty()) {
			for (TGNote note : TGChordNotes.get(noteRange)) {
				if (note.getEffect().isFade()) {
					note.getEffect().setFadeLength(this.length);
				}
			}
		}
	}
}
