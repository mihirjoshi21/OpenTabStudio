package app.tuxguitar.editor.action.song;

import java.util.List;
import java.util.Map;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.util.TGContext;

public class TGSetAudioTrackAction extends TGActionBase {

	public static final String NAME = "action.song.set-audio-track";

	/** TGAudioTrack, or null to remove it */
	public static final String ATTRIBUTE_AUDIO_TRACK = NAME + "-track";

	/** Map: index of measure, list of TGSyncPoint. They replace all current ones */
	public static final String ATTRIBUTE_SYNC_POINTS = NAME + "-sync-points";

	public TGSetAudioTrackAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSong song = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG);
		Map<Integer, List<TGSyncPoint>> points = context.getAttribute(ATTRIBUTE_SYNC_POINTS);
		song.setAudioTrack(context.getAttribute(ATTRIBUTE_AUDIO_TRACK));
		for (int i = 0; i < song.countMeasureHeaders(); i++) {
			TGMeasureHeader header = song.getMeasureHeader(i);
			header.getSyncPoints().clear();
			if (points != null && points.get(i) != null) {
				header.getSyncPoints().addAll(points.get(i));
			}
		}
	}
}
