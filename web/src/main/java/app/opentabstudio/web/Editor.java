package app.opentabstudio.web;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.graphics.control.TGFactoryImpl;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.helpers.TGStoredBeatList;
import app.tuxguitar.song.managers.TGMeasureManager;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.managers.TGTrackManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGColor;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGText;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.song.models.effects.TGEffectTremoloBar;
import app.tuxguitar.song.models.effects.TGEffectTremoloPicking;
import app.tuxguitar.song.models.effects.TGEffectTrill;

/** song, position of the caret, and all changes which the page can ask for. Does not need a browser, so it can be tested in Java */
public class Editor {

	private static final int MAX_STEPS = 200;
	private static final int MAX_SONG_STEPS = 30;	// copies of the whole song need more memory
	private static final int TWO_DIGITS_DELAY = 1000;
	private static final String[] EFFECTS = { "dead", "ghost", "accent", "heavy-accent", "staccato", "vibrato", "slide", "hammer", "palm-mute", "let-ring",
		"tapping", "slapping", "popping", "fade-in" };

	private final TGFactory factory = new TGFactoryImpl();
	private final TGSongManager manager = new TGSongManager(this.factory);
	private final TGMeasureManager measures = this.manager.getMeasureManager();
	private final TGTrackManager tracks = this.manager.getTrackManager();
	private final TGSong song;

	private int track = 1;
	private int measure;
	private long start;
	private int string = 1;
	private int voice;
	private int velocity = TGVelocities.DEFAULT;
	private TGDuration duration = this.factory.newDuration();
	private int anchorMeasure = -1;	// other end of the selection
	private long anchorStart;

	private final List<Step> undo = new ArrayList<Step>();
	private final List<Step> redo = new ArrayList<Step>();
	private int revision;
	private int changedMeasure;	// number of the measure to draw again, 0 for all of them, -1 for none
	private String message = "";

	private long digitTime;
	private int digitFret;
	private TGStoredBeatList clipboard;

	/** state before a change: one measure of one track, or the whole song */
	private static class Step {
		private int track;
		private int measure;
		private long start;
		private int string;
		private TGMeasure content;
		private TGSong song;
	}

	private interface Change {
		void run();
	}

	private interface NoteChange {
		void run(TGNote note);
	}

	public Editor(TGSong song) {
		this.song = song;
		this.manager.autoCompleteSilences(song);
		this.manager.updatePreciseStart(song);
		this.moveTo(1, 0, 0, 1);
	}

	/** @return a song with one guitar */
	public static TGSong createSong() {
		TGFactory factory = new TGFactoryImpl();
		TGSongManager manager = new TGSongManager(factory);
		TGSong song = manager.newSong();
		song.getChannel(0).setName("Guitar");
		song.getTrack(0).setName("Guitar");
		manager.autoCompleteSilences(song);
		for (int i = 0; i < 7; i ++) {
			manager.autoCompleteSilences(song, manager.addNewMeasureBeforeEnd(song));
		}
		return song;
	}

	/** to copy from a song to another one */
	public void copyFrom(Editor other) {
		this.clipboard = other.clipboard;
	}

	public TGSong getSong() {
		return this.song;
	}

	public TGSongManager getManager() {
		return this.manager;
	}

	public TGTrack getTrack() {
		return this.song.getTrack(this.track - 1);
	}

	public TGMeasure getMeasure() {
		return this.getTrack().getMeasure(this.measure);
	}

	public TGBeat getBeat() {
		TGMeasure measure = this.getMeasure();
		TGBeat beat = this.measures.getBeatPrecise(measure, this.start);
		return (beat != null ? beat : this.measures.getFirstBeat(measure.getBeats()));
	}

	public int getString() {
		return this.string;
	}

	public int getVoice() {
		return this.voice;
	}

	public int getChangedMeasure() {
		return this.changedMeasure;
	}

	public TGNote getNote() {
		return this.measures.getNote(this.getBeat(), this.string);
	}

	// --------------------------------------------------------------- caret

	/** keeps the caret on something which exists */
	private void moveTo(int track, int measure, long start, int string) {
		this.track = Math.max(1, Math.min(this.song.countTracks(), track));
		this.measure = Math.max(0, Math.min(this.song.countMeasureHeaders() - 1, measure));
		if (this.getMeasure().countBeats() == 0) {
			this.measures.autoCompleteSilences(this.getMeasure());
		}
		this.string = Math.max(1, Math.min(this.getTrack().stringCount(), string));
		TGBeat found = this.measures.getFirstBeat(this.getMeasure().getBeats());
		for (TGBeat beat : this.getMeasure().getBeats()) {
			if (beat.getPreciseStart() <= start && beat.getPreciseStart() >= found.getPreciseStart()) {
				found = beat;
			}
		}
		this.start = found.getPreciseStart();
		TGVoice voice = found.getVoice(this.voice);
		if (!voice.isEmpty() && !voice.isRestVoice()) {
			this.duration = voice.getDuration().clone(this.factory);
		}
	}

	public void moveTo(TGMeasure measure, TGBeat beat, int string, boolean extend) {
		this.select(extend);
		int track = measure.getTrack().getNumber();
		if (track != this.track) {
			this.anchorMeasure = -1;
		}
		this.moveTo(track, measure.getNumber() - 1, beat.getPreciseStart(), string);
	}

	/** @return the beats where the current voice has something, or all of them if it is empty */
	private List<TGBeat> getStops(TGMeasure measure) {
		List<TGBeat> stops = new ArrayList<TGBeat>();
		for (TGBeat beat : measure.getBeats()) {
			if (!beat.getVoice(this.voice).isEmpty()) {
				stops.add(beat);
			}
		}
		return (stops.isEmpty() ? new ArrayList<TGBeat>(measure.getBeats()) : stops);
	}

	private void moveRight() {
		for (TGBeat beat : this.getStops(this.getMeasure())) {
			if (beat.getPreciseStart() > this.start) {
				this.moveTo(this.track, this.measure, beat.getPreciseStart(), this.string);
				return;
			}
		}
		if (this.measure + 1 < this.song.countMeasureHeaders()) {
			this.moveToStart(this.measure + 1);
		} else if (this.anchorMeasure < 0) {
			this.change(true, () -> this.manager.autoCompleteSilences(this.song, this.manager.addNewMeasureBeforeEnd(this.song)));
			this.moveToStart(this.measure + 1);
		}
	}

	private void moveLeft() {
		List<TGBeat> stops = this.getStops(this.getMeasure());
		for (int i = stops.size() - 1; i >= 0; i --) {
			if (stops.get(i).getPreciseStart() < this.start) {
				this.moveTo(this.track, this.measure, stops.get(i).getPreciseStart(), this.string);
				return;
			}
		}
		if (this.measure > 0) {
			this.moveTo(this.track, this.measure - 1, Long.MAX_VALUE, this.string);
		}
	}

	private void moveToStart(int measure) {
		this.moveTo(this.track, measure, 0, this.string);
	}

	private void select(boolean extend) {
		if (!extend) {
			this.anchorMeasure = -1;
		} else if (this.anchorMeasure < 0) {
			this.anchorMeasure = this.measure;
			this.anchorStart = this.start;
		}
	}

	public boolean isSelection() {
		return this.anchorMeasure >= 0;
	}

	public boolean isSelected(TGBeat beat) {
		long first = Math.min(this.start, this.anchorStart);
		long last = Math.max(this.start, this.anchorStart);
		return (this.isSelection() && beat.getPreciseStart() >= first && beat.getPreciseStart() <= last);
	}

	/** @return selected beats, or the one of the caret */
	private List<TGBeat> getBeats() {
		List<TGBeat> beats = new ArrayList<TGBeat>();
		if (this.isSelection()) {
			for (int i = Math.min(this.measure, this.anchorMeasure); i <= Math.max(this.measure, this.anchorMeasure); i ++) {
				for (TGBeat beat : this.getTrack().getMeasure(i).getBeats()) {
					if (this.isSelected(beat)) {
						beats.add(beat);
					}
				}
			}
		}
		if (beats.isEmpty()) {
			beats.add(this.getBeat());
		}
		return beats;
	}

	/** @return notes of selected beats, or the one of the caret */
	private List<TGNote> getNotes() {
		List<TGNote> notes = new ArrayList<TGNote>();
		if (this.isSelection()) {
			for (TGBeat beat : this.getBeats()) {
				notes.addAll(this.measures.getNotes(beat));
			}
		} else if (this.getNote() != null) {
			notes.add(this.getNote());
		}
		return notes;
	}

	/** @return index of the first selected measure */
	public int getFirstMeasure() {
		return (this.isSelection() ? Math.min(this.measure, this.anchorMeasure) : this.measure);
	}

	public int getLastMeasure() {
		return (this.isSelection() ? Math.max(this.measure, this.anchorMeasure) : this.measure);
	}

	// --------------------------------------------------------------- undo

	private Step createStep(boolean whole) {
		Step step = new Step();
		step.track = this.track;
		step.measure = this.measure;
		step.start = this.start;
		step.string = this.string;
		if (whole) {
			step.song = this.song.clone(this.factory);
		} else {
			step.content = this.getMeasure().clone(this.factory, this.getMeasure().getHeader());
		}
		return step;
	}

	private void addStep(List<Step> steps, Step step) {
		steps.add(step);
		int songs = 0;
		for (int i = steps.size() - 1; i >= 0; i --) {
			songs += (steps.get(i).song != null ? 1 : 0);
			if (songs > MAX_SONG_STEPS || steps.size() - i > MAX_STEPS) {
				steps.subList(0, i + 1).clear();
				return;
			}
		}
	}

	/** @param whole true if something else than the current measure may change */
	private void change(boolean whole, Change change) {
		whole |= !this.measures.isMeasureDurationValid(this.getMeasure());
		Step step = this.createStep(whole);
		boolean valid = this.isValid(whole);
		try {
			change.run();
			if (valid) {
				this.fix(whole);
			}
		} catch (RuntimeException e) {
			this.restore(step);
			throw e;
		}
		this.addStep(this.undo, step);
		this.redo.clear();
		this.changed(whole);
		this.moveTo(this.track, this.measure, this.start, this.string);
	}

	private List<TGMeasure> getChangedMeasures(boolean whole) {
		List<TGMeasure> list = new ArrayList<TGMeasure>();
		if (!whole) {
			list.add(this.getMeasure());
			return list;
		}
		for (int i = 0; i < this.song.countTracks(); i ++) {
			for (int j = 0; j < this.song.getTrack(i).countMeasures(); j ++) {
				list.add(this.song.getTrack(i).getMeasure(j));
			}
		}
		return list;
	}

	private boolean isValid(boolean whole) {
		for (TGMeasure measure : this.getChangedMeasures(whole)) {
			if (!this.measures.isMeasureDurationValid(measure)) {
				return false;
			}
		}
		return true;
	}

	/** some changes leave notes over other ones, or at the end of the measure: a song which was right has to stay right */
	private void fix(boolean whole) {
		for (TGMeasure measure : this.getChangedMeasures(whole)) {
			if (this.measures.isMeasureDurationValid(measure)) {
				continue;
			}
			this.measures.orderBeats(measure);
			for (int v = 0; v < TGBeat.MAX_VOICES; v ++) {
				TGVoice previous = null;
				for (TGBeat beat : new ArrayList<TGBeat>(measure.getBeats())) {
					TGVoice voice = beat.getVoice(v);
					if (voice.isEmpty()) {
						continue;
					}
					if (previous != null && previous.getBeat().getPreciseStart() + previous.getDuration().getPreciseTime() > beat.getPreciseStart()) {
						this.shorten(measure, previous, beat.getPreciseStart() - previous.getBeat().getPreciseStart());
					}
					previous = voice;
				}
			}
			this.measures.cutVoicesOutOfTime(measure);
			this.measures.autoCompleteSilences(measure);
		}
	}

	private void shorten(TGMeasure measure, TGVoice voice, long time) {
		TGDuration single = (time > 0 ? this.measures.findDuration(time, this.factory.newDuration()) : null);
		List<TGDuration> several = (time > 0 ? TGDuration.splitPreciseDuration(time, measure.getPreciseLength(), this.factory) : null);
		if (single != null) {
			voice.getDuration().copyFrom(single);
		} else if (several != null && !several.isEmpty()) {
			voice.getDuration().copyFrom(several.get(0));
		} else {
			this.measures.removeVoice(voice);
		}
	}

	private void changed(boolean whole) {
		this.revision ++;
		this.changedMeasure = (whole || this.changedMeasure == 0 || (this.changedMeasure > 0 && this.changedMeasure != this.measure + 1) ? 0 : this.measure + 1);
	}

	private void restore(Step step) {
		if (step.song != null) {
			this.song.copyFrom(this.factory, step.song);
		} else {
			this.tracks.copyMeasureFrom(this.song.getTrack(step.track - 1).getMeasure(step.measure), step.content);
		}
		this.anchorMeasure = -1;
		this.moveTo(step.track, step.measure, step.start, step.string);
	}

	private void goBack(List<Step> from, List<Step> to) {
		if (from.isEmpty()) {
			return;
		}
		Step step = from.remove(from.size() - 1);
		this.moveTo(step.track, step.measure, step.start, step.string);
		this.addStep(to, this.createStep(step.song != null));
		this.restore(step);
		this.changed(step.song != null);
	}

	// --------------------------------------------------------------- notes

	private void setFret(int fret) {
		TGTrack track = this.getTrack();
		if (!track.isPercussion() && fret > track.getMaxFret()) {
			this.message = "The last fret is " + track.getMaxFret();
			return;
		}
		TGNote old = this.getNote();
		boolean whole = this.isSelection();
		this.anchorMeasure = -1;
		this.change(whole, () -> {
			TGBeat beat = this.getBeat();
			TGVoice voice = beat.getVoice(this.voice);
			TGNote note = this.factory.newNote();
			note.setValue(fret);
			note.setVelocity(this.velocity);
			note.setString(this.string);
			if (old != null && old.getVoice().getIndex() == this.voice) {
				// effects are kept
				old.setValue(fret);
				old.setTiedNote(false);
			} else if (voice.isRestVoice() || voice.isEmpty()) {
				this.measures.addNote(beat, note, this.duration.clone(this.factory), this.voice);
			} else {
				this.measures.addNote(beat, note, this.voice);
			}
		});
	}

	/** second digit of a fret is typed a short time after the first one */
	private void typeDigit(int digit) {
		long time = System.currentTimeMillis();
		int fret = digit;
		TGNote note = this.getNote();
		if (time - this.digitTime < TWO_DIGITS_DELAY && note != null && note.getValue() == this.digitFret && this.digitFret > 0
			&& (this.getTrack().isPercussion() ? this.digitFret * 10 + digit < 128 : this.digitFret * 10 + digit <= this.getTrack().getMaxFret())) {
			fret = this.digitFret * 10 + digit;
		}
		this.setFret(fret);
		this.digitFret = fret;
		this.digitTime = time;
	}

	private void delete() {
		this.change(this.isSelection(), () -> {
			if (this.isSelection()) {
				for (TGBeat beat : this.getBeats()) {
					this.measures.cleanBeat(beat);
				}
				return;
			}
			TGBeat beat = this.getBeat();
			TGNote note = this.getNote();
			if (note != null) {
				this.measures.removeNote(note);
			} else if (beat.isTextBeat() && beat.isRestBeat()) {
				this.measures.removeText(beat);
			} else if (beat.getVoice(this.voice).isRestVoice() && !beat.getVoice(this.voice).isEmpty()) {
				this.measures.removeVoice(beat.getVoice(this.voice), true);
			}
			this.measures.autoCompleteSilences(this.getMeasure());
		});
	}

	private void insertRest() {
		this.change(false, () -> {
			TGBeat beat = this.getBeat();
			TGVoice voice = beat.getVoice(this.voice);
			if (this.manager.isFreeEditionMode(this.getMeasure())) {
				this.measures.insertRestBeatWithoutControl(beat, this.voice);
			} else if (voice.isEmpty()) {
				this.measures.addSilence(beat, this.duration.clone(this.factory), this.voice);
			} else {
				this.measures.moveVoicesPrecise(this.getMeasure(), beat.getPreciseStart(), voice.getDuration().getPreciseTime(), this.voice, voice.getDuration());
			}
		});
	}

	/** removes the beat, the next ones are moved */
	private void removeBeats() {
		this.change(this.isSelection(), () -> {
			List<TGBeat> beats = this.getBeats();
			for (int i = beats.size() - 1; i >= 0; i --) {
				TGBeat beat = beats.get(i);
				TGMeasure measure = beat.getMeasure();
				TGVoice voice = beat.getVoice(this.voice);
				if (measure != null && !voice.isEmpty()) {
					this.measures.removeVoice(voice, true);
					this.measures.autoCompleteSilences(measure);
				}
			}
			this.anchorMeasure = -1;
		});
	}

	private void changeDuration() {
		this.change(this.isSelection(), () -> {
			boolean refused = false;
			for (TGBeat beat : this.getBeats()) {
				if (beat.getMeasure() != null && !beat.getVoice(this.voice).isEmpty()) {
					this.measures.changeDuration(beat.getMeasure(), beat, this.duration.clone(this.factory), this.voice, true);
					refused |= !beat.getVoice(this.voice).getDuration().isEqual(this.duration);
				}
			}
			if (refused) {
				this.message = "This duration does not fit in the measure";
			}
		});
	}

	private void setDuration(int value, boolean dotted, boolean doubleDotted, int enters, int times) {
		TGDuration duration = this.factory.newDuration();
		duration.setValue(Math.max(TGDuration.WHOLE, Math.min(TGDuration.SIXTY_FOURTH, value)));
		duration.setDotted(dotted);
		duration.setDoubleDotted(doubleDotted);
		duration.getDivision().setEnters(enters);
		duration.getDivision().setTimes(times);
		this.duration = duration;
		this.changeDuration();
		this.duration = duration;	// also used for the next note when it does not fit here
	}

	private void setDuration(int value) {
		this.setDuration(value, this.duration.isDotted(), this.duration.isDoubleDotted(), this.duration.getDivision().getEnters(), this.duration.getDivision().getTimes());
	}

	private void changeTie() {
		TGNote note = this.getNote();
		boolean selection = this.isSelection();
		this.change(selection, () -> {
			if (selection) {
				for (TGNote selected : this.getNotes()) {
					this.measures.changeTieNote(selected);
				}
			} else if (note != null) {
				this.measures.changeTieNote(note);
			} else {
				TGNote previous = this.tracks.getPreviousNoteForTie(this.getBeat().getVoice(this.voice), this.string, null);
				if (previous == null) {
					this.message = "There is no note to tie on this string";
				} else {
					TGNote tied = this.factory.newNote();
					tied.setValue(previous.getValue());
					tied.setVelocity(this.velocity);
					tied.setString(this.string);
					tied.setTiedNote(true);
					this.measures.addNote(this.getBeat(), tied, this.duration.clone(this.factory), this.voice);
				}
			}
		});
		if (note != null && !selection && !note.isTiedNote() && this.getNote() != null && !this.getNote().isTiedNote() && this.tracks.getPreviousNoteForTie(note) == null) {
			this.message = "There is no note to tie on this string";
		}
	}

	// --------------------------------------------------------------- effects

	private static boolean hasEffect(TGNote note, String code) {
		TGNoteEffect effect = note.getEffect();
		switch (code) {
			case "dead": return effect.isDeadNote();
			case "ghost": return effect.isGhostNote();
			case "accent": return effect.isAccentuatedNote();
			case "heavy-accent": return effect.isHeavyAccentuatedNote();
			case "staccato": return effect.isStaccato();
			case "vibrato": return effect.isVibrato();
			case "slide": return effect.isSlide();
			case "hammer": return effect.isHammer();
			case "palm-mute": return effect.isPalmMute();
			case "let-ring": return effect.isLetRing();
			case "tapping": return effect.isTapping();
			case "slapping": return effect.isSlapping();
			case "popping": return effect.isPopping();
			case "fade-in": return effect.isFadeIn();
			default: return effect.hasArticulation(TGArticulation.fromCode(code));
		}
	}

	private static void setEffect(TGNote note, String code, boolean value) {
		TGNoteEffect effect = note.getEffect();
		switch (code) {
			case "dead": effect.setDeadNote(value); break;
			case "ghost": effect.setGhostNote(value); break;
			case "accent": effect.setAccentuatedNote(value); break;
			case "heavy-accent": effect.setHeavyAccentuatedNote(value); break;
			case "staccato": effect.setStaccato(value); break;
			case "vibrato": effect.setVibrato(value); break;
			case "slide": effect.setSlide(value); break;
			case "hammer": effect.setHammer(value); break;
			case "palm-mute": effect.setPalmMute(value); break;
			case "let-ring": effect.setLetRing(value); break;
			case "tapping": effect.setTapping(value); break;
			case "slapping": effect.setSlapping(value); break;
			case "popping": effect.setPopping(value); break;
			case "fade-in": effect.setFadeIn(value); break;
			default: effect.setArticulation(TGArticulation.fromCode(code), value); break;
		}
	}

	private void changeNotes(NoteChange change) {
		if (this.getNotes().isEmpty()) {
			this.message = "Select a note first";
			return;
		}
		this.change(this.isSelection(), () -> {
			for (TGNote note : this.getNotes()) {
				change.run(note);
			}
		});
	}

	private void toggleEffect(String code) {
		boolean known = (TGArticulation.fromCode(code) != null);
		for (String effect : EFFECTS) {
			known |= effect.equals(code);
		}
		if (!known) {
			throw new IllegalArgumentException("Unknown effect " + code);
		}
		boolean all = true;
		for (TGNote note : this.getNotes()) {
			all &= hasEffect(note, code);
		}
		boolean value = !all;
		this.changeNotes(note -> setEffect(note, code, value));
	}

	/** @param size in quarters of tone for bends, in half tones for the tremolo bar: 4 raises the sound of a whole tone or lowers it of two */
	private void setBend(String type, int size, boolean bar) {
		int[][] points;
		switch (type) {
			case "none": points = null; break;
			case "bend": points = new int[][] { { 0, 0 }, { 6, 1 }, { 12, 1 } }; break;
			case "bend-release": points = new int[][] { { 0, 0 }, { 3, 1 }, { 6, 1 }, { 9, 0 }, { 12, 0 } }; break;
			case "bend-release-bend": points = new int[][] { { 0, 0 }, { 2, 1 }, { 4, 1 }, { 6, 0 }, { 8, 0 }, { 10, 1 }, { 12, 1 } }; break;
			case "pre-bend": points = new int[][] { { 0, 1 }, { 12, 1 } }; break;
			case "pre-bend-release": points = new int[][] { { 0, 1 }, { 4, 1 }, { 8, 0 }, { 12, 0 } }; break;
			case "dip": points = new int[][] { { 0, 0 }, { 6, 1 }, { 12, 0 } }; break;
			default: throw new IllegalArgumentException("Unknown bend " + type);
		}
		this.changeNotes(note -> {
			if (bar) {
				TGEffectTremoloBar effect = this.factory.newEffectTremoloBar();
				for (int i = 0; points != null && i < points.length; i ++) {
					effect.addPoint(points[i][0], points[i][1] * size);
				}
				note.getEffect().setTremoloBar(points == null ? null : effect);
			} else {
				TGEffectBend effect = this.factory.newEffectBend();
				for (int i = 0; points != null && i < points.length; i ++) {
					effect.addPoint(points[i][0], points[i][1] * size);
				}
				note.getEffect().setBend(points == null ? null : effect);
			}
		});
	}

	private void setHarmonic(int type) {
		this.changeNotes(note -> {
			TGEffectHarmonic harmonic = null;
			if (type != 0) {
				harmonic = this.factory.newEffectHarmonic();
				harmonic.setType(type);
				if (type == TGEffectHarmonic.TYPE_NATURAL) {
					boolean found = false;
					for (int i = 0; i < TGEffectHarmonic.NATURAL_FREQUENCIES.length && !found; i ++) {
						if (note.getValue() % 12 == TGEffectHarmonic.NATURAL_FREQUENCIES[i][0] % 12) {
							harmonic.setData(i);
							found = true;
						}
					}
					if (!found) {
						this.message = "There is no natural harmonic on this fret";
						return;
					}
				}
			}
			note.getEffect().setHarmonic(harmonic);
		});
	}

	private void setGrace(int fret, int duration, int transition, boolean onBeat, boolean dead) {
		this.changeNotes(note -> {
			TGEffectGrace grace = null;
			if (fret >= 0) {
				grace = this.factory.newEffectGrace();
				grace.setFret(fret);
				grace.setDuration(duration);
				grace.setTransition(transition);
				grace.setOnBeat(onBeat);
				grace.setDead(dead);
				grace.setDynamic(note.getVelocity());
			}
			note.getEffect().setGrace(grace);
		});
	}

	private void setTrill(int fret, int duration) {
		this.changeNotes(note -> {
			TGEffectTrill trill = null;
			if (fret >= 0) {
				trill = this.factory.newEffectTrill();
				trill.setFret(fret);
				trill.getDuration().setValue(duration);
			}
			note.getEffect().setTrill(trill);
		});
	}

	private void setTremoloPicking(int duration) {
		this.changeNotes(note -> {
			TGEffectTremoloPicking picking = null;
			if (duration > 0) {
				picking = this.factory.newEffectTremoloPicking();
				picking.getDuration().setValue(duration);
			}
			note.getEffect().setTremoloPicking(picking);
		});
	}

	// --------------------------------------------------------------- beats

	private void toggleMark(String code) {
		TGBeatMark mark = TGBeatMark.fromCode(code);
		TGSpan span = TGSpan.fromCode(code);
		List<TGBeat> beats = this.getBeats();
		boolean all = true;
		for (TGBeat beat : beats) {
			all &= (mark != null ? beat.hasMark(mark) : beat.isInSpan(span));
		}
		boolean value = !all;
		this.change(this.isSelection(), () -> {
			boolean first = true;
			for (TGBeat beat : beats) {
				if (mark != null) {
					beat.setMark(mark, value);
				} else if (value) {
					beat.addSpan(span, first);
				} else {
					beat.removeSpan(span);
				}
				first = false;
			}
		});
	}

	/** @param frets of all strings from the highest one, -1 when it is not played */
	private void setChord(String name, int[] frets, boolean addNotes) {
		this.change(false, () -> {
			TGBeat beat = this.getBeat();
			TGTrack track = this.getTrack();
			int lowest = Integer.MAX_VALUE;
			int highest = 0;
			TGChord chord = this.factory.newChord(track.stringCount());
			for (int i = 0; i < track.stringCount(); i ++) {
				int fret = (i < frets.length ? frets[i] : -1);
				chord.addFretValue(i, fret);
				if (fret > 0) {
					lowest = Math.min(lowest, fret);
					highest = Math.max(highest, fret);
				}
			}
			chord.setName(name);
			chord.setFirstFret(highest > 5 ? lowest : 1);
			if (addNotes && chord.countNotes() > 0) {
				TGVoice voice = beat.getVoice(this.voice);
				boolean rest = voice.isRestVoice() || voice.isEmpty();
				voice.clearNotes();
				for (int i = 0; i < track.stringCount(); i ++) {
					if (chord.getFretValue(i) >= 0) {
						TGNote note = this.factory.newNote();
						note.setValue(chord.getFretValue(i));
						note.setVelocity(this.velocity);
						note.setString(i + 1);
						if (rest) {
							this.measures.addNote(beat, note, this.duration.clone(this.factory), this.voice);
							rest = false;
						} else {
							this.measures.addNote(beat, note, this.voice);
						}
					}
				}
			}
			if (name.isEmpty() && chord.countNotes() == 0) {
				beat.removeChord();
			} else {
				this.measures.addChord(beat, chord);
			}
		});
	}

	private void setText(String value) {
		this.change(false, () -> {
			if (value.isEmpty()) {
				this.getBeat().removeText();
			} else {
				TGText text = this.factory.newText();
				text.setValue(value);
				this.measures.addText(this.getBeat(), text);
			}
		});
	}

	private void moveNote(boolean up, boolean sameSound) {
		if (this.isSelection() && !sameSound) {
			this.transpose(up ? 1 : -1, false);
			return;
		}
		TGNote note = this.getNote();
		if (note == null) {
			this.message = "Select a note first";
			return;
		}
		long tick = this.getBeat().getStart();
		int string = this.string;
		int[] result = { string };
		this.change(false, () -> {
			if (sameSound) {
				result[0] = (up ? this.measures.shiftNoteUp(this.getMeasure(), tick, string) : this.measures.shiftNoteDown(this.getMeasure(), tick, string));
			} else if (up) {
				this.measures.moveSemitoneUp(this.getMeasure(), tick, string);
			} else {
				this.measures.moveSemitoneDown(this.getMeasure(), tick, string);
			}
		});
		if (result[0] > 0) {
			this.string = result[0];
		}
	}

	private void transpose(int semitones, boolean wholeTrack) {
		TGTrack track = this.getTrack();
		if (track.isPercussion()) {
			this.message = "Percussion can not be transposed";
			return;
		}
		this.change(true, () -> {
			if (wholeTrack) {
				this.tracks.transposeNotes(track, semitones, true, true, -1);
			} else {
				List<TGString> strings = this.measures.getSortedStringsByValue(track, semitones > 0 ? 1 : -1);
				for (TGBeat beat : this.getBeats()) {
					this.measures.transposeNotes(beat, strings, semitones, true, true, -1, track.getMaxFret());
				}
			}
		});
	}

	private void copy() {
		this.clipboard = new TGStoredBeatList(this.getBeats(), this.getTrack().getStrings(), this.getTrack().isPercussion(), this.factory);
	}

	private void paste() {
		TGTrack track = this.getTrack();
		if (this.clipboard == null) {
			this.message = "Nothing was copied";
			return;
		}
		if (this.clipboard.isPercussionTrack() != track.isPercussion()) {
			this.message = "Drums and other instruments can not be copied to each other";
			return;
		}
		if (this.isSelection()) {
			this.moveTo(this.track, this.getFirstMeasure(), Math.min(this.start, this.anchorStart), this.string);
			this.anchorMeasure = -1;
		}
		long[] end = new long[1];
		this.change(true, () -> {
			TGStoredBeatList copy = this.clipboard.clone(this.factory);
			this.tracks.allocateNotesToStrings(copy.getStringValues(), copy.getBeats(), track.getStrings(), track.getMaxFret());
			for (TGBeat beat : copy.getBeats()) {
				end[0] = Math.max(end[0], this.start + beat.getPreciseStart() + this.measures.getMaximumDuration(beat).getPreciseTime());
			}
			TGMeasureHeader last = this.manager.getLastMeasureHeader(this.song);
			while (end[0] > last.getPreciseStart() + last.getPreciseLength()) {
				last = this.manager.addNewMeasureBeforeEnd(this.song);
				this.manager.autoCompleteSilences(this.song, last);
			}
			this.tracks.replaceBeats(track, copy.getBeats(), this.start);
		});
		// next paste goes after this one
		for (int i = 0; i < this.song.countMeasureHeaders(); i ++) {
			TGMeasureHeader header = this.song.getMeasureHeader(i);
			if (header.getPreciseStart() <= end[0] && header.getPreciseStart() + header.getPreciseLength() > end[0]) {
				this.moveTo(this.track, i, end[0], this.string);
			}
		}
	}

	// --------------------------------------------------------------- measures

	private void addMeasures(int position, int count) {
		this.change(true, () -> {
			for (int i = 0; i < count; i ++) {
				this.manager.addNewMeasure(this.song, position + 1);
				this.manager.autoCompleteSilences(this.song, this.song.getMeasureHeader(position));
			}
			this.manager.updatePreciseStart(this.song);
		});
		this.moveToStart(position);
	}

	private void removeMeasures() {
		int first = this.getFirstMeasure();
		int last = this.getLastMeasure();
		if (last - first + 1 >= this.song.countMeasureHeaders()) {
			this.message = "A song has at least one measure";
			return;
		}
		this.anchorMeasure = -1;
		this.change(true, () -> {
			for (int i = last; i >= first; i --) {
				this.manager.removeMeasure(this.song, i + 1);
			}
			this.manager.updatePreciseStart(this.song);
			this.moveToStart(first);
		});
	}

	private void setTimeSignature(int numerator, int denominator, boolean toEnd) {
		this.change(true, () -> {
			TGTimeSignature signature = this.factory.newTimeSignature();
			signature.setNumerator(numerator);
			signature.getDenominator().setValue(denominator);
			int count = (toEnd ? this.song.countMeasureHeaders() - this.measure : 1);
			this.manager.changeTimeSignatureOfMeasures(this.song, this.song.getMeasureHeader(this.measure), signature, count);
		});
	}

	private void setTempo(double value, int base, boolean dotted, boolean toEnd) {
		this.change(true, () -> {
			TGTempo tempo = this.factory.newTempo();
			tempo.setValueBase(value, base, dotted);
			this.manager.changeTempos(this.song, this.song.getMeasureHeader(this.measure), tempo, toEnd);
		});
	}

	private void setMarker(String title) {
		this.change(true, () -> {
			if (title.isEmpty()) {
				this.manager.removeMarker(this.song, this.measure + 1);
			} else {
				this.manager.updateMarker(this.song, this.measure + 1, title, TGColor.RED);
			}
		});
	}

	// --------------------------------------------------------------- tracks

	private void addTrack(int program, boolean percussion, String name) {
		this.anchorMeasure = -1;
		this.change(true, () -> {
			this.manager.addTrack(this.song, program, percussion, name);
			this.manager.autoCompleteSilences(this.song);
			this.moveTo(this.song.countTracks(), this.measure, this.start, 1);
		});
	}

	/** changes which are not in the undo list: they do not change what is written */
	private void setMixer(String name, int track, int value) {
		TGTrack changed = this.song.getTrack(track - 1);
		TGChannel channel = this.manager.getChannel(this.song, changed.getChannelId());
		switch (name) {
			case "mute": this.tracks.changeMute(changed, value != 0); break;
			case "solo": this.tracks.changeSolo(changed, value != 0); break;
			case "volume": channel.setVolume((short) Math.max(0, Math.min(127, value))); break;
			default: channel.setBalance((short) Math.max(0, Math.min(127, value))); break;
		}
		this.revision ++;
	}

	/** also not in the undo list. @param settings empty to remove the effects. Tracks with the same channel have the same effects */
	private void setEffects(int track, String settings) {
		TGChannel channel = this.manager.getChannel(this.song, this.song.getTrack(track - 1).getChannelId());
		TGEffectSettings.set(this.factory, channel, settings.isEmpty() ? null : TGEffectSettings.parse(settings));
		this.revision ++;
	}

	/** @param tuning sounds of strings from the highest one */
	private void setTrack(int number, String name, int program, int[] tuning, int capo, boolean keepFrets) {
		this.anchorMeasure = -1;
		this.change(true, () -> {
			TGTrack track = this.song.getTrack(number - 1);
			TGChannel channel = this.manager.getChannel(this.song, track.getChannelId());
			track.setName(name);
			// other tracks with the same channel keep their instrument
			boolean shared = false;
			for (int i = 0; i < this.song.countTracks(); i ++) {
				shared |= (i != number - 1 && this.song.getTrack(i).getChannelId() == track.getChannelId());
			}
			if (channel == null || (shared && program != channel.getProgram())) {
				TGChannel copy = this.manager.addChannel(this.song);
				if (channel != null) {
					int id = copy.getChannelId();
					copy.copyFrom(this.factory, channel);
					copy.setChannelId(id);
				}
				channel = copy;
				track.setChannelId(channel.getChannelId());
			}
			if (!track.isPercussion()) {
				channel.setProgram((short) program);
				track.setCapo(capo);
				if (tuning.length > 0) {
					this.setTuning(track, tuning, keepFrets);
				}
			}
			channel.setName(name.isEmpty() ? channel.getName() : name);
		});
	}

	private void setTuning(TGTrack track, int[] tuning, boolean keepFrets) {
		List<Integer> old = new ArrayList<Integer>();
		boolean same = (track.stringCount() == tuning.length);
		for (int i = 0; i < track.stringCount(); i ++) {
			old.add(track.getStrings().get(i).getValue());
			same = same && tuning[i] == old.get(i);
		}
		if (same) {
			return;
		}
		List<TGString> strings = new ArrayList<TGString>();
		for (int i = 0; i < tuning.length; i ++) {
			strings.add(TGSongManager.newString(this.factory, i + 1, tuning[i]));
		}
		track.setStrings(strings);
		if (keepFrets) {
			this.tracks.removeNotesAfterString(track, tuning.length);
		} else {
			this.tracks.allocateNotesToStrings(old, track, strings);
		}
	}

	private void removeTrack(int number) {
		if (this.song.countTracks() <= 1) {
			this.message = "A song has at least one track";
			return;
		}
		this.anchorMeasure = -1;
		this.change(true, () -> {
			TGTrack track = this.song.getTrack(number - 1);
			int channel = track.getChannelId();
			this.manager.removeTrack(this.song, track);
			if (!this.manager.isAnyTrackConnectedToChannel(this.song, channel)) {
				this.manager.removeChannel(this.song, this.manager.getChannel(this.song, channel));
			}
			this.moveTo(this.track >= number ? this.track - 1 : this.track, this.measure, this.start, this.string);
		});
	}

	// --------------------------------------------------------------- commands of the page

	private static int number(String value) {
		return Integer.parseInt(value.trim());
	}

	private static int[] numbers(String list) {
		if (list.trim().isEmpty()) {
			return new int[0];
		}
		String[] values = list.split(",");
		int[] numbers = new int[values.length];
		for (int i = 0; i < values.length; i ++) {
			numbers[i] = number(values[i]);
		}
		return numbers;
	}

	/** @return message for the user, empty if there is nothing to say */
	public String run(String command, String... args) {
		this.message = "";
		this.changedMeasure = -1;
		if (!command.equals("digit")) {
			this.digitTime = 0;
		}
		TGMeasureHeader header = this.song.getMeasureHeader(this.measure);
		boolean yes = (args.length > 0 && args[args.length - 1].equals("true"));
		switch (command) {
			// caret: last argument is true to select
			case "left": this.select(yes); this.moveLeft(); break;
			case "right": this.select(yes); this.moveRight(); break;
			case "up": this.moveTo(this.track, this.measure, this.start, this.string > 1 ? this.string - 1 : this.getTrack().stringCount()); break;
			case "down": this.moveTo(this.track, this.measure, this.start, this.string < this.getTrack().stringCount() ? this.string + 1 : 1); break;
			case "measure-start": this.select(yes); this.moveToStart(this.measure); break;
			case "measure-end": this.select(yes); this.moveTo(this.track, this.measure, Long.MAX_VALUE, this.string); break;
			case "previous-measure": this.select(yes); this.moveToStart(this.measure - 1); break;
			case "next-measure": this.select(yes); this.moveToStart(this.measure + 1); break;
			case "song-start": this.select(yes); this.moveToStart(0); break;
			case "song-end": this.select(yes); this.moveTo(this.track, this.song.countMeasureHeaders() - 1, Long.MAX_VALUE, this.string); break;
			case "go-to": this.anchorMeasure = -1; this.moveToStart(number(args[0]) - 1); break;
			case "track": this.anchorMeasure = -1; this.moveTo(number(args[0]), this.measure, this.start, this.string); break;
			case "voice": this.voice = Math.max(0, Math.min(TGBeat.MAX_VOICES - 1, number(args[0]))); break;
			case "select-measure": this.moveToStart(this.measure); this.anchorMeasure = -1; this.select(true); this.moveTo(this.track, this.measure, Long.MAX_VALUE, this.string); break;
			case "select-all": this.moveToStart(0); this.anchorMeasure = -1; this.select(true); this.moveTo(this.track, this.song.countMeasureHeaders() - 1, Long.MAX_VALUE, this.string); break;
			case "select-none": this.anchorMeasure = -1; break;

			case "undo": this.goBack(this.undo, this.redo); break;
			case "redo": this.goBack(this.redo, this.undo); break;
			case "copy": this.copy(); break;
			case "cut": this.copy(); this.delete(); break;
			case "paste": this.paste(); break;

			case "digit": this.typeDigit(number(args[0])); break;
			case "fret": this.setFret(number(args[0])); break;
			case "delete": this.delete(); break;
			case "rest": this.insertRest(); break;
			case "remove-beat": this.removeBeats(); break;
			case "duration": this.setDuration(number(args[0])); break;
			case "shorter": this.setDuration(this.duration.getValue() * 2); break;
			case "longer": this.setDuration(this.duration.getValue() / 2); break;
			case "dot": this.setDuration(this.duration.getValue(), !this.duration.isDotted(), false, this.duration.getDivision().getEnters(), this.duration.getDivision().getTimes()); break;
			case "double-dot": this.setDuration(this.duration.getValue(), false, !this.duration.isDoubleDotted(), this.duration.getDivision().getEnters(), this.duration.getDivision().getTimes()); break;
			case "tuplet":
				boolean same = (this.duration.getDivision().getEnters() == number(args[0]));
				this.setDuration(this.duration.getValue(), this.duration.isDotted(), this.duration.isDoubleDotted(), same ? 1 : number(args[0]), same ? 1 : number(args[1]));
				break;
			case "tie": this.changeTie(); break;
			case "velocity":
				this.velocity = number(args[0]);
				if (!this.getNotes().isEmpty()) {
					this.changeNotes(note -> note.setVelocity(this.velocity));
				}
				break;
			case "semitone-up": this.moveNote(true, false); break;
			case "semitone-down": this.moveNote(false, false); break;
			case "string-up": this.moveNote(true, true); break;
			case "string-down": this.moveNote(false, true); break;
			case "transpose": this.transpose(number(args[0]), yes); break;

			case "effect": this.toggleEffect(args[0]); break;
			case "bend": this.setBend(args[0], number(args[1]), false); break;
			case "tremolo-bar": this.setBend(args[0], number(args[1]), true); break;
			case "harmonic": this.setHarmonic(number(args[0])); break;
			case "grace": this.setGrace(number(args[0]), number(args[1]), number(args[2]), args[3].equals("true"), args[4].equals("true")); break;
			case "trill": this.setTrill(number(args[0]), number(args[1])); break;
			case "tremolo-picking": this.setTremoloPicking(number(args[0])); break;
			case "mark": this.toggleMark(args[0]); break;
			case "stroke":
				int direction = number(args[0]);
				this.change(this.isSelection(), () -> {
					for (TGBeat beat : this.getBeats()) {
						beat.getStroke().setDirection(beat.getStroke().getDirection() == direction ? 0 : direction);
						beat.getStroke().setValue(TGDuration.SIXTEENTH);
					}
				});
				break;
			case "pick":
				int pick = number(args[0]);
				this.change(this.isSelection(), () -> {
					for (TGBeat beat : this.getBeats()) {
						beat.getPickStroke().setDirection(beat.getPickStroke().getDirection() == pick ? 0 : pick);
					}
				});
				break;
			case "chord": this.setChord(args[0].trim(), numbers(args[1]), args[2].equals("true")); break;
			case "text": this.setText(args[0].trim()); break;

			case "add-measures": this.addMeasures(args[0].equals("before") ? this.measure : args[0].equals("after") ? this.measure + 1 : this.song.countMeasureHeaders(), number(args[1])); break;
			case "remove-measures": this.removeMeasures(); break;
			case "time-signature": this.setTimeSignature(number(args[0]), number(args[1]), args[2].equals("true")); break;
			case "tempo": this.setTempo(Double.parseDouble(args[0]), number(args[1]), args[2].equals("true"), args[3].equals("true")); break;
			case "key": this.change(true, () -> this.tracks.changeKeySignature(this.getTrack(), this.getMeasure(), number(args[0]), args[1].equals("true"))); break;
			case "clef": this.change(true, () -> this.tracks.changeClef(this.getTrack(), this.getMeasure(), number(args[0]), args[1].equals("true"))); break;
			case "triplet-feel": this.change(true, () -> this.manager.changeTripletFeel(this.song, header, number(args[0]), args[1].equals("true"))); break;
			case "repeat-open": this.change(true, () -> header.setRepeatOpen(!header.isRepeatOpen())); break;
			case "repeat-close": this.change(true, () -> header.setRepeatClose(number(args[0]))); break;
			case "repeat-ending": this.change(true, () -> header.setRepeatAlternative(number(args[0]))); break;
			case "direction":
				TGDirection sign = TGDirection.fromCode(args[0]);
				this.change(true, () -> header.setDirection(sign, !header.hasDirection(sign)));
				break;
			case "marker": this.setMarker(args[0].trim()); break;
			case "line-break": this.change(true, header::toggleLineBreak); break;

			case "add-track": this.addTrack(number(args[0]), args[1].equals("true"), args[2]); break;
			case "remove-track": this.removeTrack(number(args[0])); break;
			case "clone-track":
				this.change(true, () -> {
					this.manager.cloneTrack(this.song, this.song.getTrack(number(args[0]) - 1));
					this.moveTo(this.song.countTracks(), this.measure, this.start, this.string);
				});
				break;
			case "move-track":
				int moved = number(args[0]);
				boolean up = args[1].equals("up");
				this.change(true, () -> {
					if (up ? this.manager.moveTrackUp(this.song, this.song.getTrack(moved - 1)) : this.manager.moveTrackDown(this.song, this.song.getTrack(moved - 1))) {
						this.moveTo(up ? moved - 1 : moved + 1, this.measure, this.start, this.string);
					}
				});
				break;
			case "set-track": this.setTrack(number(args[0]), args[1].trim(), number(args[2]), numbers(args[3]), number(args[4]), args[5].equals("true")); break;
			case "lyrics":
				this.change(true, () -> {
					this.song.getTrack(number(args[0]) - 1).getLyrics().setLyrics(args[1]);
					this.song.getTrack(number(args[0]) - 1).getLyrics().setFrom(number(args[2]));
				});
				break;
			case "mute": case "solo": case "volume": case "pan": this.setMixer(command, number(args[0]), number(args[1])); break;
			case "effects": this.setEffects(number(args[0]), args[1]); break;
			case "song": this.change(true, () -> this.manager.setProperties(this.song, args[0], args[1], args[2], args[3], args[4], args[5], args[6], args[7], args[8])); break;
			default: throw new IllegalArgumentException("Unknown command " + command);
		}
		return this.message;
	}

	// --------------------------------------------------------------- state for the page

	/** what buttons of the page show */
	public String getState() {
		TGBeat beat = this.getBeat();
		TGMeasure measure = this.getMeasure();
		TGMeasureHeader header = measure.getHeader();
		Json json = new Json().object(null);
		json.add("message", this.message).add("revision", this.revision).add("undo", !this.undo.isEmpty()).add("redo", !this.redo.isEmpty());
		json.add("track", this.track).add("measure", this.measure + 1).add("measures", this.song.countMeasureHeaders()).add("string", this.string).add("voice", this.voice);
		json.add("position", (beat.getStart() - measure.getStart()) / (double) TGDuration.QUARTER_TIME).add("selection", this.isSelection()).add("beats", this.getBeats().size());
		json.add("percussion", this.getTrack().isPercussion()).add("valid", this.measures.isMeasureDurationValid(measure));
		json.object("duration").add("value", this.duration.getValue()).add("dotted", this.duration.isDotted()).add("doubleDotted", this.duration.isDoubleDotted())
			.add("tuplet", this.duration.getDivision().getEnters()).end();
		TGNote note = this.getNote();
		json.add("velocity", note != null ? note.getVelocity() : this.velocity);
		if (note != null) {
			TGNoteEffect effect = note.getEffect();
			json.object("note").add("fret", note.getValue()).add("tied", note.isTiedNote()).add("bend", effect.isBend()).add("tremoloBar", effect.isTremoloBar())
				.add("harmonic", effect.isHarmonic() ? effect.getHarmonic().getType() : 0).add("trill", effect.isTrill()).add("grace", effect.isGrace())
				.add("tremoloPicking", effect.isTremoloPicking());
			json.list("effects");
			for (String code : EFFECTS) {
				if (hasEffect(note, code)) {
					json.add(null, code);
				}
			}
			for (TGArticulation articulation : effect.getArticulations()) {
				json.add(null, articulation.getCode());
			}
			json.end().end();
		}
		json.object("beat").add("rest", beat.getVoice(this.voice).isRestVoice()).add("text", beat.isTextBeat() ? beat.getText().getValue() : "")
			.add("chord", beat.isChordBeat() ? beat.getChord().getName() : "").add("stroke", beat.getStroke().getDirection()).add("pick", beat.getPickStroke().getDirection());
		json.list("frets");
		for (int i = 0; beat.isChordBeat() && i < beat.getChord().countStrings(); i ++) {
			json.add(null, beat.getChord().getFretValue(i));
		}
		json.end().list("marks");
		for (TGBeatMark mark : beat.getMarks()) {
			json.add(null, mark.getCode());
		}
		for (TGSpan span : beat.getSpans()) {
			json.add(null, span.getCode());
		}
		json.end().end();
		json.object("header").add("numerator", header.getTimeSignature().getNumerator()).add("denominator", header.getTimeSignature().getDenominator().getValue())
			.add("tempo", header.getTempo().getPreciseRawValue()).add("tempoBase", header.getTempo().getBase()).add("tempoDotted", header.getTempo().isDotted())
			.add("key", measure.getKeySignature()).add("clef", measure.getClef()).add("tripletFeel", header.getTripletFeel()).add("repeatOpen", header.isRepeatOpen())
			.add("repeatClose", header.getRepeatClose()).add("ending", header.getRepeatAlternative()).add("marker", header.hasMarker() ? header.getMarker().getTitle() : "")
			.add("lineBreak", header.isLineBreak());
		json.list("directions");
		for (TGDirection direction : header.getDirections()) {
			json.add(null, direction.getCode());
		}
		return json.end().end().end().toString();
	}

	/** what the page shows about the song and its tracks */
	public String getInfo() {
		Json json = new Json().object(null);
		json.add("name", this.song.getName()).add("artist", this.song.getArtist()).add("album", this.song.getAlbum()).add("author", this.song.getAuthor())
			.add("date", this.song.getDate()).add("copyright", this.song.getCopyright()).add("writer", this.song.getWriter())
			.add("transcriber", this.song.getTranscriber()).add("comments", this.song.getComments()).add("measures", this.song.countMeasureHeaders())
			.add("audio", this.song.getAudioTrack() != null);
		json.list("tracks");
		for (int i = 0; i < this.song.countTracks(); i ++) {
			TGTrack track = this.song.getTrack(i);
			TGChannel channel = this.manager.getChannel(this.song, track.getChannelId());
			TGColor color = track.getColor();
			json.object(null).add("number", track.getNumber()).add("name", track.getName()).add("mute", track.isMute()).add("solo", track.isSolo())
				.add("percussion", track.isPercussion()).add("program", channel == null ? 0 : channel.getProgram()).add("volume", channel == null ? 127 : channel.getVolume())
				.add("pan", channel == null ? 64 : channel.getBalance()).add("reverb", channel == null ? 0 : channel.getReverb()).add("capo", track.getCapo())
				.add("maxFret", track.getMaxFret()).add("color", "rgb(" + color.getR() + "," + color.getG() + "," + color.getB() + ")")
				.add("lyrics", track.getLyrics().getLyrics()).add("lyricsFrom", track.getLyrics().getFrom())
				.add("effects", channel == null || TGEffectSettings.getText(channel) == null ? "" : TGEffectSettings.getText(channel));
			json.list("tuning");
			for (TGString string : track.getStrings()) {
				json.add(null, string.getValue());
			}
			json.end().end();
		}
		json.end().list("markers");
		for (int i = 0; i < this.song.countMeasureHeaders(); i ++) {
			if (this.song.getMeasureHeader(i).hasMarker()) {
				json.object(null).add("measure", i + 1).add("title", this.song.getMeasureHeader(i).getMarker().getTitle()).end();
			}
		}
		return json.end().end().toString();
	}
}
