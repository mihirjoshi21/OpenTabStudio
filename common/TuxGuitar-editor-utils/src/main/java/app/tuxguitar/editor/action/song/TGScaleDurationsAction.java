package app.tuxguitar.editor.action.song;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.helpers.TGTimeScaleHelper;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGException;
import app.tuxguitar.util.TGMessagesManager;
import app.tuxguitar.util.error.TGErrorManager;

/** notes of the whole song become 2 times longer or shorter */
public class TGScaleDurationsAction extends TGActionBase {

	public static final String NAME = "action.song.scale-durations";

	public static final String ATTRIBUTE_DOUBLE = "double";
	public static final String ATTRIBUTE_KEEP_SPEED = "keepSpeed";

	public TGScaleDurationsAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSong song = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG);
		boolean keepSpeed = !Boolean.FALSE.equals(context.getAttribute(ATTRIBUTE_KEEP_SPEED));
		TGTimeScaleHelper helper = new TGTimeScaleHelper(getSongManager(context));
		try {
			if (Boolean.TRUE.equals(context.getAttribute(ATTRIBUTE_DOUBLE))) {
				helper.doubleDurations(song, keepSpeed);
			} else {
				helper.halveDurations(song, keepSpeed);
			}
		} catch (IllegalArgumentException e) {
			// song is not modified
			TGErrorManager.getInstance(getContext()).handleError(new TGException(TGMessagesManager.getProperty("tools.scale-durations.error"), e));
		}
	}
}
