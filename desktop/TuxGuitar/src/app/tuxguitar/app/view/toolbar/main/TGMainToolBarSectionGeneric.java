// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.app.view.toolbar.main;

import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UIWindow;
/**
 * generic section, to host any kind of TGMainToolBarItem
 */
import app.tuxguitar.util.TGContext;

public class TGMainToolBarSectionGeneric extends TGMainToolBarSection {

	private UIPanel parentPanel;
	private UIWindow parentWindow;

	protected TGMainToolBarSectionGeneric(TGContext context, UIPanel parentPanel, UIWindow parentWindow) {
		super(context);
		this.parentPanel = parentPanel;
		this.parentWindow = parentWindow;
	}

	@Override
	public void addToolBarItem(TGMainToolBarItemConfig toolBarItemConfig) {
		if (toolBarItemConfig.getType() == TGMainToolBarItem.TIME_COUNTER) {
			TGMainToolBarItemTimeCounter counter = new TGMainToolBarItemTimeCounter(toolBarItemConfig, getContext(), parentPanel, parentWindow);
			this.toolBarItems.add(counter);
			this.controls.add(counter.getControl());
		}
		else if (toolBarItemConfig.getType() == TGMainToolBarItem.SPEED) {
			TGMainToolBarItemSpeed speed = new TGMainToolBarItemSpeed(toolBarItemConfig, getContext(), parentPanel);
			this.toolBarItems.add(speed);
			this.controls.add(speed.getControl());
		}
		// add here new types of TGToolBarItem to extend toolBar
		else {
			throw new IllegalArgumentException("unmanaged type of mainToolBarItem");
		}
	}

}
