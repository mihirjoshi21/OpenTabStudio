package app.tuxguitar.app.view.dialog.effects;

import app.tuxguitar.app.view.controller.TGOpenViewController;
import app.tuxguitar.app.view.controller.TGViewContext;

public class TGEffectsDialogController implements TGOpenViewController {

	public void openView(TGViewContext context) {
		TGEffectsDialog.getInstance(context.getContext()).show(context);
	}
}
