package app.tuxguitar.io.video;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.view.main.TGWindow;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.document.TGDocumentManager;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UILegendPanel;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UISpinner;
import app.tuxguitar.ui.widget.UIWindow;
import app.tuxguitar.util.TGContext;

public class TGVideoSettingsDialog {

	private static final int[][] SIZES = {{854, 480}, {1280, 720}, {1920, 1080}, {720, 1280}};

	private TGContext context;

	public TGVideoSettingsDialog(TGContext context) {
		this.context = context;
	}

	public void open(final TGVideoSettings settings, final Runnable onSuccess) {
		final UIFactory uiFactory = TGApplication.getInstance(this.context).getFactory();
		final UIWindow uiParent = TGWindow.getInstance(this.context).getWindow();
		final UITableLayout dialogLayout = new UITableLayout();
		final UIWindow dialog = uiFactory.createWindow(uiParent, true, false);
		dialog.setLayout(dialogLayout);
		dialog.setText(TuxGuitar.getProperty("tuxguitar-synth-export.video"));

		//------------------PICTURE------------------
		UITableLayout pictureLayout = new UITableLayout();
		UILegendPanel picture = uiFactory.createLegendPanel(dialog);
		picture.setLayout(pictureLayout);
		picture.setText(TuxGuitar.getProperty("tuxguitar-synth-export.video.picture"));
		dialogLayout.set(picture, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 400f, null, null);

		this.createLabel(uiFactory, picture, pictureLayout, 1, "track");
		final UIDropDownSelect<Integer> track = uiFactory.createDropDownSelect(picture);
		TGSong song = TGDocumentManager.getInstance(this.context).getSong();
		for (int i = 0; i < song.countTracks(); i++) {
			track.addItem(new UISelectItem<Integer>((i + 1) + ". " + song.getTrack(i).getName(), i + 1));
		}
		track.addItem(new UISelectItem<Integer>(TuxGuitar.getProperty("edit.all-tracks"), 0));
		track.setSelectedValue(TuxGuitar.getInstance().getTablatureEditor().getTablature().getCaret().getTrack().getNumber());
		pictureLayout.set(track, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		this.createLabel(uiFactory, picture, pictureLayout, 2, "tuxguitar-synth-export.video.size");
		final UIDropDownSelect<int[]> size = uiFactory.createDropDownSelect(picture);
		for (int[] value : SIZES) {
			size.addItem(new UISelectItem<int[]>(value[0] + " x " + value[1], value));
		}
		size.setSelectedValue(SIZES[1]);
		pictureLayout.set(size, 2, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		this.createLabel(uiFactory, picture, pictureLayout, 3, "view.layout");
		final UIDropDownSelect<Boolean> linear = uiFactory.createDropDownSelect(picture);
		linear.addItem(new UISelectItem<Boolean>(TuxGuitar.getProperty("view.layout.page"), false));
		linear.addItem(new UISelectItem<Boolean>(TuxGuitar.getProperty("view.layout.linear"), true));
		linear.setSelectedValue(settings.isLinear());
		pictureLayout.set(linear, 3, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		this.createLabel(uiFactory, picture, pictureLayout, 4, "tuxguitar-synth-export.video.zoom");
		final UISpinner zoom = uiFactory.createSpinner(picture);
		zoom.setMinimum(25);
		zoom.setMaximum(400);
		zoom.setIncrement(25);
		zoom.setValue(settings.getZoom());
		pictureLayout.set(zoom, 4, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		//------------------OPTIONS------------------
		UITableLayout optionsLayout = new UITableLayout();
		UILegendPanel options = uiFactory.createLegendPanel(dialog);
		options.setLayout(optionsLayout);
		options.setText(TuxGuitar.getProperty("options"));
		dialogLayout.set(options, 2, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true);
		final UICheckBox score = this.createCheckBox(uiFactory, options, optionsLayout, 1, 1, "view.layout.score-enabled", settings.isScore());
		final UICheckBox tablature = this.createCheckBox(uiFactory, options, optionsLayout, 1, 2, "view.layout.tablature-enabled", settings.isTablature());
		final UICheckBox chordName = this.createCheckBox(uiFactory, options, optionsLayout, 2, 1, "export.chord-name-enabled", settings.isChordName());
		final UICheckBox chordDiagram = this.createCheckBox(uiFactory, options, optionsLayout, 2, 2, "export.chord-diagram-enabled", settings.isChordDiagram());
		final UICheckBox metronome = this.createCheckBox(uiFactory, options, optionsLayout, 3, 1, "transport.metronome", settings.isMetronome());
		final UICheckBox countIn = this.createCheckBox(uiFactory, options, optionsLayout, 3, 2, "transport.count-down", settings.isCountIn());
		final UICheckBox fretBoard = this.createCheckBox(uiFactory, options, optionsLayout, 4, 1, "view.show-fretboard", settings.isFretBoard());
		score.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				if (!score.isSelected()) {
					tablature.setSelected(true);
				}
			}
		});
		tablature.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				if (!tablature.isSelected()) {
					score.setSelected(true);
				}
			}
		});

		//------------------BUTTONS--------------------------
		UITableLayout buttonsLayout = new UITableLayout(0f);
		UIPanel buttons = uiFactory.createPanel(dialog, false);
		buttons.setLayout(buttonsLayout);
		dialogLayout.set(buttons, 3, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_FILL, true, true);

		UIButton buttonOK = uiFactory.createButton(buttons);
		buttonOK.setText(TuxGuitar.getProperty("ok"));
		buttonOK.setDefaultButton();
		buttonOK.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				Integer number = track.getSelectedValue();
				settings.setTrack(number == null ? 0 : number);
				settings.setMultiTrack(number != null && number == 0);
				settings.setSize(size.getSelectedValue()[0], size.getSelectedValue()[1]);
				settings.setLinear(linear.getSelectedValue());
				settings.setZoom(zoom.getValue());
				settings.setScore(score.isSelected());
				settings.setTablature(tablature.isSelected());
				settings.setChordName(chordName.isSelected());
				settings.setChordDiagram(chordDiagram.isSelected());
				settings.setMetronome(metronome.isSelected());
				settings.setCountIn(countIn.isSelected());
				settings.setFretBoard(fretBoard.isSelected());
				dialog.dispose();
				onSuccess.run();
			}
		});
		buttonsLayout.set(buttonOK, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);

		UIButton buttonCancel = uiFactory.createButton(buttons);
		buttonCancel.setText(TuxGuitar.getProperty("cancel"));
		buttonCancel.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				dialog.dispose();
			}
		});
		buttonsLayout.set(buttonCancel, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);
		buttonsLayout.set(buttonCancel, UITableLayout.MARGIN_RIGHT, 0f);

		TGDialogUtil.openDialog(dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
	}

	private void createLabel(UIFactory uiFactory, UILegendPanel parent, UITableLayout layout, int row, String key) {
		UILabel label = uiFactory.createLabel(parent);
		label.setText(TuxGuitar.getProperty(key) + ":");
		layout.set(label, row, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false);
	}

	private UICheckBox createCheckBox(UIFactory uiFactory, UILegendPanel parent, UITableLayout layout, int row, int column, String key, boolean selected) {
		UICheckBox checkBox = uiFactory.createCheckBox(parent);
		checkBox.setText(TuxGuitar.getProperty(key));
		checkBox.setSelected(selected);
		layout.set(checkBox, row, column, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false);
		return checkBox;
	}
}
