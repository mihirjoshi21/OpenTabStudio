package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

public class TGToggleFingeringAction extends TGActionBase {

	public static final String NAME_PREFIX = "action.note.fingering.";

	private final TGFingering finger;

	public TGToggleFingeringAction(TGContext context, TGFingering finger) {
		super(context, getActionName(finger));
		this.finger = finger;
	}

	public static String getActionName(TGFingering finger) {
		return NAME_PREFIX + finger.getCode();
	}

	protected void processAction(TGActionContext context) {
		TGNoteRange noteRange = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE);
		if (noteRange == null || noteRange.isEmpty()) {
			return;
		}
		boolean leftHand = this.finger.isLeftHand();
		boolean value = !noteRange.getNotes().stream().allMatch(n -> n.getFinger(leftHand) == this.finger);
		for (TGNote note : noteRange.getNotes()) {
			note.setFinger(leftHand, value ? this.finger : null);
		}
	}
}
