package app.tuxguitar.app.view.dialog.command;

import app.tuxguitar.app.view.controller.TGOpenViewController;
import app.tuxguitar.app.view.controller.TGViewContext;

public class TGCommandPaletteController implements TGOpenViewController {

	public void openView(TGViewContext context) {
		new TGCommandPalette(context).show();
	}
}
