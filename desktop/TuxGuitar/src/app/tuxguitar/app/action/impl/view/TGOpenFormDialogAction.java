package app.tuxguitar.app.action.impl.view;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.action.TGActionManager;
import app.tuxguitar.app.view.controller.TGOpenViewController;
import app.tuxguitar.app.view.dialog.form.TGFormDialogs;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.util.TGContext;

public class TGOpenFormDialogAction extends TGActionBase {

	private final TGOpenViewController controller;

	public TGOpenFormDialogAction(TGContext context, TGFormDialogs form) {
		super(context, form.getActionName());
		this.controller = viewContext -> form.openView(viewContext);
	}

	protected void processAction(TGActionContext context) {
		context.setAttribute(TGOpenViewAction.ATTRIBUTE_CONTROLLER, this.controller);
		TGActionManager.getInstance(getContext()).execute(TGOpenViewAction.NAME, context);
	}
}
