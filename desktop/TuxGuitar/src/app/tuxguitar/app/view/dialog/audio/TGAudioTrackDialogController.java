package app.tuxguitar.app.view.dialog.audio;

import app.tuxguitar.app.view.controller.TGOpenViewController;
import app.tuxguitar.app.view.controller.TGViewContext;

public class TGAudioTrackDialogController implements TGOpenViewController {

	public void openView(TGViewContext context) {
		new TGAudioTrackDialog().show(context);
	}
}
