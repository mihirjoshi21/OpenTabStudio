package app.tuxguitar.app.view.dialog.command;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.tools.TGOpenCommandPaletteAction;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.event.UIKeyEvent;
import app.tuxguitar.ui.event.UIKeyPressedListener;
import app.tuxguitar.ui.event.UIModifyEvent;
import app.tuxguitar.ui.event.UIModifyListener;
import app.tuxguitar.ui.event.UIMouseDoubleClickListener;
import app.tuxguitar.ui.event.UIMouseEvent;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.resource.UIKey;
import app.tuxguitar.ui.resource.UIKeyCombination;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UITable;
import app.tuxguitar.ui.widget.UITableItem;
import app.tuxguitar.ui.widget.UITextField;
import app.tuxguitar.ui.widget.UIWindow;
import app.tuxguitar.util.TGKeyBindFormatter;

/** Any command can be found from its name, then executed, without leaving the keyboard */
public class TGCommandPalette {

	private static final int MAX_RECENT = 10;
	private static final List<String> RECENT = new ArrayList<String>();

	private final TGViewContext context;
	private final Map<String, String> names = new LinkedHashMap<String, String>();
	private UIWindow dialog;
	private UITextField text;
	private UITable<String> table;

	public TGCommandPalette(TGViewContext context) {
		this.context = context;
		for (String action : TuxGuitar.getInstance().getActionAdapterManager().getKeyBindingActionIds().getActionIds()) {
			String name = TuxGuitar.getProperty(action);
			if (!name.equals(action) && !action.equals(TGOpenCommandPaletteAction.NAME)) {
				this.names.put(action, name);
			}
		}
	}

	public void show() {
		UIFactory uiFactory = TGApplication.getInstance(this.context.getContext()).getFactory();
		UIWindow uiParent = this.context.getAttribute(TGViewContext.ATTRIBUTE_PARENT);
		UITableLayout dialogLayout = new UITableLayout();

		this.dialog = uiFactory.createWindow(uiParent, true, true);
		this.dialog.setLayout(dialogLayout);
		this.dialog.setText(TuxGuitar.getProperty("command-palette"));

		this.text = uiFactory.createTextField(this.dialog);
		this.text.addModifyListener(new UIModifyListener() {
			public void onModify(UIModifyEvent event) {
				TGCommandPalette.this.update();
			}
		});
		this.text.addKeyPressedListener(new UIKeyPressedListener() {
			public void onKeyPressed(UIKeyEvent event) {
				TGCommandPalette.this.moveSelection(event.getKeyCombination());
			}
		});
		dialogLayout.set(this.text, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false);

		this.table = uiFactory.createTable(this.dialog, true);
		this.table.setColumns(2);
		this.table.setColumnName(0, TuxGuitar.getProperty("key-bindings-editor-action-column"));
		this.table.setColumnName(1, TuxGuitar.getProperty("key-bindings-editor-shortcut-column"));
		this.table.addMouseDoubleClickListener(new UIMouseDoubleClickListener() {
			public void onMouseDoubleClick(UIMouseEvent event) {
				TGCommandPalette.this.execute();
			}
		});
		dialogLayout.set(this.table, 2, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true);
		dialogLayout.set(this.table, UITableLayout.PACKED_WIDTH, 500f);
		dialogLayout.set(this.table, UITableLayout.PACKED_HEIGHT, 300f);

		UITableLayout buttonsLayout = new UITableLayout(0f);
		UIPanel buttons = uiFactory.createPanel(this.dialog, false);
		buttons.setLayout(buttonsLayout);
		dialogLayout.set(buttons, 3, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_FILL, true, false);

		UIButton execute = uiFactory.createButton(buttons);
		execute.setText(TuxGuitar.getProperty("command-palette.execute"));
		execute.setDefaultButton();
		execute.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGCommandPalette.this.execute();
			}
		});
		buttonsLayout.set(execute, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);

		UIButton cancel = uiFactory.createButton(buttons);
		cancel.setText(TuxGuitar.getProperty("cancel"));
		cancel.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGCommandPalette.this.dialog.dispose();
			}
		});
		buttonsLayout.set(cancel, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);
		buttonsLayout.set(cancel, UITableLayout.MARGIN_RIGHT, 0f);

		this.update();
		TGDialogUtil.openDialog(this.dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
		this.text.setFocus();
	}

	private void update() {
		this.table.removeItems();
		for (String action : new TGCommandFilter(this.names, RECENT).find(this.text.getText())) {
			UIKeyCombination keys = TuxGuitar.getInstance().getKeyBindingManager().getKeyBindingForAction(action);
			UITableItem<String> item = new UITableItem<String>(action);
			item.setText(0, this.names.get(action));
			item.setText(1, keys != null ? TGKeyBindFormatter.getInstance().format(keys.getKeyStrings()) : "");
			this.table.addItem(item);
		}
		this.select(0);
	}

	private void select(int index) {
		if (index >= 0 && index < this.table.getItemCount()) {
			this.table.setSelectedItem(this.table.getItem(index));
		}
	}

	private void moveSelection(UIKeyCombination keys) {
		int move = (keys.contains(UIKey.DOWN) ? 1 : keys.contains(UIKey.UP) ? -1 : 0);
		if (move != 0) {
			String selected = this.table.getSelectedValue();
			for (int i = 0; i < this.table.getItemCount(); i++) {
				if (this.table.getItemValue(i).equals(selected)) {
					this.select(i + move);
					return;
				}
			}
		}
	}

	private void execute() {
		String action = this.table.getSelectedValue();
		if (action != null) {
			RECENT.remove(action);
			RECENT.add(0, action);
			if (RECENT.size() > MAX_RECENT) {
				RECENT.remove(MAX_RECENT);
			}
			this.dialog.dispose();
			new TGActionProcessor(this.context.getContext(), action).process();
		}
	}
}
