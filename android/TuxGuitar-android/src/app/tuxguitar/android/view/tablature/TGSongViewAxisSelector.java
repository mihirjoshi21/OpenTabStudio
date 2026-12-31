// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.android.view.tablature;

import app.tuxguitar.android.action.impl.caret.TGMoveToAction;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.graphics.control.TGBeatImpl;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.graphics.control.TGMeasureImpl;
import app.tuxguitar.graphics.control.TGNoteImpl;
import app.tuxguitar.graphics.control.TGScoreEntry;
import app.tuxguitar.graphics.control.TGVoiceImpl;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.util.TGAbstractContext;
import app.tuxguitar.graphics.control.TGTrackImpl;
import app.tuxguitar.graphics.control.TGTrackSpacing;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGString;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class TGSongViewAxisSelector {

	private TGSongViewController controller;

	public TGSongViewAxisSelector(TGSongViewController controller) {
		this.controller = controller;
	}

	public boolean select(float x, float y, boolean requestSmartMenu) {
		if( x >= 0 && y >= 0 ){
			TGTrackImpl track = findSelectedTrack(y);
			if (track != null) {
				TGMeasureImpl measure = findSelectedMeasure(track, x, y);
				if (measure != null) {
					TGBeat beat = findSelectedBeat(measure, x);
					if (beat != null) {
						TGString string = findSelectedString(measure, beat, y);
						if( string == null ){
							string = this.controller.getCaret().getSelectedString();
						}

						Map<String, Object> smartMenuProperties = null;
						if( requestSmartMenu ) {
							smartMenuProperties = this.findSmartMenuProperties(track, measure, beat, x);
						}

						this.callMoveTo(track, measure, beat, string, smartMenuProperties);

						return true;
					}
				}
			}
		}
		return false;
	}

	private TGTrackImpl findSelectedTrack(float y){
		TGLayout layout = this.controller.getLayout();
		int number = layout.getTrackNumberAt(y);
		if(number >= 0){
			return (TGTrackImpl)layout.getSongManager().getTrack(this.controller.getSong(), number);
		}
		return null;
	}

	private TGMeasureImpl findSelectedMeasure(TGTrackImpl track, float x, float y){
		TGMeasureImpl measure = null;
		float minorDistance = 0;

		Iterator<?> it = track.getMeasures();
		while(it.hasNext()){
			TGMeasureImpl m = (TGMeasureImpl)it.next();
			if(!m.isOutOfBounds() && m.getTs() != null){
				boolean isAtX = (x >= m.getPosX() && x <= m.getPosX() + m.getWidth(this.controller.getLayout()) + m.getSpacing());
				if(isAtX){
					float measureHeight = m.getTs().getSize();
					float distanceY = Math.min(Math.abs(y - (m.getPosY())),Math.abs(y - ( m.getPosY() + measureHeight - 10)));
					if(measure == null || distanceY < minorDistance){
						measure = m;
						minorDistance = distanceY;
					}
				}
			}
		}
		return measure;
	}

	private TGBeatImpl findSelectedBeat(TGMeasureImpl measure, float x){
		TGLayout layout = this.controller.getLayout();
		int voice = this.controller.getCaret().getVoice();
		float posX = measure.getHeaderImpl().getLeftSpacing(layout) + measure.getPosX();
		float bestDiff = -1;
		TGBeatImpl bestBeat = null;
		Iterator<?> it = measure.getBeats().iterator();
		while(it.hasNext()){
			TGBeatImpl beat = (TGBeatImpl)it.next();
			if(!beat.getVoice(voice).isEmpty()){
				float diff = Math.abs(x - (posX + (beat.getPosX() + beat.getSpacing(layout))));
				if(bestDiff == -1 || diff < bestDiff){
					bestBeat = beat;
					bestDiff = diff;
				}
			}
		}
		if( bestBeat == null ){
			bestBeat = (TGBeatImpl) layout.getSongManager().getMeasureManager().getFirstBeat(measure.getBeats());
		}
		return bestBeat;
	}

	/**
	 * adds a note at this position of the score, or removes it if it exists already
	 * @return false if there is nothing to change at this position
	 */
	public boolean fillScoreNote(TGAbstractContext context, float x, float y) {
		TGLayout layout = this.controller.getLayout();
		TGCaret caret = this.controller.getCaret();
		TGTrackImpl track = findSelectedTrack(y);
		TGMeasureImpl measure = (track != null ? findSelectedMeasure(track, x, y) : null);
		if (measure == null || track.isPercussion()) {
			return false;
		}
		Integer value = TGScoreEntry.findNoteValue(layout, measure, y, this.controller.isNatural());
		TGVoiceImpl voice = TGScoreEntry.findBestVoice(layout, measure, x, caret.getVoice(), caret.getDuration());
		if (value == null || voice == null) {
			return false;
		}
		TGNote note = TGScoreEntry.findNote(layout, voice, value);
		TGString string = (note != null ? track.getString(note.getString()) : TGScoreEntry.findBestString(track, voice, value));
		// same line with another accidental: note is replaced, both would be drawn at the same place
		Integer otherValue = TGScoreEntry.findNoteValue(layout, measure, y, !this.controller.isNatural());
		TGNote otherNote = (note == null && otherValue != null ? TGScoreEntry.findNote(layout, voice, otherValue) : null);
		if (otherNote != null && value >= track.getString(otherNote.getString()).getValue()) {
			string = track.getString(otherNote.getString());
		}
		if (string == null) {
			return false;
		}
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK, track);
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE, measure);
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT, voice.getBeat());
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_VOICE, voice);
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_STRING, string);
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE, note);
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_FRET, value - string.getValue());
		context.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_POSITION, TGScoreEntry.findStart(layout, voice, x));
		return true;
	}

	/** without tablature, string of the nearest note */
	private TGString findStringOnScore(TGMeasureImpl measure, TGBeat beat, float y) {
		float top = measure.getPosY() + measure.getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES);
		float center = (y - top - this.controller.getLayout().getScoreLineSpacing() / 2f);
		TGNoteImpl best = null;
		for (int i = 0; i < beat.countVoices(); i++) {
			for (TGNote voiceNote : beat.getVoice(i).getNotes()) {
				TGNoteImpl note = (TGNoteImpl) voiceNote;
				if (best == null || Math.abs(center - note.getScorePosY()) < Math.abs(center - best.getScorePosY())) {
					best = note;
				}
			}
		}
		return (best != null ? measure.getTrack().getString(best.getString()) : null);
	}

	private TGString findSelectedString(TGMeasureImpl measure, TGBeat beat, float y) {
		if (!this.controller.isTablatureVisible()) {
			return findStringOnScore(measure, beat, y);
		}
		TGString string = null;
		float stringSpacing = this.controller.getLayout().getStringSpacing();
		float minorDistance = 0;
		float firstStringY = measure.getPosY() + measure.getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE);

		Iterator<?> it = measure.getTrack().getStrings().iterator();
		while(it.hasNext()){
			TGString currString = (TGString)it.next();
			float distanceX = Math.abs(y - (firstStringY + ((currString.getNumber() * stringSpacing) - stringSpacing)));
			if(string == null || distanceX < minorDistance){
				string = currString;
				minorDistance = distanceX;
			}
		}

		return string;
	}

	private Map<String, Object> findSmartMenuProperties(TGTrackImpl track, TGMeasureImpl measure, TGBeat beat, float x) {
		Map<String, Object> map = new HashMap<String, Object>();
		map.put(TGSongViewSmartMenu.REQUEST_SMART_MENU, true);

		TGLayout layout = this.controller.getLayout();
		float measureX1 = measure.getPosX();
		float measureX2 = (measureX1 + measure.getWidth(layout) + measure.getSpacing());
		float noteWidth = (((layout.getStringSpacing() - (2.0f * layout.getScale())) * 2) / 2f);

		float leftX1 = measureX1;
		float leftX2 = (leftX1 + measure.getHeaderImpl().getLeftSpacing(layout) + measure.getFirstNoteSpacing(layout) - noteWidth);
		float rightX1 = (measureX2 - measure.getHeaderImpl().getRightSpacing(layout) + noteWidth);
		float rightX2 = measureX2;
		if( x >= leftX1 && x <= leftX2 || x >= rightX1 && x <= rightX2) {
			map.put(TGSongViewSmartMenu.MEASURE_AREA_SELECTED, true);
		}

		return map;
	}

	private void callMoveTo(TGTrackImpl track, TGMeasureImpl measure, TGBeat beat, TGString string, Map<String, Object> smartMenuProperties) {
		TGActionProcessor tgActionProcessor = new TGActionProcessor(this.controller.getContext(), TGMoveToAction.NAME);
		tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK, track);
		tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE, measure);
		tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT, beat);
		tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_STRING, string);

		if( smartMenuProperties != null ) {
			for(Map.Entry<String, Object> entry : smartMenuProperties.entrySet()) {
				tgActionProcessor.setAttribute(entry.getKey(), entry.getValue());
			}
		}
		tgActionProcessor.processOnNewThread();
	}
}
