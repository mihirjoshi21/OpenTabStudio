package app.tuxguitar.android.action.impl.layout;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.android.action.TGActionBase;
import app.tuxguitar.android.view.tablature.TGSongViewController;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.util.TGContext;

public class TGSetTablatureEnabledAction extends TGActionBase{

	public static final String NAME = "action.view.layout-set-tablature-enabled";

	public TGSetTablatureEnabledAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGLayout tgLayout = TGSongViewController.getInstance(getContext()).getLayout();
		tgLayout.setStyle((tgLayout.getStyle() ^ TGLayout.DISPLAY_TABLATURE));
		if((tgLayout.getStyle() & TGLayout.DISPLAY_SCORE) == 0 && (tgLayout.getStyle() & TGLayout.DISPLAY_TABLATURE) == 0 ){
			tgLayout.setStyle( ( tgLayout.getStyle() ^ TGLayout.DISPLAY_SCORE) );
		}
	}
}
