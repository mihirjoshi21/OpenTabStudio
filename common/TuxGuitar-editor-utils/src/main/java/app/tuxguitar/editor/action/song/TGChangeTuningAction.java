package app.tuxguitar.editor.action.song;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

/** tuning of all tracks, except percussions */
public class TGChangeTuningAction extends TGActionBase {

	public static final String NAME = "action.song.change-tuning";

	public static final String ATTRIBUTE_SEMITONES = "semitones";

	public TGChangeTuningAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSong song = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG);
		Integer semitones = context.getAttribute(ATTRIBUTE_SEMITONES);
		getSongManager(context).changeTuning(song, semitones);
	}
}
