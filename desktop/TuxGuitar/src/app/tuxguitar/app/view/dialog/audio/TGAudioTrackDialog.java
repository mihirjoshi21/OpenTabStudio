package app.tuxguitar.app.view.dialog.audio;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.tools.audio.TGAudioData;
import app.tuxguitar.app.tools.audio.TGAudioPlayer;
import app.tuxguitar.app.tools.audio.TGSyncPointList;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.util.TGMessageDialogUtil;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.editor.util.TGSyncProcess;
import app.tuxguitar.document.TGDocumentManager;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.song.TGSetAudioTrackAction;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.chooser.UIFileChooser;
import app.tuxguitar.ui.chooser.UIFileChooserFormat;
import app.tuxguitar.ui.chooser.UIFileChooserHandler;
import app.tuxguitar.ui.event.UIDisposeEvent;
import app.tuxguitar.ui.event.UIDisposeListener;
import app.tuxguitar.ui.event.UIPaintEvent;
import app.tuxguitar.ui.event.UIPaintListener;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.resource.UIColor;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.resource.UIRectangle;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UICanvas;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIContainer;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UILegendPanel;
import app.tuxguitar.ui.widget.UIListBoxSelect;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UISpinner;
import app.tuxguitar.ui.widget.UITextField;
import app.tuxguitar.ui.widget.UIWindow;
import app.tuxguitar.util.error.TGErrorManager;

/** Choice of the audio file, and its synchronization with measures */
public class TGAudioTrackDialog {

	private static final List<String> EXTENSIONS = Arrays.asList("mp3", "ogg", "wav", "aif", "aiff");
	private static final long REFRESH = 50;

	private TGViewContext context;
	private TGAudioPlayer player;
	private TGSyncPointList points;
	private String name;
	private byte[] file;
	private TGAudioData data;
	private float[] peaks;

	private UIWindow dialog;
	private UILabel fileLabel;
	private UIButton removeButton;
	private UICanvas wave;
	private UIListBoxSelect<Object[]> list;		// index of measure, point
	private UISpinner measure;
	private UISpinner occurrence;
	private UITextField time;
	private UIButton previewButton;
	private UIButton tapButton;
	private TGSyncProcess refresh;

	public void show(final TGViewContext context) {
		this.context = context;
		this.player = TGAudioPlayer.getInstance(context.getContext());
		MidiPlayer.getInstance(context.getContext()).stop();
		final TGSong song = TGDocumentManager.getInstance(context.getContext()).getSong();
		final TGAudioTrack track = song.getAudioTrack();
		this.points = new TGSyncPointList(song);

		UIFactory uiFactory = TGApplication.getInstance(context.getContext()).getFactory();
		UIWindow uiParent = context.getAttribute(TGViewContext.ATTRIBUTE_PARENT);
		UITableLayout dialogLayout = new UITableLayout();
		this.dialog = uiFactory.createWindow(uiParent, true, false);
		this.dialog.setLayout(dialogLayout);
		this.dialog.setText(TuxGuitar.getProperty("audio-track"));

		//------------------FILE--------------------
		UITableLayout fileLayout = new UITableLayout();
		// on macOS, the content of this panel can be displayed lower than expected
		fileLayout.set(UITableLayout.MARGIN_BOTTOM, 24f);
		UILegendPanel filePanel = uiFactory.createLegendPanel(this.dialog);
		filePanel.setLayout(fileLayout);
		filePanel.setText(TuxGuitar.getProperty("audio-track.file"));
		dialogLayout.set(filePanel, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false);

		this.fileLabel = uiFactory.createLabel(filePanel);
		fileLayout.set(this.fileLabel, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, true, 1, 1, 340f, null, null);
		this.createButton(uiFactory, filePanel, fileLayout, 1, 2, "audio-track.open", () -> this.openFile());
		this.removeButton = this.createButton(uiFactory, filePanel, fileLayout, 1, 3, "audio-track.remove", () -> this.setFile(null, null));

		this.wave = uiFactory.createCanvas(filePanel, true);
		this.wave.addPaintListener(new UIPaintListener() {
			public void onPaint(UIPaintEvent event) {
				TGAudioTrackDialog.this.paintWave(event.getPainter());
			}
		});
		fileLayout.set(this.wave, 2, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 3, 560f, 90f, null);

		final UICheckBox enabled = uiFactory.createCheckBox(filePanel);
		enabled.setText(TuxGuitar.getProperty("audio-track.enabled"));
		enabled.setSelected(track == null || track.isEnabled());
		fileLayout.set(enabled, 3, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, true, false);
		this.createLabel(uiFactory, filePanel, fileLayout, 3, 2, "audio-track.volume");
		final UISpinner volume = this.createSpinner(uiFactory, filePanel, fileLayout, 3, 3, 0, TGAudioTrack.MAX_VOLUME, track == null ? TGAudioTrack.MAX_VOLUME : track.getVolume());

		//------------------SYNCHRONIZATION--------------------
		UITableLayout syncLayout = new UITableLayout();
		UILegendPanel syncPanel = uiFactory.createLegendPanel(this.dialog);
		syncPanel.setLayout(syncLayout);
		syncPanel.setText(TuxGuitar.getProperty("audio-track.sync"));
		dialogLayout.set(syncPanel, 2, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true);

		this.list = uiFactory.createListBoxSelect(syncPanel);
		this.list.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				TGAudioTrackDialog.this.showSelectedPoint();
			}
		});
		syncLayout.set(this.list, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 270f, 170f, null);

		UITableLayout pointLayout = new UITableLayout(0f);
		UIPanel pointPanel = uiFactory.createPanel(syncPanel, false);
		pointPanel.setLayout(pointLayout);
		syncLayout.set(pointPanel, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_TOP, true, true);
		this.createLabel(uiFactory, pointPanel, pointLayout, 1, 1, "audio-track.measure");
		this.measure = this.createSpinner(uiFactory, pointPanel, pointLayout, 1, 2, 1, song.countMeasureHeaders(), 1);
		this.createLabel(uiFactory, pointPanel, pointLayout, 2, 1, "audio-track.occurrence");
		this.occurrence = this.createSpinner(uiFactory, pointPanel, pointLayout, 2, 2, 1, 99, 1);
		this.createLabel(uiFactory, pointPanel, pointLayout, 3, 1, "audio-track.time");
		this.time = uiFactory.createTextField(pointPanel);
		this.time.setText(TGSyncPointList.formatTime(0));
		pointLayout.set(this.time, 3, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);
		this.createButton(uiFactory, pointPanel, pointLayout, 4, 1, "audio-track.set-point", () -> this.setPoint());
		this.createButton(uiFactory, pointPanel, pointLayout, 4, 2, "audio-track.remove-point", () -> this.removePoint());
		this.previewButton = this.createButton(uiFactory, pointPanel, pointLayout, 5, 1, "audio-track.listen", () -> this.togglePreview());
		this.tapButton = this.createButton(uiFactory, pointPanel, pointLayout, 5, 2, "audio-track.tap", () -> this.tap());

		UILabel help = uiFactory.createLabel(syncPanel);
		help.setText(TuxGuitar.getProperty("audio-track.help"));
		syncLayout.set(help, 2, 1, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, true, false, 1, 2);

		//------------------BUTTONS--------------------
		UITableLayout buttonsLayout = new UITableLayout(0f);
		UIPanel buttons = uiFactory.createPanel(this.dialog, false);
		buttons.setLayout(buttonsLayout);
		dialogLayout.set(buttons, 3, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_FILL, true, false);
		this.createButton(uiFactory, buttons, buttonsLayout, 1, 1, "ok", () -> {
			TGAudioTrack newTrack = (this.file == null ? null : new TGAudioTrack(this.name, this.file, enabled.isSelected(), volume.getValue()));
			TGActionProcessor action = new TGActionProcessor(context.getContext(), TGSetAudioTrackAction.NAME);
			action.setAttribute(TGSetAudioTrackAction.ATTRIBUTE_AUDIO_TRACK, newTrack);
			action.setAttribute(TGSetAudioTrackAction.ATTRIBUTE_SYNC_POINTS, this.points.getPoints());
			this.dialog.dispose();
			action.process();
		}).setDefaultButton();
		this.createButton(uiFactory, buttons, buttonsLayout, 1, 2, "cancel", () -> this.dialog.dispose());

		this.refresh = new TGSyncProcess(context.getContext(), () -> this.refreshPreview());
		this.dialog.addDisposeListener(new UIDisposeListener() {
			public void onDispose(UIDisposeEvent event) {
				TGAudioTrackDialog.this.player.stopPreview();
			}
		});
		this.setFile(track == null ? null : track.getName(), track == null ? null : track.getData());
		this.updateList(null);

		TGDialogUtil.openDialog(this.dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
	}

	private UIButton createButton(UIFactory uiFactory, UIContainer parent, UITableLayout layout, int row, int column, String key, final Runnable action) {
		UIButton button = uiFactory.createButton(parent);
		button.setText(TuxGuitar.getProperty(key));
		button.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				action.run();
			}
		});
		layout.set(button, row, column, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false, 1, 1, 90f, 25f, null);
		return button;
	}

	private void createLabel(UIFactory uiFactory, UIContainer parent, UITableLayout layout, int row, int column, String key) {
		UILabel label = uiFactory.createLabel(parent);
		label.setText(TuxGuitar.getProperty(key) + ":");
		layout.set(label, row, column, UITableLayout.ALIGN_LEFT, UITableLayout.ALIGN_CENTER, false, false);
	}

	private UISpinner createSpinner(UIFactory uiFactory, UIContainer parent, UITableLayout layout, int row, int column, int minimum, int maximum, int value) {
		UISpinner spinner = uiFactory.createSpinner(parent);
		spinner.setMinimum(minimum);
		spinner.setMaximum(maximum);
		spinner.setValue(value);
		layout.set(spinner, row, column, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 1, 80f, null, null);
		return spinner;
	}

	private void openFile() {
		this.player.stopPreview();
		UIFileChooser chooser = TGApplication.getInstance(this.context.getContext()).getFactory().createOpenFileChooser(this.dialog);
		chooser.setSupportedFormats(new ArrayList<UIFileChooserFormat>(Arrays.asList(new UIFileChooserFormat(TuxGuitar.getProperty("audio-track.formats"), EXTENSIONS))));
		chooser.choose(new UIFileChooserHandler() {
			public void onSelectFile(File selected) {
				if (selected != null) {
					try {
						byte[] content = Files.readAllBytes(selected.toPath());
						if (TGAudioTrackDialog.this.player.getData(content) == null) {
							TGMessageDialogUtil.errorMessage(TGAudioTrackDialog.this.context.getContext(), TGAudioTrackDialog.this.dialog, TuxGuitar.getProperty("audio-track.unsupported"));
						} else {
							TGAudioTrackDialog.this.setFile(selected.getName(), content);
						}
					} catch (Exception e) {
						TGErrorManager.getInstance(TGAudioTrackDialog.this.context.getContext()).handleError(e);
					}
				}
			}
		});
	}

	private void setFile(String name, byte[] file) {
		this.player.stopPreview();
		this.name = name;
		this.file = file;
		this.data = (file == null ? null : this.player.getData(file));
		this.peaks = null;
		this.fileLabel.setText(file == null ? TuxGuitar.getProperty("audio-track.none") : name + (this.data == null ? "" : " (" + TGSyncPointList.formatTime(this.data.getDuration()) + ")"));
		this.removeButton.setEnabled(file != null);
		this.previewButton.setEnabled(this.data != null);
		this.tapButton.setEnabled(false);
		this.wave.redraw();
	}

	private void updateList(TGSyncPoint selection) {
		this.list.removeItems();
		for (Map.Entry<Integer, List<TGSyncPoint>> entry : this.points.getPoints().entrySet()) {
			for (TGSyncPoint point : entry.getValue()) {
				String label = TuxGuitar.getProperty("audio-track.measure") + " " + (entry.getKey() + 1);
				if (point.getPosition() > 0) {
					label += " + " + Math.round(point.getPosition() * 100) + "%";
				}
				if (point.getOccurrence() > 0) {
					label += " (" + (point.getOccurrence() + 1) + ")";
				}
				UISelectItem<Object[]> item = new UISelectItem<Object[]>(label + " - " + TGSyncPointList.formatTime(point.getTime()), new Object[] {entry.getKey(), point});
				this.list.addItem(item);
				if (point == selection) {
					this.list.setSelectedItem(item);
				}
			}
		}
		this.wave.redraw();
	}

	private void showSelectedPoint() {
		Object[] selected = this.list.getSelectedValue();
		if (selected != null) {
			TGSyncPoint point = (TGSyncPoint) selected[1];
			this.measure.setValue((Integer) selected[0] + 1);
			this.occurrence.setValue(point.getOccurrence() + 1);
			this.time.setText(TGSyncPointList.formatTime(point.getTime()));
			this.wave.redraw();
		}
	}

	/** a point which is in the middle of a measure (from Guitar Pro) stays there if it is selected */
	private double getSelectedPosition() {
		Object[] selected = this.list.getSelectedValue();
		if (selected != null) {
			TGSyncPoint point = (TGSyncPoint) selected[1];
			if ((Integer) selected[0] == this.measure.getValue() - 1 && point.getOccurrence() == this.occurrence.getValue() - 1) {
				return point.getPosition();
			}
		}
		return 0;
	}

	private void setPoint() {
		Double value = TGSyncPointList.parseTime(this.time.getText());
		if (value == null) {
			TGMessageDialogUtil.errorMessage(this.context.getContext(), this.dialog, TuxGuitar.getProperty("audio-track.invalid-time"));
			return;
		}
		TGSyncPoint point = new TGSyncPoint(this.occurrence.getValue() - 1, this.getSelectedPosition(), value);
		this.points.set(this.measure.getValue() - 1, point);
		this.updateList(point);
	}

	private void removePoint() {
		Object[] selected = this.list.getSelectedValue();
		if (selected != null) {
			this.points.remove((Integer) selected[0], (TGSyncPoint) selected[1]);
			this.updateList(null);
		}
	}

	private void togglePreview() {
		if (this.player.isPreview()) {
			this.player.stopPreview();
		} else if (this.data != null) {
			Double from = TGSyncPointList.parseTime(this.time.getText());
			this.player.startPreview(this.data, from == null ? 0 : Math.max(0, from));
			this.tapButton.setEnabled(true);
			this.previewButton.setText(TuxGuitar.getProperty("audio-track.stop"));
			Thread thread = new Thread(new Runnable() {
				public void run() {
					while (TGAudioTrackDialog.this.player.isPreview()) {
						TGAudioTrackDialog.this.refresh.process();
						try {
							Thread.sleep(REFRESH);
						} catch (InterruptedException e) {
							return;
						}
					}
					TGAudioTrackDialog.this.refresh.process();
				}
			}, "audio-track-dialog");
			thread.setDaemon(true);
			thread.start();
		}
	}

	private void refreshPreview() {
		if (!this.dialog.isDisposed()) {
			if (!this.player.isPreview()) {
				this.previewButton.setText(TuxGuitar.getProperty("audio-track.listen"));
				this.tapButton.setEnabled(false);
			}
			this.wave.redraw();
		}
	}

	/** the selected measure starts now: next one is selected */
	private void tap() {
		Double now = this.player.getTime();
		if (this.player.isPreview() && now != null) {
			TGSyncPoint point = new TGSyncPoint(this.occurrence.getValue() - 1, 0, now);
			this.points.set(this.measure.getValue() - 1, point);
			this.time.setText(TGSyncPointList.formatTime(now));
			this.updateList(point);
			if (this.measure.getValue() < this.measure.getMaximum()) {
				this.measure.setValue(this.measure.getValue() + 1);
			}
		}
	}

	private void paintWave(UIPainter painter) {
		UIFactory uiFactory = TGApplication.getInstance(this.context.getContext()).getFactory();
		UIRectangle bounds = this.wave.getBounds();
		float width = bounds.getWidth();
		float height = bounds.getHeight();
		UIColor background = uiFactory.createColor(255, 255, 255);
		UIColor foreground = uiFactory.createColor(110, 140, 180);
		UIColor marker = uiFactory.createColor(200, 60, 40);
		UIColor cursor = uiFactory.createColor(0, 0, 0);
		painter.setBackground(background);
		this.fill(painter, 0, 0, width, height);
		if (this.data != null && width > 0) {
			int columns = (int) width;
			if (this.peaks == null || this.peaks.length != columns) {
				this.peaks = this.data.getPeaks(columns);
			}
			painter.setBackground(foreground);
			for (int x = 0; x < columns; x++) {
				float size = Math.max(1, this.peaks[x] * height);
				this.fill(painter, x, (height - size) / 2, 1, size);
			}
			Object[] selected = this.list.getSelectedValue();
			for (List<TGSyncPoint> measurePoints : this.points.getPoints().values()) {
				for (TGSyncPoint point : measurePoints) {
					painter.setBackground(marker);
					this.fill(painter, (float) (point.getTime() / this.data.getDuration() * width), 0, selected != null && selected[1] == point ? 3 : 1, height);
				}
			}
			Double now = this.player.getTime();
			if (this.player.isPreview() && now != null) {
				painter.setBackground(cursor);
				this.fill(painter, (float) (now / this.data.getDuration() * width), 0, 2, height);
			}
		}
		for (UIColor color : new UIColor[] {background, foreground, marker, cursor}) {
			color.dispose();
		}
	}

	private void fill(UIPainter painter, float x, float y, float width, float height) {
		painter.initPath(UIPainter.PATH_FILL);
		painter.addRectangle(x, y, width, height);
		painter.closePath();
	}
}
