// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.editor.action.effect;

import app.tuxguitar.editor.action.notation.TGChordNotes;
import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

public class TGChangeAccentuatedNoteAction extends TGActionBase {

	public static final String NAME = "action.note.effect.change-accentuated";

	public TGChangeAccentuatedNoteAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		TGNoteRange noteRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE);

		if (noteRange!=null && !noteRange.isEmpty()) {
			boolean newValue = true;
			if (noteRange.getNotes().stream().allMatch(n -> n.getEffect().isAccentuatedNote())) {
				newValue = false;
			}
			for (TGNote note : TGChordNotes.get(noteRange)) {
				getSongManager(context).getMeasureManager().setAccentuatedNote(note, newValue);
			}
		}
	}
}
