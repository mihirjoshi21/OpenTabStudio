package app.tuxguitar.app.view.dialog.effects;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.system.icons.TGIconManager;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.util.TGContinousControlSelectionListener;
import app.tuxguitar.app.util.TGContinuousControl;
import app.tuxguitar.app.util.TGMessageDialogUtil;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.document.TGDocumentManager;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.channel.TGUpdateChannelAction;
import app.tuxguitar.editor.event.TGUpdateEvent;
import app.tuxguitar.editor.util.TGProcess;
import app.tuxguitar.editor.util.TGSyncProcessLocked;
import app.tuxguitar.event.TGEvent;
import app.tuxguitar.event.TGEventListener;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.effects.TGEffectFiles;
import app.tuxguitar.player.effects.TGEffectPreset;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.chooser.UIFileChooser;
import app.tuxguitar.ui.chooser.UIFileChooserFormat;
import app.tuxguitar.ui.event.UIDisposeEvent;
import app.tuxguitar.ui.event.UIDisposeListener;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIContainer;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UIScale;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UIWindow;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.singleton.TGSingletonFactory;
import app.tuxguitar.util.singleton.TGSingletonUtil;

/** Amplifier and pedals of a track. It stays open while the song is played, and follows the selected track: changes are heard at once */
public class TGEffectsDialog implements TGEventListener {

	private static final String SYNTHESIZER = "tuxguitar-synth.port";
	private static final String[][] COLUMNS = { { "gate", "comp", "drive" }, { "amp", "cab", "phaser" }, { "chorus", "tremolo", "delay", "reverb" } };
	private static final float SCALE_WIDTH = 130f;
	private static final float VALUE_WIDTH = 58f;
	private static final float NOTE_WIDTH = 700f;
	private static final int DELAY = 60;	// ms without a move, then the change is done
	private static final short CLEAN_GUITAR = 27;
	private static final short FIRST_DISTORTED_GUITAR = 29;
	private static final short LAST_DISTORTED_GUITAR = 30;

	private interface Element {
		void load();
	}

	private final TGContext context;
	private final TGProcess updateProcess;
	private UIWindow dialog;
	private UIDropDownSelect<String> presets;
	private UIButton cabinetButton;
	private UILabel note;
	private UIButton cleanButton;
	private List<Element> elements;
	private TGEffectSettings settings;
	private String shown;	// settings of the channel when they were loaded, or changed by this window
	private int channelId;
	private int trackNumber;	// selected track
	private TGSong song;
	private boolean moving;
	private TGContinousControlSelectionListener scaleListener;

	private TGEffectsDialog(TGContext context) {
		this.context = context;
		this.updateProcess = new TGSyncProcessLocked(context, () -> this.update());
	}

	public static TGEffectsDialog getInstance(TGContext context) {
		return TGSingletonUtil.getInstance(context, TGEffectsDialog.class.getName(), new TGSingletonFactory<TGEffectsDialog>() {
			public TGEffectsDialog createInstance(TGContext context) {
				return new TGEffectsDialog(context);
			}
		});
	}

	private boolean isOpen() {
		return (this.dialog != null && !this.dialog.isDisposed());
	}

	public void show(TGViewContext viewContext) {
		TGChannel channel = viewContext.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_CHANNEL);
		TGTrack track = this.getSelectedTrack();
		this.song = this.getSong();
		this.trackNumber = track.getNumber();
		this.channelId = (channel != null ? channel.getChannelId() : track.getChannelId());
		if (this.isOpen()) {
			this.load();
			this.dialog.moveToTop();
			return;
		}
		UIWindow parent = viewContext.getAttribute(TGViewContext.ATTRIBUTE_PARENT);
		UIFactory factory = TGApplication.getInstance(this.context).getFactory();
		UITableLayout layout = new UITableLayout();
		this.elements = new ArrayList<Element>();
		this.moving = false;
		this.scaleListener = new TGContinousControlSelectionListener(new TGContinuousControl() {
			public void doActionWhenStable() {
				TGEffectsDialog.this.moving = false;
				TGEffectsDialog.this.save();
			}
			public TGContext getContext() {
				return TGEffectsDialog.this.context;
			}
		}, DELAY);
		this.dialog = factory.createWindow(parent, false, false);
		this.dialog.setLayout(layout);
		this.dialog.setImage(TGIconManager.getInstance(this.context).getAppIcon());

		UITableLayout topLayout = new UITableLayout();
		UIPanel top = factory.createPanel(this.dialog, false);
		top.setLayout(topLayout);
		layout.set(top, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false);
		UICheckBox on = this.createCheckBox(factory, top, "");
		topLayout.set(on, 1, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, false, false);
		UILabel presetLabel = factory.createLabel(top);
		presetLabel.setText(TuxGuitar.getProperty("amp-effects.preset") + ":");
		topLayout.set(presetLabel, 1, 2, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, true, false);
		this.presets = factory.createDropDownSelect(top);
		topLayout.set(this.presets, 1, 3, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, false, false, 1, 1, 210f, null, null);
		this.presets.addItem(new UISelectItem<String>(TuxGuitar.getProperty("amp-effects.preset.none"), ""));
		for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
			this.presets.addItem(new UISelectItem<String>(TuxGuitar.getProperty("amp-effects.group." + preset.getGroup()) + ": " + TuxGuitar.getProperty("amp-effects.preset." + preset.getId()), preset.getId()));
		}
		this.presets.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGEffectsDialog.this.choosePreset(TGEffectsDialog.this.presets.getSelectedValue());
			}
		});
		this.elements.add(() -> this.presets.setSelectedValue(TGEffectPreset.find(this.settings.getPreset()) == null ? "" : this.settings.getPreset()));
		this.createControl(factory, top, topLayout, 1, 4, TGEffectSettings.CONTROLS.get(0));

		UITableLayout columnsLayout = new UITableLayout(0f);
		UIPanel columns = factory.createPanel(this.dialog, false);
		columns.setLayout(columnsLayout);
		layout.set(columns, 2, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true);
		for (int c = 0; c < COLUMNS.length; c++) {
			UITableLayout columnLayout = new UITableLayout(0f);
			UIPanel column = factory.createPanel(columns, false);
			column.setLayout(columnLayout);
			columnsLayout.set(column, 1, c + 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_TOP, true, true);
			for (int b = 0; b < COLUMNS[c].length; b++) {
				columnLayout.set(this.createBlock(factory, column, COLUMNS[c][b]), b + 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_TOP, true, false);
			}
		}

		UITableLayout bottomLayout = new UITableLayout();
		UIPanel bottom = factory.createPanel(this.dialog, false);
		bottom.setLayout(bottomLayout);
		layout.set(bottom, 3, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false);
		this.note = factory.createLabel(bottom);
		bottomLayout.set(this.note, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 1, NOTE_WIDTH, null, null);
		this.cleanButton = factory.createButton(bottom);
		this.cleanButton.setText(TuxGuitar.getProperty("amp-effects.use-clean-guitar"));
		this.cleanButton.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGEffectsDialog.this.useCleanGuitar();
			}
		});
		bottomLayout.set(this.cleanButton, 1, 2, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false);

		this.load();
		TuxGuitar.getInstance().getEditorManager().addUpdateListener(this);
		this.dialog.addDisposeListener(new UIDisposeListener() {
			public void onDispose(UIDisposeEvent event) {
				TuxGuitar.getInstance().getEditorManager().removeUpdateListener(TGEffectsDialog.this);
				if (TGEffectsDialog.this.moving) {
					TGEffectsDialog.this.moving = false;
					TGEffectsDialog.this.save();
				}
			}
		});
		TGDialogUtil.openDialog(this.dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
	}

	private UIPanel createBlock(UIFactory factory, UIContainer parent, String block) {
		UITableLayout layout = new UITableLayout(2f);
		UIPanel panel = factory.createPanel(parent, true);
		panel.setLayout(layout);
		UICheckBox on = this.createCheckBox(factory, panel, block);
		layout.set(on, 1, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, true, false, 1, 3);
		int row = 2;
		for (TGEffectSettings.Control control : TGEffectSettings.CONTROLS) {
			if (control.getBlock().equals(block)) {
				this.createControl(factory, panel, layout, row++, 1, control);
			}
		}
		if (block.equals("cab")) {
			this.cabinetButton = factory.createButton(panel);
			this.cabinetButton.setText(TuxGuitar.getProperty("amp-effects.cab.open"));
			this.cabinetButton.setToolTipText(TuxGuitar.getProperty("amp-effects.cab.open.tip"));
			this.cabinetButton.addSelectionListener(new UISelectionListener() {
				public void onSelect(UISelectionEvent event) {
					TGEffectsDialog.this.openCabinet();
				}
			});
			layout.set(this.cabinetButton, row, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 3);
		}
		if (block.equals("drive")) {
			UIButton button = factory.createButton(panel);
			button.setText(TuxGuitar.getProperty("amp-effects.drive.open"));
			button.setToolTipText(TuxGuitar.getProperty("amp-effects.drive.open.tip"));
			button.addSelectionListener(new UISelectionListener() {
				public void onSelect(UISelectionEvent event) {
					TGEffectsDialog.this.openCapture();
				}
			});
			layout.set(button, row, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 3);
		}
		return panel;
	}

	/** @param block empty for the whole chain */
	private UICheckBox createCheckBox(UIFactory factory, UIContainer parent, final String block) {
		final UICheckBox checkBox = factory.createCheckBox(parent);
		checkBox.setText(TuxGuitar.getProperty(block.isEmpty() ? "amp-effects.on" : "amp-effects." + block));
		checkBox.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGEffectsDialog.this.settings.setOn(block, checkBox.isSelected());
				if (!block.isEmpty() && checkBox.isSelected()) {
					TGEffectsDialog.this.settings.setOn("", true);
				}
				TGEffectsDialog.this.save();
			}
		});
		this.elements.add(() -> checkBox.setSelected(this.settings.isOn(block)));
		return checkBox;
	}

	private void createControl(UIFactory factory, UIContainer parent, UITableLayout layout, int row, int column, final TGEffectSettings.Control control) {
		final String id = control.getId();
		UILabel label = factory.createLabel(parent);
		label.setText(TuxGuitar.getProperty("amp-effects." + id) + ":");
		layout.set(label, row, column, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, false, false);
		if (control.getOptions().length > 0) {
			final UIDropDownSelect<String> select = factory.createDropDownSelect(parent);
			for (String option : control.getOptions()) {
				select.addItem(new UISelectItem<String>(TuxGuitar.getProperty("amp-effects." + id + "." + option), option));
			}
			select.addSelectionListener(new UISelectionListener() {
				public void onSelect(UISelectionEvent event) {
					TGEffectsDialog.this.chooseOption(id, select.getSelectedValue());
				}
			});
			layout.set(select, row, column + 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 2);
			this.elements.add(() -> select.setSelectedValue(this.settings.getOption(id)));
			return;
		}
		final UIScale scale = factory.createHorizontalScale(parent);
		scale.setMinimum(0);
		scale.setMaximum((int) Math.round((control.getMaximum() - control.getMinimum()) / control.getStep()));
		layout.set(scale, row, column + 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 1, SCALE_WIDTH, null, null);
		final UILabel value = factory.createLabel(parent);
		layout.set(value, row, column + 2, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false, 1, 1, VALUE_WIDTH, null, null);
		scale.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGEffectsDialog.this.settings.set(id, control.getMinimum() + scale.getValue() * control.getStep());
				TGEffectsDialog.this.showValue(control, value);
				TGEffectsDialog.this.moving = true;
				TGEffectsDialog.this.scaleListener.onSelect(event);
			}
		});
		this.elements.add(() -> {
			scale.setValue((int) Math.round((this.settings.get(id) - control.getMinimum()) / control.getStep()));
			this.showValue(control, value);
			// the time is not used when the delay follows the tempo, a capture has its own tone
			scale.setEnabled(id.equals("delay.time") ? this.settings.getOption("delay.sync").equals("off")
				: !id.equals("drive.tone") || !this.settings.getOption("drive.type").equals(TGEffectSettings.FILE));
		});
	}

	private void showValue(TGEffectSettings.Control control, UILabel label) {
		String unit = control.getUnit();
		label.setText(TGEffectSettings.format(this.settings.get(control.getId())) + (unit.isEmpty() || unit.equals("%") ? unit : " " + unit));
	}

	private TGSong getSong() {
		return TGDocumentManager.getInstance(this.context).getSong();
	}

	private TGTrack getSelectedTrack() {
		return TuxGuitar.getInstance().getTablatureEditor().getTablature().getCaret().getTrack();
	}

	private TGChannel getChannel() {
		return TGDocumentManager.getInstance(this.context).getSongManager().getChannel(this.getSong(), this.channelId);
	}

	private void load() {
		TGChannel channel = this.getChannel();
		if (channel == null) {
			this.dialog.dispose();
			return;
		}
		this.shown = TGEffectSettings.getText(channel);
		this.settings = TGEffectSettings.parse(this.shown);
		this.showSettings();
	}

	private void showSettings() {
		TGChannel channel = this.getChannel();
		this.dialog.setText(TuxGuitar.getProperty("amp-effects") + " - " + channel.getName());
		for (Element element : this.elements) {
			element.load();
		}
		this.showNote(channel);
	}

	/** only the most important one is written */
	private void showNote(TGChannel channel) {
		MidiPlayer player = MidiPlayer.getInstance(this.context);
		String port = MidiPlayer.getOutputPortKey(channel);
		if (port.isEmpty()) {
			port = (player.getOutputPort() == null ? "" : player.getOutputPort().getKey());
		}
		String text = TuxGuitar.getProperty("amp-effects.note");
		boolean distorted = (!channel.isPercussionChannel() && channel.getProgram() >= FIRST_DISTORTED_GUITAR && channel.getProgram() <= LAST_DISTORTED_GUITAR
			&& this.settings.isOn() && this.settings.isOn("drive"));
		if (!port.equals(SYNTHESIZER)) {
			text = TuxGuitar.getProperty("amp-effects.note.other-output");
			distorted = false;
		} else if (this.settings.getNeededFile() != null && TGEffectFiles.getInstance(this.context).findCabinet(this.settings.getNeededFile()) == null) {
			text = TuxGuitar.getProperty("amp-effects.note.missing-file", new String[] { this.settings.getNeededFile() });
		} else if (this.settings.getNeededCapture() != null && TGEffectFiles.getInstance(this.context).findCapture(this.settings.getNeededCapture()) == null) {
			text = TuxGuitar.getProperty("amp-effects.note.missing-capture", new String[] { this.settings.getNeededCapture() });
		} else if (distorted) {
			text = TuxGuitar.getProperty("amp-effects.note.distorted");
		} else if (this.settings.getNeededCapture() != null) {
			text = TuxGuitar.getProperty("amp-effects.note.capture", new String[] { this.settings.getNeededCapture() });
			text += (this.settings.getNeededFile() == null ? "" : " " + TuxGuitar.getProperty("amp-effects.note.file", new String[] { this.settings.getNeededFile() }));
		} else if (this.settings.getNeededFile() != null) {
			text = TuxGuitar.getProperty("amp-effects.note.file", new String[] { this.settings.getNeededFile() });
		}
		this.note.setText(text);
		this.cleanButton.setVisible(distorted);
	}

	private void choosePreset(String id) {
		TGEffectPreset preset = TGEffectPreset.find(id);
		if (preset != null) {
			String file = this.settings.getCabinetFile();
			String capture = this.settings.getCaptureFile();
			this.settings = preset.getSettings();
			this.settings.setCabinetFile(file);
			this.settings.setCaptureFile(capture);
		} else {
			this.settings.setPreset("");
		}
		this.save();
	}

	private void chooseOption(String id, String option) {
		if (id.equals("cab.type") && option.equals(TGEffectSettings.FILE) && this.settings.getCabinetFile().isEmpty()) {
			this.openCabinet();
			this.showSettings();	// until a file is chosen
			return;
		}
		if (id.equals("drive.type") && option.equals(TGEffectSettings.FILE) && this.settings.getCaptureFile().isEmpty()) {
			this.openCapture();
			this.showSettings();
			return;
		}
		this.settings.setOption(id, option);
		this.save();
	}

	private void openCapture() {
		UIFileChooser chooser = TGApplication.getInstance(this.context).getFactory().createOpenFileChooser(this.dialog);
		chooser.setSupportedFormats(new ArrayList<UIFileChooserFormat>(Arrays.asList(new UIFileChooserFormat(TuxGuitar.getProperty("amp-effects.drive.files"), Arrays.asList("nam")))));
		chooser.choose(file -> this.setCapture(file));
	}

	/** @param file null if nothing was chosen */
	public void setCapture(File file) {
		if (file != null && this.isOpen()) {
			try {
				this.settings.setCaptureFile(TGEffectFiles.getInstance(this.context).addCapture(file));
				this.settings.setOption("drive.type", TGEffectSettings.FILE);
				this.settings.set("drive.gain", 50);	// the level for which captures are made
				this.settings.setOn("drive", true);
				this.settings.setOn("", true);
				this.save();
			} catch (IOException e) {
				TGMessageDialogUtil.errorMessage(this.context, this.dialog, TuxGuitar.getProperty("amp-effects.drive.unsupported", new String[] { file.getName() }));
			}
		}
	}

	private void openCabinet() {
		UIFileChooser chooser = TGApplication.getInstance(this.context).getFactory().createOpenFileChooser(this.dialog);
		chooser.setSupportedFormats(new ArrayList<UIFileChooserFormat>(Arrays.asList(new UIFileChooserFormat(TuxGuitar.getProperty("amp-effects.cab.files"), Arrays.asList("wav")))));
		chooser.choose(file -> this.setCabinet(file));
	}

	/** @param file null if nothing was chosen */
	public void setCabinet(File file) {
		if (file != null && this.isOpen()) {
			try {
				this.settings.setCabinetFile(TGEffectFiles.getInstance(this.context).addCabinet(file));
				this.settings.setOption("cab.type", TGEffectSettings.FILE);
				this.settings.setOn("cab", true);
				this.settings.setOn("", true);
				this.save();
			} catch (IOException e) {
				TGMessageDialogUtil.errorMessage(this.context, this.dialog, TuxGuitar.getProperty("amp-effects.cab.unsupported", new String[] { file.getName() }));
			}
		}
	}

	/** changes the song: the player receives the new settings at once */
	private void save() {
		TGChannel channel = this.getChannel();
		if (channel == null) {
			return;
		}
		TGSongManager manager = TGDocumentManager.getInstance(this.context).getSongManager();
		TGChannel changed = channel.clone(manager.getFactory());
		TGEffectSettings.set(manager.getFactory(), changed, this.settings);
		String text = TGEffectSettings.getText(changed);
		if (!text.equals(this.shown)) {
			this.shown = text;
			List<TGChannelParameter> parameters = new ArrayList<TGChannelParameter>();
			for (int i = 0; i < changed.countParameters(); i++) {
				parameters.add(changed.getParameter(i));
			}
			this.updateChannel(channel, TGUpdateChannelAction.ATTRIBUTE_PARAMETERS, parameters);
		}
		if (this.isOpen()) {
			this.showSettings();
		}
	}

	private void useCleanGuitar() {
		this.updateChannel(this.getChannel(), TGUpdateChannelAction.ATTRIBUTE_PROGRAM, Short.valueOf(CLEAN_GUITAR));
	}

	private void updateChannel(TGChannel channel, String attribute, Object value) {
		TGActionProcessor processor = new TGActionProcessor(this.context, TGUpdateChannelAction.NAME);
		processor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG, this.getSong());
		processor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_CHANNEL, channel);
		processor.setAttribute(attribute, value);
		processor.process();
	}

	/** another track was selected, or the song was changed by something else (undo) */
	private void update() {
		if (!this.isOpen() || this.moving) {
			return;
		}
		TGTrack track = this.getSelectedTrack();
		if (track.getNumber() != this.trackNumber || this.getSong() != this.song) {
			this.trackNumber = track.getNumber();
			this.song = this.getSong();
			this.channelId = track.getChannelId();
		}
		TGChannel channel = this.getChannel();
		String text = (channel == null ? null : TGEffectSettings.getText(channel));
		if (channel == null || (text == null ? this.shown != null : !text.equals(this.shown))) {
			this.load();
		} else {
			this.showSettings();
		}
	}

	public void processEvent(TGEvent event) {
		if (TGUpdateEvent.EVENT_TYPE.equals(event.getEventType()) && ((Integer) event.getAttribute(TGUpdateEvent.PROPERTY_UPDATE_MODE)).intValue() == TGUpdateEvent.SELECTION) {
			this.updateProcess.process();
		}
	}
}
