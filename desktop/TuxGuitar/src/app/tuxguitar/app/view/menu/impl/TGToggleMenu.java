package app.tuxguitar.app.view.menu.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import app.tuxguitar.app.view.menu.TGMenuItem;
import app.tuxguitar.ui.menu.UIMenu;
import app.tuxguitar.ui.menu.UIMenuCheckableItem;
import app.tuxguitar.ui.menu.UIMenuSubMenuItem;

/**
 * Sub menu, only made of check items. Name of each action is also the key of its text.
 */
public class TGToggleMenu extends TGMenuItem {

	private static class Item {
		private UIMenuCheckableItem menuItem;
		private String actionName;
		private BooleanSupplier checked;
	}

	private final UIMenuSubMenuItem subMenuItem;
	private final String textKey;
	private final List<Item> items = new ArrayList<Item>();

	public TGToggleMenu(UIMenu parent, String textKey) {
		this.subMenuItem = parent.createSubMenuItem();
		this.textKey = textKey;
	}

	public void add(String actionName, BooleanSupplier checked) {
		Item item = new Item();
		item.menuItem = this.subMenuItem.getMenu().createCheckItem();
		item.menuItem.addSelectionListener(this.createActionProcessor(actionName));
		item.actionName = actionName;
		item.checked = checked;
		this.items.add(item);
	}

	public void addSeparator() {
		this.subMenuItem.getMenu().createSeparator();
	}

	public void showItems() {
		this.loadProperties();
	}

	public void setEnabled(boolean enabled) {
		for (Item item : this.items) {
			item.menuItem.setEnabled(enabled);
		}
	}

	public void update() {
		for (Item item : this.items) {
			item.menuItem.setChecked(item.checked.getAsBoolean());
		}
	}

	public void loadProperties() {
		setMenuItemTextAndAccelerator(this.subMenuItem, this.textKey, null);
		for (Item item : this.items) {
			setMenuItemTextAndAccelerator(item.menuItem, item.actionName, item.actionName);
		}
	}
}
