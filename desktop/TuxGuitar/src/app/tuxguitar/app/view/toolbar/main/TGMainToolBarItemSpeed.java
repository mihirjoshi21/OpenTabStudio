package app.tuxguitar.app.view.toolbar.main;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.app.action.impl.transport.TGTransportSpeedAction;
import app.tuxguitar.app.ui.TGApplication;
import app.tuxguitar.app.view.component.tab.TGControl;
import app.tuxguitar.app.view.component.tabfolder.TGTabFolder;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIControl;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.util.TGContext;

/** speed, in percent of the tempo of the song */
public class TGMainToolBarItemSpeed extends TGMainToolBarItem {

	private static final int LIST_MIN = 25;
	private static final int LIST_MAX = 150;
	private static final float MAX_WIDTH = 80f;

	private UIDropDownSelect<Integer> select;
	private Integer otherValue;	// a value which is not a multiple of the step

	public TGMainToolBarItemSpeed(TGMainToolBarItemConfig config, final TGContext context, UIPanel parent) {
		super(config);
		this.select = TGApplication.getInstance(context).getFactory().createDropDownSelect(parent);
		this.fill(null);
		this.update(context, false);
		this.select.addSelectionListener(new UISelectionListener() {
			public void onSelect(UISelectionEvent event) {
				Integer percent = TGMainToolBarItemSpeed.this.select.getSelectedValue();
				if (percent != null && percent != MidiPlayer.getInstance(context).getMode().getCurrentPercent()) {
					TGActionProcessor processor = new TGActionProcessor(context, TGTransportSpeedAction.NAME);
					processor.setAttribute(TGTransportSpeedAction.ATTRIBUTE_PERCENT, percent);
					processor.process();
				}
				// keyboard shall control the score, not this list
				TGControl control = TGTabFolder.getInstance(context).findSelectedControl();
				if (control != null) {
					control.setFocus();
				}
			}
		});
	}

	private void fill(Integer other) {
		List<Integer> values = new ArrayList<Integer>();
		for (int value = LIST_MIN; value <= LIST_MAX; value += TGTransportSpeedAction.STEP) {
			if (other != null && other < value && (values.isEmpty() || values.get(values.size() - 1) < other)) {
				values.add(other);
			}
			values.add(value);
		}
		if (other != null && other > LIST_MAX) {
			values.add(other);
		}
		this.select.removeItems();
		for (Integer value : values) {
			this.select.addItem(new UISelectItem<Integer>(value + "%", value));
		}
		this.otherValue = other;
	}

	@Override
	public void setLayoutProperties(UITableLayout layout) {
		layout.set(this.select, UITableLayout.MAXIMUM_PACKED_WIDTH, MAX_WIDTH);
	}

	@Override
	public UIControl getControl() {
		return this.select;
	}

	@Override
	public void update(TGContext context, boolean running) {
		int percent = MidiPlayer.getInstance(context).getMode().getCurrentPercent();
		boolean listed = (percent >= LIST_MIN && percent <= LIST_MAX && percent % TGTransportSpeedAction.STEP == 0);
		if (listed ? this.otherValue != null : !Integer.valueOf(percent).equals(this.otherValue)) {
			this.fill(listed ? null : percent);
		}
		Integer selected = this.select.getSelectedValue();
		if (selected == null || selected != percent) {
			this.select.setSelectedValue(percent);
		}
	}
}
