package app.tuxguitar.editor.action.track;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGContext;

/** new track and its instrument, in a single step */
public class TGAddInstrumentTrackAction extends TGActionBase {

	public static final String NAME = "action.track.add-instrument-track";

	public static final String ATTRIBUTE_PROGRAM = "program";
	public static final String ATTRIBUTE_TRACK_NAME = "trackName";

	public static final int PERCUSSION = -1;

	public TGAddInstrumentTrackAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSong song = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG);
		int program = context.getAttribute(ATTRIBUTE_PROGRAM);
		String name = context.getAttribute(ATTRIBUTE_TRACK_NAME);
		TGTrack track = getSongManager(context).addTrack(song, program, (program == PERCUSSION), name);
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK, track);
	}
}
