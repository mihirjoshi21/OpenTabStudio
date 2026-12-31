package app.tuxguitar.app.view.dialog.automation;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.app.view.util.TGDialogUtil;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.TGEditorManager;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.composition.TGSetAutomationAction;
import app.tuxguitar.editor.event.TGUpdateEvent;
import app.tuxguitar.event.TGEvent;
import app.tuxguitar.event.TGEventListener;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UILayoutContainer;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UISpinner;
import app.tuxguitar.ui.widget.UITable;
import app.tuxguitar.ui.widget.UITableItem;
import app.tuxguitar.ui.widget.UIWindow;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGSynchronizer;

/** changes of tempo, volume and pan inside a measure */
public class TGAutomationDialog implements TGEventListener {

	private TGContext context;
	private int trackNumber;
	private int measureNumber;
	private UIWindow dialog;
	private UITable<TGAutomation> table;
	private UIDropDownSelect<TGAutomationType> type;
	private UISpinner position;
	private UISpinner value;
	private UICheckBox gradual;
	private int positionPrecision;
	private int valuePrecision;

	public void show(TGViewContext viewContext) {
		TGMeasure measure = viewContext.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE);
		TGBeat beat = viewContext.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT);
		this.context = viewContext.getContext();
		this.trackNumber = measure.getTrack().getNumber();
		this.measureNumber = measure.getNumber();

		UIFactory factory = TGApplication.getInstance(this.context).getFactory();
		UIWindow parent = viewContext.getAttribute(TGViewContext.ATTRIBUTE_PARENT);
		UITableLayout layout = new UITableLayout();
		this.dialog = factory.createWindow(parent, true, false);
		this.dialog.setLayout(layout);
		this.dialog.setText(TuxGuitar.getProperty("automation"));

		this.table = factory.createTable(this.dialog, true);
		this.table.setColumns(4);
		this.table.setColumnName(0, TuxGuitar.getProperty("automation.type"));
		this.table.setColumnName(1, TuxGuitar.getProperty("automation.position"));
		this.table.setColumnName(2, TuxGuitar.getProperty("automation.value"));
		this.table.setColumnName(3, TuxGuitar.getProperty("automation.gradual"));
		layout.set(this.table, 1, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 420f, 160f, null);

		UITableLayout editLayout = new UITableLayout();
		UIPanel edit = factory.createPanel(this.dialog, false);
		edit.setLayout(editLayout);
		layout.set(edit, 2, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, false);

		this.type = factory.createDropDownSelect(edit);
		for (TGAutomationType item : TGAutomationType.values()) {
			this.type.addItem(new UISelectItem<TGAutomationType>(getLabel(item), item));
		}
		this.addField(factory, edit, 1, "automation.type");
		editLayout.set(this.type, 1, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		this.position = factory.createSpinner(edit);
		this.positionPrecision = (this.position.setDigits(2) ? 100 : 1);
		this.position.setMaximum((int) (measure.getLength() * this.positionPrecision / TGDuration.QUARTER_TIME) + this.positionPrecision);
		this.position.setMinimum(this.positionPrecision);
		this.position.setIncrement(this.positionPrecision);
		this.position.setValue(this.positionPrecision + (beat == null ? 0 : (int) ((beat.getStart() - measure.getStart()) * this.positionPrecision / TGDuration.QUARTER_TIME)));
		this.addField(factory, edit, 2, "automation.position");
		editLayout.set(this.position, 2, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		this.value = factory.createSpinner(edit);
		this.valuePrecision = (this.value.setDigits(2) ? 100 : 1);
		this.value.setIncrement(this.valuePrecision);
		this.addField(factory, edit, 3, "automation.value");
		editLayout.set(this.value, 3, 2, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false);

		this.gradual = factory.createCheckBox(edit);
		this.gradual.setText(TuxGuitar.getProperty("automation.gradual.description"));
		editLayout.set(this.gradual, 4, 1, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_CENTER, true, false, 1, 2);

		UITableLayout buttonsLayout = new UITableLayout(0f);
		UIPanel buttons = factory.createPanel(this.dialog, false);
		buttons.setLayout(buttonsLayout);
		layout.set(buttons, 3, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_FILL, true, false);
		this.addButton(factory, buttons, 1, "automation.set", () -> this.process(this.createAutomation(), false));
		this.addButton(factory, buttons, 2, "automation.remove", () -> {
			if (this.table.getSelectedValue() != null) {
				this.process(this.table.getSelectedValue(), true);
			}
		});
		this.addButton(factory, buttons, 3, "close", () -> this.dialog.dispose());

		this.type.setSelectedValue(TGAutomationType.TEMPO);
		this.updateValue();
		this.type.addSelectionListener(event -> this.updateValue());
		this.table.addSelectionListener(event -> this.loadSelected());
		this.updateTable();

		TGEditorManager.getInstance(this.context).addUpdateListener(this);
		this.dialog.addDisposeListener(event -> TGEditorManager.getInstance(this.context).removeUpdateListener(this));
		TGDialogUtil.openDialog(this.dialog, TGDialogUtil.OPEN_STYLE_CENTER | TGDialogUtil.OPEN_STYLE_PACK);
	}

	private void addField(UIFactory factory, UILayoutContainer parent, int row, String key) {
		UILabel label = factory.createLabel(parent);
		label.setText(TuxGuitar.getProperty(key) + ":");
		((UITableLayout) parent.getLayout()).set(label, row, 1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false);
	}

	private void addButton(UIFactory factory, UILayoutContainer parent, int column, String key, Runnable runnable) {
		UIButton button = factory.createButton(parent);
		button.setText(TuxGuitar.getProperty(key));
		button.addSelectionListener(event -> runnable.run());
		((UITableLayout) parent.getLayout()).set(button, 1, column, UITableLayout.ALIGN_FILL, UITableLayout.ALIGN_FILL, true, true, 1, 1, 80f, 25f, null);
	}

	private static String getLabel(TGAutomationType type) {
		return TuxGuitar.getProperty("automation.type." + type.getCode());
	}

	private TGMeasure getMeasure() {
		TGSong song = TuxGuitar.getInstance().getDocumentManager().getSong();
		TGTrack track = (this.trackNumber <= song.countTracks() ? song.getTrack(this.trackNumber - 1) : null);
		return (track == null ? null : track.getMeasure(this.measureNumber - 1));
	}

	private TGAutomation createAutomation() {
		long ticks = Math.round((this.position.getValue() - this.positionPrecision) * (double) TGDuration.QUARTER_TIME / this.positionPrecision);
		// end of measure is the beginning of next one
		ticks = Math.min(ticks, this.getMeasure().getLength() - 1);
		return new TGAutomation(this.type.getSelectedValue(), ticks, (double) this.value.getValue() / this.valuePrecision, this.gradual.isSelected());
	}

	private void updateValue() {
		TGAutomationType selected = this.type.getSelectedValue();
		TGMeasure measure = this.getMeasure();
		double current = (selected == TGAutomationType.TEMPO ? measure.getTempo().getPreciseQuarterValue() : selected == TGAutomationType.PAN ? 64 : 127);
		this.setValue(selected, current);
	}

	private void setValue(TGAutomationType selected, double current) {
		this.value.setMinimum(0);
		this.value.setMaximum((int) (selected.getMaximum() * this.valuePrecision));
		this.value.setMinimum((int) (selected.getMinimum() * this.valuePrecision));
		this.value.setValue((int) Math.round(current * this.valuePrecision));
	}

	private void loadSelected() {
		TGAutomation selected = this.table.getSelectedValue();
		if (selected != null) {
			this.type.setSelectedValue(selected.getType());
			this.position.setValue((int) Math.round((double) selected.getPosition() * this.positionPrecision / TGDuration.QUARTER_TIME) + this.positionPrecision);
			this.setValue(selected.getType(), selected.getValue());
			this.gradual.setSelected(selected.isGradual());
		}
	}

	private void updateTable() {
		TGMeasure measure = this.getMeasure();
		this.table.removeItems();
		if (measure == null) {
			return;
		}
		TGMeasureHeader header = measure.getHeader();
		List<TGAutomation> items = new ArrayList<TGAutomation>(header.getAutomations().getItems());
		items.addAll(measure.getAutomations().getItems());
		for (TGAutomation item : items) {
			// at the beginning of the measure, tempo may have been modified by tempo dialog
			double itemValue = (item.getType() == TGAutomationType.TEMPO && item.getPosition() == 0 ? header.getTempo().getPreciseQuarterValue() : item.getValue());
			UITableItem<TGAutomation> row = new UITableItem<TGAutomation>(item);
			row.setText(0, getLabel(item.getType()));
			row.setText(1, TGTempo.formatValue(1 + (double) item.getPosition() / TGDuration.QUARTER_TIME));
			row.setText(2, TGTempo.formatValue(itemValue));
			row.setText(3, TuxGuitar.getProperty(item.isGradual() ? "yes" : "no"));
			this.table.addItem(row);
		}
	}

	private void process(TGAutomation automation, boolean remove) {
		TGActionProcessor processor = new TGActionProcessor(this.context, TGSetAutomationAction.NAME);
		processor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE, this.getMeasure());
		processor.setAttribute(TGSetAutomationAction.ATTRIBUTE_AUTOMATION, automation);
		processor.setAttribute(TGSetAutomationAction.ATTRIBUTE_REMOVE, remove);
		processor.process();
	}

	public void processEvent(TGEvent event) {
		if (TGUpdateEvent.EVENT_TYPE.equals(event.getEventType())) {
			TGSynchronizer.getInstance(this.context).executeLater(() -> {
				if (!this.dialog.isDisposed()) {
					this.updateTable();
				}
			});
		}
	}
}
