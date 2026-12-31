package app.tuxguitar.app.view.dialog.input;

import java.util.List;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.system.config.TGConfigKeys;
import app.tuxguitar.app.system.config.TGConfigManager;
import app.tuxguitar.app.tools.input.TGMidiInput;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UIWindow;
import app.tuxguitar.util.error.TGErrorManager;

public class TGMidiInputDialog {

	public void show(final TGViewContext context) {
		final TGMidiInput input = TGMidiInput.getInstance(context.getContext());
		final TGConfigManager config = TGConfigManager.getInstance(context.getContext());
		UIFactory uiFactory = TGApplication.getInstance(context.getContext()).getFactory();
		UIWindow uiParent = context.getAttribute(TGViewContext.ATTRIBUTE_PARENT);
		UITableLayout dialogLayout = new UITableLayout();
		final UIWindow dialog = uiFactory.createWindow(uiParent, true, false);
		dialog.setLayout(dialogLayout);
		dialog.setText(TuxGuitar.getProperty("midi-input"));

		UILabel label = uiFactory.createLabel(dialog);
		label.setText(TuxGuitar.getProperty("midi-input.device") + ":");
		dialogLayout.set(label, 1, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, false, true);

		List<String> names = input.getDeviceNames();
		final UIDropDownSelect<String> devices = uiFactory.createDropDownSelect(dialog);
		devices.addItem(new UISelectItem<String>(TuxGuitar.getProperty(names.isEmpty() ? "midi-input.not-found" : "midi-input.none"), null));
		for (String name : names) {
			devices.addItem(new UISelectItem<String>(name, name));
		}
		String current = (input.isOpen() ? input.getDeviceName() : config.getStringValue(TGConfigKeys.MIDI_INPUT_DEVICE));
		devices.setSelectedValue(names.contains(current) ? current : null);
		dialogLayout.set(devices, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, true, 1, 1, 250f, null, null);

		final UICheckBox stringPerChannel = uiFactory.createCheckBox(dialog);
		stringPerChannel.setText(TuxGuitar.getProperty("midi-input.string-per-channel"));
		stringPerChannel.setSelected(input.isStringPerChannel());
		dialogLayout.set(stringPerChannel, 2, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, true, true, 1, 2);

		UILabel help = uiFactory.createLabel(dialog);
		help.setText(TuxGuitar.getProperty("midi-input.help"));
		dialogLayout.set(help, 3, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, true, true, 1, 2);

		UITableLayout buttonsLayout = new UITableLayout(0f);
		UIPanel buttons = uiFactory.createPanel(dialog, false);
		buttons.setLayout(buttonsLayout);
		dialogLayout.set(buttons, 4, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_FILL, true, true, 1, 2);

		UIButton ok = uiFactory.createButton(buttons);
		ok.setText(TuxGuitar.getProperty("ok"));
		ok.setDefaultButton();
		ok.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				String name = devices.getSelectedValue();
				input.setStringPerChannel(stringPerChannel.isSelected());
				config.setValue(TGConfigKeys.MIDI_INPUT_STRING_PER_CHANNEL, stringPerChannel.isSelected());
				dialog.dispose();
				if (name == null) {
					input.close();
				} else {
					config.setValue(TGConfigKeys.MIDI_INPUT_DEVICE, name);
					try {
						input.open(name);
					} catch (Throwable throwable) {
						TGErrorManager.getInstance(context.getContext()).handleError(throwable);
					}
				}
			}
		});
		buttonsLayout.set(ok, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);

		UIButton cancel = uiFactory.createButton(buttons);
		cancel.setText(TuxGuitar.getProperty("cancel"));
		cancel.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				dialog.dispose();
			}
		});
		buttonsLayout.set(cancel, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);
		buttonsLayout.set(cancel, UITableLayout.MARGIN_RIGHT, 0f);

		TGDialogUtil.openDialog(dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
	}
}
