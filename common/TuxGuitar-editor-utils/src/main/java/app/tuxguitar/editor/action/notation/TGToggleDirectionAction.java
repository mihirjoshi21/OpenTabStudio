package app.tuxguitar.editor.action.notation;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.util.TGContext;

public class TGToggleDirectionAction extends TGActionBase {

	public static final String NAME_PREFIX = "action.measure.direction.";

	private final TGDirection direction;

	public TGToggleDirectionAction(TGContext context, TGDirection direction) {
		super(context, getActionName(direction));
		this.direction = direction;
	}

	public static String getActionName(TGDirection direction) {
		return NAME_PREFIX + direction.getCode();
	}

	protected void processAction(TGActionContext context) {
		TGMeasureHeader header = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_HEADER);
		if (header != null) {
			header.setDirection(this.direction, !header.hasDirection(this.direction));
		}
	}
}
