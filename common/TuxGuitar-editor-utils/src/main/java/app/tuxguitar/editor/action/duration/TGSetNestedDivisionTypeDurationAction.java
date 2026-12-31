package app.tuxguitar.editor.action.duration;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.action.TGActionManager;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.util.TGContext;

/** tuplet inside a tuplet: the duration must already have a division type */
public class TGSetNestedDivisionTypeDurationAction extends TGActionBase {

	public static final String NAME = "action.note.duration.set-nested-division-type";

	public static final String PROPERTY_DIVISION_TYPE = TGDivisionType.class.getName();

	public TGSetNestedDivisionTypeDurationAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		TGDivisionType divisionType = (TGDivisionType) context.getAttribute(PROPERTY_DIVISION_TYPE);
		TGDuration duration = (TGDuration) context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_DURATION);

		if (duration.getDivision().isEqual(TGDivisionType.NORMAL)) {
			return;
		}
		duration.getNestedDivision().copyFrom(divisionType);

		TGActionManager tgActionManager = TGActionManager.getInstance(getContext());
		tgActionManager.execute(TGSetDurationAction.NAME, context);
	}
}
