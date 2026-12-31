package app.tuxguitar.app.action.impl.edit;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.app.view.component.tab.TablatureEditor;
import app.tuxguitar.app.view.component.tab.edit.EditorKit;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.util.TGContext;

public class TGToggleDesignModeAction extends TGActionBase{

	public static final String NAME = "action.edit.toggle-design-mode";

	public TGToggleDesignModeAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		EditorKit editorKit = TablatureEditor.getInstance(getContext()).getTablature().getEditorKit();
		editorKit.setDesignMode(!editorKit.isDesignMode());
	}
}
