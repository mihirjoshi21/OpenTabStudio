package app.tuxguitar.app.view.dialog.form;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.view.controller.TGViewContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.song.TGChangeTuningAction;
import app.tuxguitar.editor.action.song.TGScaleDurationsAction;
import app.tuxguitar.editor.action.track.TGAddInstrumentTrackAction;
import app.tuxguitar.player.base.MidiInstrument;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.ui.widget.UICheckBox;
import app.tuxguitar.ui.widget.UIDropDownSelect;
import app.tuxguitar.ui.widget.UISelectItem;
import app.tuxguitar.ui.widget.UITextField;
import app.tuxguitar.util.TGMessagesManager;

/** dialogs which only ask a few values, then execute an action */
public enum TGFormDialogs {

	ADD_INSTRUMENT_TRACK("track.add-instrument") {
		public void openView(TGViewContext context) {
			TGFormDialog form = new TGFormDialog(context, this.getTitle());
			UIDropDownSelect<Integer> instrument = form.addDropDown(TuxGuitar.getProperty("track.instrument"));
			instrument.addItem(new UISelectItem<Integer>(TuxGuitar.getProperty("track.add-instrument.percussion"), TGAddInstrumentTrackAction.PERCUSSION));
			MidiInstrument[] instruments = TGMessagesManager.getInstruments();
			for (int i = 0; i < instruments.length; i++) {
				instrument.addItem(new UISelectItem<Integer>(instruments[i].getName(), i));
			}
			instrument.setSelectedValue((int) TGChannel.DEFAULT_PROGRAM);
			UITextField name = form.addText(TuxGuitar.getProperty("name"), "");
			form.open(() -> {
				TGActionProcessor action = this.createAction(context, TGAddInstrumentTrackAction.NAME);
				action.setAttribute(TGAddInstrumentTrackAction.ATTRIBUTE_PROGRAM, instrument.getSelectedValue());
				action.setAttribute(TGAddInstrumentTrackAction.ATTRIBUTE_TRACK_NAME, name.getText());
				action.process();
			});
		}
	},

	CHANGE_TUNING("tools.change-tuning") {
		public void openView(TGViewContext context) {
			TGFormDialog form = new TGFormDialog(context, this.getTitle());
			UIDropDownSelect<Integer> semitones = form.addSemitones(TuxGuitar.getProperty("tools.change-tuning.semitones"), 12, 0);
			form.open(() -> {
				TGActionProcessor action = this.createAction(context, TGChangeTuningAction.NAME);
				action.setAttribute(TGChangeTuningAction.ATTRIBUTE_SEMITONES, semitones.getSelectedValue());
				action.process();
			});
		}
	},

	SCALE_DURATIONS("tools.scale-durations") {
		public void openView(TGViewContext context) {
			TGFormDialog form = new TGFormDialog(context, this.getTitle());
			UIDropDownSelect<Boolean> mode = form.addDropDown(TuxGuitar.getProperty("tools.scale-durations.mode"));
			mode.addItem(new UISelectItem<Boolean>(TuxGuitar.getProperty("tools.scale-durations.double"), Boolean.TRUE));
			mode.addItem(new UISelectItem<Boolean>(TuxGuitar.getProperty("tools.scale-durations.half"), Boolean.FALSE));
			mode.setSelectedValue(Boolean.TRUE);
			UICheckBox keepSpeed = form.addCheckBox(TuxGuitar.getProperty("tools.scale-durations.keep-speed"), true);
			form.open(() -> {
				TGActionProcessor action = this.createAction(context, TGScaleDurationsAction.NAME);
				action.setAttribute(TGScaleDurationsAction.ATTRIBUTE_DOUBLE, mode.getSelectedValue());
				action.setAttribute(TGScaleDurationsAction.ATTRIBUTE_KEEP_SPEED, keepSpeed.isSelected());
				action.process();
			});
		}
	};

	private final String key;

	private TGFormDialogs(String key) {
		this.key = key;
	}

	public abstract void openView(TGViewContext context);

	/** title of the dialog, and text in menus */
	public String getKey() {
		return this.key;
	}

	public String getActionName() {
		return "action.gui.open-" + this.key.replace('.', '-');
	}

	protected String getTitle() {
		return TuxGuitar.getProperty(this.key);
	}

	protected TGActionProcessor createAction(TGViewContext context, String name) {
		TGActionProcessor action = new TGActionProcessor(context.getContext(), name);
		action.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG, context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG));
		return action;
	}
}
