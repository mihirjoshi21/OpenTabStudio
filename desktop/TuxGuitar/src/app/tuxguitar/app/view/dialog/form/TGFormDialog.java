package app.tuxguitar.app.view.dialog.form;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIControl;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UITextField;
import app.tuxguitar.ui.widget.UIWindow;

/** Simple dialog: one field per line, then "ok" and "cancel" */
public class TGFormDialog {

	private static final float FIELD_WIDTH = 220f;

	private final UIFactory factory;
	private final UIWindow dialog;
	private final UITableLayout dialogLayout;
	private final UIPanel fields;
	private final UITableLayout fieldsLayout;
	private int row;

	public TGFormDialog(TGViewContext context, String title) {
		UIWindow parent = context.getAttribute(TGViewContext.ATTRIBUTE_PARENT);
		this.factory = TGApplication.getInstance(context.getContext()).getFactory();
		this.dialogLayout = new UITableLayout();
		this.dialog = this.factory.createWindow(parent, true, false);
		this.dialog.setLayout(this.dialogLayout);
		this.dialog.setText(title);
		this.fieldsLayout = new UITableLayout();
		this.fields = this.factory.createPanel(this.dialog, false);
		this.fields.setLayout(this.fieldsLayout);
		this.dialogLayout.set(this.fields, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true);
	}

	private void addField(String label, UIControl control) {
		UILabel uiLabel = this.factory.createLabel(this.fields);
		uiLabel.setText(label + ":");
		this.row++;
		this.fieldsLayout.set(uiLabel, this.row, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, false, true);
		this.fieldsLayout.set(control, this.row, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, true, 1, 1, FIELD_WIDTH, null, null);
	}

	/** values are defined by the caller */
	public <T> UIDropDownSelect<T> addDropDown(String label) {
		UIDropDownSelect<T> select = this.factory.createDropDownSelect(this.fields);
		this.addField(label, select);
		return select;
	}

	public UIDropDownSelect<Integer> addSemitones(String label, int maximum, int selected) {
		UIDropDownSelect<Integer> select = this.addDropDown(label);
		for (int i = maximum; i >= -maximum; i--) {
			select.addItem(new UISelectItem<Integer>((i > 0 ? "+" : "") + i, i));
		}
		select.setSelectedValue(selected);
		return select;
	}

	public UITextField addText(String label, String text) {
		UITextField field = this.factory.createTextField(this.fields);
		field.setText(text);
		this.addField(label, field);
		return field;
	}

	public UICheckBox addCheckBox(String label, boolean selected) {
		UICheckBox checkBox = this.factory.createCheckBox(this.fields);
		checkBox.setText(label);
		checkBox.setSelected(selected);
		this.row++;
		this.fieldsLayout.set(checkBox, this.row, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, true, true, 1, 2);
		return checkBox;
	}

	public void open(Runnable onAccept) {
		UITableLayout buttonsLayout = new UITableLayout(0f);
		UIPanel buttons = this.factory.createPanel(this.dialog, false);
		buttons.setLayout(buttonsLayout);
		this.dialogLayout.set(buttons, 2, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_FILL, true, false);

		UIButton ok = this.factory.createButton(buttons);
		ok.setText(TuxGuitar.getProperty("ok"));
		ok.setDefaultButton();
		ok.addSelectionListener((UISelectionEvent event) -> {
			onAccept.run();
			this.dialog.dispose();
		});
		buttonsLayout.set(ok, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);

		UIButton cancel = this.factory.createButton(buttons);
		cancel.setText(TuxGuitar.getProperty("cancel"));
		cancel.addSelectionListener((UISelectionEvent event) -> this.dialog.dispose());
		buttonsLayout.set(cancel, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);
		buttonsLayout.set(cancel, UITableLayout.MARGIN_RIGHT, 0f);

		TGDialogUtil.openDialog(this.dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
	}
}
