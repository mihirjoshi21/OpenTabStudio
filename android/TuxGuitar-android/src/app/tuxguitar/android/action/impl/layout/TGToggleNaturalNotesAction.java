package app.tuxguitar.android.action.impl.layout;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.android.action.TGActionBase;
import app.tuxguitar.android.view.tablature.TGSongViewController;
import app.tuxguitar.util.TGContext;

public class TGToggleNaturalNotesAction extends TGActionBase {

	public static final String NAME = "action.edit.toggle-natural-notes";

	public TGToggleNaturalNotesAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSongViewController controller = TGSongViewController.getInstance(getContext());
		controller.setNatural(!controller.isNatural());
	}
}
