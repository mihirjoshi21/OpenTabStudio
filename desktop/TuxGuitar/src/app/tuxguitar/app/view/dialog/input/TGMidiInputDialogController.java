package app.tuxguitar.app.view.dialog.input;

import app.tuxguitar.app.view.controller.TGOpenViewController;
import app.tuxguitar.app.view.controller.TGViewContext;

public class TGMidiInputDialogController implements TGOpenViewController {

	public void openView(TGViewContext context) {
		new TGMidiInputDialog().show(context);
	}
}
