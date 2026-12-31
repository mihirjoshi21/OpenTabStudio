package app.tuxguitar.editor.action.note;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.helpers.TGFretFinder;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.util.TGContext;

/** Replaces the notes of a beat with other ones, defined by their pitch: strings are chosen to be easy to play */
public class TGInsertPitchesAction extends TGActionBase {

	public static final String NAME = "action.note.general.insert-pitches";

	/** int[], midi values */
	public static final String ATTRIBUTE_PITCHES = NAME + "-pitches";
	/** int[], number of the string for each pitch, 0 if it is not known. Can be null */
	public static final String ATTRIBUTE_STRINGS = NAME + "-strings";

	private static final int MAX_PERCUSSION_KEY = 127;

	public TGInsertPitchesAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGSongManager songManager = getSongManager(context);
		TGTrack track = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK);
		TGMeasure measure = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE);
		TGBeat beat = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT);
		TGVoice voice = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_VOICE);
		TGDuration duration = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_DURATION);
		Integer velocity = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_VELOCITY);
		int[] pitches = context.getAttribute(ATTRIBUTE_PITCHES);
		int[] strings = context.getAttribute(ATTRIBUTE_STRINGS);

		List<TGNote> notes = this.createNotes(songManager, track, measure, beat, voice.getIndex(), pitches, strings);
		if (notes.isEmpty()) {
			return;
		}
		int voiceIndex = voice.getIndex();
		long start = beat.getStart();
		boolean freeEditionMode = songManager.isFreeEditionMode(measure);
		duration = duration.clone(songManager.getFactory());
		for (TGNote note : new ArrayList<TGNote>(beat.getVoice(voiceIndex).getNotes())) {
			songManager.getMeasureManager().removeNote(note, false);
		}
		for (TGNote note : notes) {
			note.setVelocity(velocity);
			if (freeEditionMode) {
				songManager.getMeasureManager().addNoteWithoutControl(beat, note, duration, voiceIndex);
			} else {
				songManager.getMeasureManager().addNote(measure, start, note, duration, voiceIndex);
			}
		}
		context.setAttribute(ATTRIBUTE_SUCCESS, Boolean.TRUE);
	}

	private List<TGNote> createNotes(TGSongManager songManager, TGTrack track, TGMeasure measure, TGBeat beat, int voice, int[] pitches, int[] strings) {
		int maxFret = (track.isPercussion() ? MAX_PERCUSSION_KEY : track.getMaxFret());
		int transposition = (track.isPercussion() ? 0 : track.getOffset() + track.getCapo());
		List<TGNote> notes = new ArrayList<TGNote>();
		List<Integer> remaining = new ArrayList<Integer>();
		List<Integer> usedStrings = new ArrayList<Integer>();
		for (int i = 0; i < pitches.length; i++) {
			int pitch = pitches[i] - transposition;
			int string = (strings != null ? strings[i] : 0);
			int fret = (string >= 1 && string <= track.stringCount() ? pitch - track.getString(string).getValue() : -1);
			if (fret >= 0 && fret <= maxFret && !usedStrings.contains(string)) {
				notes.add(this.createNote(songManager, string, fret));
				usedStrings.add(string);
			} else if (!remaining.contains(pitch)) {
				remaining.add(pitch);
			}
		}
		TGFretFinder finder = new TGFretFinder(track.getStrings(), maxFret);
		finder.setPosition(this.getPosition(songManager, measure, beat, voice));
		int[] found = finder.find(remaining, usedStrings);
		for (int i = 0; i < found.length; i++) {
			if (found[i] > 0) {
				notes.add(this.createNote(songManager, found[i], remaining.get(i) - track.getString(found[i]).getValue()));
			}
		}
		return notes;
	}

	private TGNote createNote(TGSongManager songManager, int string, int fret) {
		TGNote note = songManager.getFactory().newNote();
		note.setString(string);
		note.setValue(fret);
		return note;
	}

	/** where the hand is: lowest fret of previous notes */
	private int getPosition(TGSongManager songManager, TGMeasure measure, TGBeat beat, int voice) {
		TGMeasure current = measure;
		TGVoice previous = songManager.getMeasureManager().getPreviousVoice(measure.getBeats(), beat, voice);
		while (current != null) {
			while (previous != null) {
				int lowest = Integer.MAX_VALUE;
				for (TGNote note : previous.getNotes()) {
					lowest = (note.getValue() > 0 ? Math.min(lowest, note.getValue()) : lowest);
				}
				if (lowest != Integer.MAX_VALUE) {
					return lowest;
				}
				previous = songManager.getMeasureManager().getPreviousVoice(current.getBeats(), previous.getBeat(), voice);
			}
			current = songManager.getTrackManager().getPrevMeasure(current);
			previous = (current != null ? songManager.getMeasureManager().getLastVoice(current.getBeats(), voice) : null);
		}
		return 0;
	}
}
