package app.tuxguitar.app.action.impl.edit;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.app.view.component.tab.TablatureEditor;
import app.tuxguitar.app.view.component.tab.edit.EditorKit;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.util.TGContext;

/** notes are written on the score with arrows and "enter" */
public class TGToggleScoreEntryAction extends TGActionBase{

	public static final String NAME = "action.edit.toggle-score-entry";

	public TGToggleScoreEntryAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		EditorKit editorKit = TablatureEditor.getInstance(getContext()).getTablature().getEditorKit();
		editorKit.setScoreEntry(!editorKit.isScoreEntry());
	}
}
