package app.tuxguitar.editor.action.track;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGContext;

/** hides the score or the tablature of one track */
public class TGToggleTrackDisplayAction extends TGActionBase {

	public static final String NAME_SCORE = "action.track.toggle-score";
	public static final String NAME_TABLATURE = "action.track.toggle-tablature";

	private final boolean score;

	public TGToggleTrackDisplayAction(TGContext context, boolean score) {
		super(context, (score ? NAME_SCORE : NAME_TABLATURE));
		this.score = score;
	}

	protected void processAction(TGActionContext context) {
		TGTrack track = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK);
		if (this.score) {
			track.setScoreVisible(!track.isScoreVisible());
		} else {
			track.setTablatureVisible(!track.isTablatureVisible());
		}
	}
}
