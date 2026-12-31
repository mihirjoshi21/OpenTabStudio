package app.tuxguitar.io.midi;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeSet;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGPickStroke;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;

/** Makes several tracks from each one: this is useful to use different sounds, or volumes, in a digital audio workstation */
class MidiTrackSplitter {

	private static final String[] DRUMS = {"Kick", "Snare", "Hi-Hat", "Toms", "Crash", "Ride", "Percussion"};
	private static final String[] ARTICULATIONS = {"Normal", "Palm Mute", "Dead Note", "Ghost Note", "Staccato", "Let Ring", "Harmonic", "Tapping",
			"Slap", "Pop", "Hammer-on", "Slide", "Bend", "Vibrato", "Tremolo Bar", "Tremolo Picking", "Trill", "Accent", "Heavy Accent", "Fade In", "Pick Up", "Pick Down"};

	private final TGFactory factory = new TGFactory();
	private final boolean articulations;
	private final boolean drums;

	MidiTrackSplitter(boolean articulations, boolean drums) {
		this.articulations = articulations;
		this.drums = drums;
	}

	/** song is not modified */
	TGSong split(TGSong song) {
		TGSongManager songManager = new TGSongManager(this.factory);
		TGSong result = song.clone(this.factory);
		List<TGTrack> tracks = new ArrayList<TGTrack>();
		for (int i = 0; i < result.countTracks(); i++) {
			TGTrack track = result.getTrack(i);
			boolean percussion = songManager.isPercussionChannel(result, track.getChannelId());
			tracks.addAll((percussion ? this.drums : this.articulations) ? split(result, track, percussion) : java.util.Collections.singletonList(track.clone(this.factory, result)));	// original ones are cleared when they are removed
		}
		while (result.countTracks() > 0) {
			result.removeTrack(result.getTrack(0));
		}
		for (TGTrack track : tracks) {
			track.setNumber(result.countTracks() + 1);
			result.addTrack(track);
		}
		return result;
	}

	private List<TGTrack> split(TGSong song, TGTrack track, boolean percussion) {
		Map<String, Integer> groups = (percussion ? getDrumGroups(track) : getArticulationGroups(track));
		List<TGTrack> tracks = new ArrayList<TGTrack>();
		for (int group : new TreeSet<Integer>(groups.values())) {
			TGTrack copy = track.clone(this.factory, song);
			copy.setName(track.getName() + " - " + (percussion ? DRUMS : ARTICULATIONS)[group]);
			for (int m = 0; m < copy.countMeasures(); m++) {
				for (TGBeat beat : copy.getMeasure(m).getBeats()) {
					for (int v = 0; v < beat.countVoices(); v++) {
						for (TGNote note : new ArrayList<TGNote>(beat.getVoice(v).getNotes())) {
							if (groups.get(getKey(m, beat, v, note)) != group) {
								beat.getVoice(v).removeNote(note);
							}
						}
					}
				}
			}
			tracks.add(copy);
		}
		return (tracks.isEmpty() ? java.util.Collections.singletonList(track.clone(this.factory, song)) : tracks);
	}

	private static String getKey(int measure, TGBeat beat, int voice, TGNote note) {
		return measure + "/" + beat.getStart() + "/" + voice + "/" + note.getString();
	}

	private static Map<String, Integer> getDrumGroups(TGTrack track) {
		Map<String, Integer> groups = new LinkedHashMap<String, Integer>();
		for (int m = 0; m < track.countMeasures(); m++) {
			for (TGBeat beat : track.getMeasure(m).getBeats()) {
				for (int v = 0; v < beat.countVoices(); v++) {
					for (TGNote note : beat.getVoice(v).getNotes()) {
						groups.put(getKey(m, beat, v, note), getDrum(track.getString(note.getString()).getValue() + note.getValue()));
					}
				}
			}
		}
		return groups;
	}

	/** @param key of General MIDI */
	static int getDrum(int key) {
		switch (key) {
			case 35: case 36: return 0;
			case 37: case 38: case 40: return 1;
			case 42: case 44: case 46: return 2;
			case 41: case 43: case 45: case 47: case 48: case 50: return 3;
			case 49: case 52: case 55: case 57: return 4;
			case 51: case 53: case 59: return 5;
			default: return 6;
		}
	}

	private static Map<String, Integer> getArticulationGroups(TGTrack track) {
		Map<String, Integer> groups = new LinkedHashMap<String, Integer>();
		Map<String, TGNote> previousNotes = new HashMap<String, TGNote>();	// for each voice and string
		Map<String, Integer> previousGroups = new HashMap<String, Integer>();
		for (int m = 0; m < track.countMeasures(); m++) {
			TGMeasure measure = track.getMeasure(m);
			List<TGBeat> beats = new ArrayList<TGBeat>(measure.getBeats());
			beats.sort((b1, b2) -> Long.compare(b1.getPreciseStart(), b2.getPreciseStart()));
			for (TGBeat beat : beats) {
				for (int v = 0; v < beat.countVoices(); v++) {
					TGVoice voice = beat.getVoice(v);
					for (TGNote note : voice.getNotes()) {
						String string = v + "/" + note.getString();
						TGNote previous = previousNotes.get(string);
						// these notes are needed to play the previous one
						boolean sameAsPrevious = (previous != null && (note.isTiedNote() || previous.getEffect().isSlide()));
						int group = (sameAsPrevious ? previousGroups.get(string) : getArticulation(note.getEffect(), beat.getPickStroke().getDirection()));
						groups.put(getKey(m, beat, v, note), group);
						previousNotes.put(string, note);
						previousGroups.put(string, group);
					}
				}
			}
		}
		return groups;
	}

	/** when there are several ones, the one which changes the sound most */
	private static int getArticulation(TGNoteEffect effect, int pickStroke) {
		boolean[] applied = {false, effect.isPalmMute(), effect.isDeadNote(), effect.isGhostNote(), effect.isStaccato(), effect.isLetRing(), effect.isHarmonic(), effect.isTapping(),
				effect.isSlapping(), effect.isPopping(), effect.isHammer(), effect.isSlide(), effect.isBend(), effect.isVibrato(), effect.isTremoloBar(), effect.isTremoloPicking(), effect.isTrill(),
				effect.isAccentuatedNote(), effect.isHeavyAccentuatedNote(), effect.isFadeIn(), pickStroke == TGPickStroke.PICK_STROKE_UP, pickStroke == TGPickStroke.PICK_STROKE_DOWN};
		for (int i = 1; i < applied.length; i++) {
			if (applied[i]) {
				return i;
			}
		}
		return 0;
	}
}
