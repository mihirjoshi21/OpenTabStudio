package app.tuxguitar.app.view.dialog.automation;

import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.controller.TGOpenViewController;

public class TGAutomationDialogController implements TGOpenViewController {

	public void openView(TGViewContext context) {
		new TGAutomationDialog().show(context);
	}
}
