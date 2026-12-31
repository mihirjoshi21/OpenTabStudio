package app.tuxguitar.app.action.impl.edit;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.action.TGActionManager;
import app.tuxguitar.app.action.impl.caret.TGMoveToAction;
import app.tuxguitar.app.view.component.tab.TablatureEditor;
import app.tuxguitar.app.view.component.tab.edit.EditorKit;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.editor.action.note.TGChangeNoteAction;
import app.tuxguitar.editor.action.note.TGDeleteNoteAction;
import app.tuxguitar.util.TGContext;

/** adds the note which is under the caret of the score, or removes it if it already exists */
public class TGInsertScoreNoteAction extends TGActionBase {

	public static final String NAME = "action.edit.insert-score-note";

	public TGInsertScoreNoteAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		EditorKit editorKit = TablatureEditor.getInstance(getContext()).getTablature().getEditorKit();
		if (editorKit.isScoreEntry() && editorKit.fillScoreCaret(context)) {
			TGActionManager actionManager = TGActionManager.getInstance(getContext());
			context.setAttribute(EditorKit.ATTRIBUTE_X, null);
			if (editorKit.fillRemoveNoteContext(context)) {
				actionManager.execute(TGDeleteNoteAction.NAME, context);
			} else if (editorKit.fillCreateNoteContext(context)) {
				actionManager.execute(TGChangeNoteAction.NAME, context);
				actionManager.execute(TGMoveToAction.NAME, context);
			}
		}
	}
}
