// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.android.action.impl.caret;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.action.TGActionManager;
import app.tuxguitar.android.action.TGActionBase;
import app.tuxguitar.android.view.tablature.TGSongViewSmartMenu;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.note.TGChangeNoteAction;
import app.tuxguitar.editor.action.note.TGDeleteNoteAction;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.util.TGContext;

public class TGMoveToAxisPositionAction extends TGActionBase{

	public static final String NAME = "action.caret.move-to-axis-position";

	public static final String ATTRIBUTE_X = "positionX";
	public static final String ATTRIBUTE_Y = "positionY";
	public static final String ATTRIBUTE_REQUEST_SMART_MENU = TGSongViewSmartMenu.REQUEST_SMART_MENU;

	public TGMoveToAxisPositionAction(TGContext context) {
		super(context, NAME);
	}

	private boolean editScore(TGActionContext context, float x, float y) {
		if( !getEditor().isScoreEntry() || !getEditor().isScoreEntryAvailable() || MidiPlayer.getInstance(getContext()).isRunning() || !getEditor().getAxisSelector().fillScoreNote(context, x, y) ) {
			return false;
		}
		TGActionManager actionManager = TGActionManager.getInstance(getContext());
		boolean exists = (context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE) != null);
		actionManager.execute((exists ? TGDeleteNoteAction.NAME : TGChangeNoteAction.NAME), context);
		actionManager.execute(TGMoveToAction.NAME, context);
		return true;
	}

	protected void processAction(TGActionContext context){
		Float x = context.getAttribute(ATTRIBUTE_X);
		Float y = context.getAttribute(ATTRIBUTE_Y);
		Boolean requestSmartMenu = Boolean.TRUE.equals(context.getAttribute(ATTRIBUTE_REQUEST_SMART_MENU));

		if( x != null && y != null && !requestSmartMenu && this.editScore(context, x, y) ) {
			return;
		}
		if( x != null && y != null ) {
			getEditor().getAxisSelector().select(x, y, requestSmartMenu);
		}
	}
}
