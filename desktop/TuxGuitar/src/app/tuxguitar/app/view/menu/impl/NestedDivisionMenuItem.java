package app.tuxguitar.app.view.menu.impl;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.TGActionProcessorListener;
import app.tuxguitar.app.view.menu.TGMenuItem;
import app.tuxguitar.editor.action.duration.TGSetNestedDivisionTypeDurationAction;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.ui.menu.UIMenuCheckableItem;
import app.tuxguitar.ui.menu.UIMenuSubMenuItem;

/** tuplet inside the tuplet */
public class NestedDivisionMenuItem extends TGMenuItem {

	private final UIMenuSubMenuItem menuItem;
	private UIMenuCheckableItem[] items;

	public NestedDivisionMenuItem(UIMenuSubMenuItem menuItem) {
		this.menuItem = menuItem;
	}

	public void showItems() {
		this.items = new UIMenuCheckableItem[TGDivisionType.NESTED_DIVISION_TYPES.length];
		for (int i = 0; i < this.items.length; i++) {
			TGActionProcessorListener action = this.createActionProcessor(TGSetNestedDivisionTypeDurationAction.NAME);
			action.setAttribute(TGSetNestedDivisionTypeDurationAction.PROPERTY_DIVISION_TYPE, TGDivisionType.NESTED_DIVISION_TYPES[i]);
			this.items[i] = this.menuItem.getMenu().createRadioItem();
			this.items[i].addSelectionListener(action);
		}
	}

	public void update() {
		TGDuration duration = TuxGuitar.getInstance().getTablatureEditor().getTablature().getCaret().getDuration();
		boolean enabled = (!TuxGuitar.getInstance().getPlayer().isRunning() && !duration.getDivision().isEqual(TGDivisionType.NORMAL));
		for (int i = 0; i < this.items.length; i++) {
			this.items[i].setChecked(duration.getNestedDivision().isEqual(TGDivisionType.NESTED_DIVISION_TYPES[i]));
			this.items[i].setEnabled(enabled);
		}
	}

	public void loadProperties() {
		setMenuItemTextAndAccelerator(this.menuItem, "duration.nested-division-type", null);
		for (int i = 0; i < this.items.length; i++) {
			setMenuItemTextAndAccelerator(this.items[i], "duration.division-type." + TGDivisionType.NESTED_DIVISION_TYPES[i].getEnters(), null);
		}
	}
}
