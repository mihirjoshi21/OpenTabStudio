package app.tuxguitar.android.menu.controller;

import android.view.Menu;

import app.tuxguitar.android.R;
import app.tuxguitar.android.action.TGActionProcessorListener;
import app.tuxguitar.android.activity.TGActivity;
import app.tuxguitar.android.view.dialog.stroke.TGStrokeDialogController;
import app.tuxguitar.android.view.tablature.TGSongViewController;
import app.tuxguitar.editor.action.note.TGChangePickStrokeDownAction;
import app.tuxguitar.editor.action.note.TGChangePickStrokeUpAction;
import app.tuxguitar.editor.action.note.TGChangeStrokeAction;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGPickStroke;
import app.tuxguitar.song.models.TGStroke;

/** menus with the strokes of the selected beat */
public abstract class TGBeatMenuBase extends TGMenuBase {

	public TGBeatMenuBase(TGActivity activity) {
		super(activity);
	}

	protected void initializeStrokeItems(Menu menu, boolean enabled) {
		TGBeat beat = TGSongViewController.getInstance(findContext()).getCaret().getSelectedBeat();
		int pickStroke = (beat != null ? beat.getPickStroke().getDirection() : TGPickStroke.PICK_STROKE_NONE);

		this.initializeItem(menu, R.id.action_change_pickstroke_up, this.createActionProcessor(TGChangePickStrokeUpAction.NAME), enabled, pickStroke == TGPickStroke.PICK_STROKE_UP);
		this.initializeItem(menu, R.id.action_change_pickstroke_down, this.createActionProcessor(TGChangePickStrokeDownAction.NAME), enabled, pickStroke == TGPickStroke.PICK_STROKE_DOWN);
		this.initializeBrushItem(menu, R.id.action_change_stroke_up, beat, TGStroke.STROKE_UP, enabled);
		this.initializeBrushItem(menu, R.id.action_change_stroke_down, beat, TGStroke.STROKE_DOWN, enabled);
		this.initializeItem(menu, R.id.action_change_stroke, new TGStrokeDialogController(), enabled);
	}

	/** the dialog is only needed to choose another duration */
	private void initializeBrushItem(Menu menu, int id, TGBeat beat, int direction, boolean enabled) {
		int current = (beat != null ? beat.getStroke().getDirection() : TGStroke.STROKE_NONE);
		TGActionProcessorListener processor = this.createActionProcessor(TGChangeStrokeAction.NAME);
		processor.setAttribute(TGChangeStrokeAction.ATTRIBUTE_STROKE_DIRECTION, (current == direction ? TGStroke.STROKE_NONE : direction));
		processor.setAttribute(TGChangeStrokeAction.ATTRIBUTE_STROKE_VALUE, (current == TGStroke.STROKE_NONE ? TGDuration.SIXTEENTH : beat.getStroke().getValue()));
		this.initializeItem(menu, id, processor, enabled, current == direction);
	}
}
