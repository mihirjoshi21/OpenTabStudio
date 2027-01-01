// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.player.base;

import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.helpers.TGAutomationCurve;
import java.util.TreeSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGStroke;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectBend.BendPoint;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.song.models.effects.TGEffectTremoloBar;
import app.tuxguitar.song.models.effects.TGEffectTremoloBar.TremoloBarPoint;

public class MidiSequenceParser {

	public static final int NO_CONTROL_CHANGE_PROGRAM_CHANGE = 0;	// all flags inhibited
	public static final int ADD_DEFAULT_CONTROLS = 0x01;
	public static final int ADD_MIXER_MESSAGES = 0x02;
	public static final int ADD_BANK_SELECT = 0x04;
	public static final int ADD_METRONOME = 0x08;
	public static final int ADD_FIRST_TICK_MOVE = 0x10;
	public static final int ADD_GUITAR_NOISES = 0x20;	// needs the sound font of the application: not for MIDI files
	public static final int DEFAULT_PLAY_FLAGS = (ADD_METRONOME | ADD_GUITAR_NOISES);
	public static final int DEFAULT_EXPORT_FLAGS = (ADD_FIRST_TICK_MOVE | ADD_DEFAULT_CONTROLS | ADD_MIXER_MESSAGES);

	private static final long AUTOMATION_STEP = TGDuration.QUARTER_TIME / 8;	// for gradual changes
	private static final int DEFAULT_METRONOME_KEY = 37;
	private static final int DEFAULT_DURATION_PM = 60;
	private static final int DEFAULT_DURATION_DEAD = 30;
	private static final int DEFAULT_BEND = 64;
	private static final int HAIRPIN_DEFAULT_STEPS = 2;		// nb of dynamics (e.g. from p to mf) when crescendo has no target
	private static final long PEDAL_DELAY = 10;		// ticks: release notes of previous beat before pressing pedal
	private static final long ORNAMENT_DURATION = TGDuration.QUARTER_TIME / 8;
	private static final float DEFAULT_BEND_SEMI_TONE = 2.75f;
	private static final int MAX_BEND_SEMITONES = 11;
	private static final int GRACE_BEND_STEPS = 6;
	private static final float VIBRATO_DEPTH = 0.5f;
	private static final float WIDE_VIBRATO_DEPTH = 1.5f;
	private static final int SLIDE_IN_OUT_FRETS = 3;
	private static final long SLIDE_IN_OUT_DURATION = TGDuration.QUARTER_TIME / 4;
	private static final int TENUTO_VELOCITY = TGVelocities.VELOCITY_INCREMENT / 2;
	private static final int TAPPING_VELOCITY = 20;		// string is not picked
	private static final int NOISE_VELOCITY = 20;
	private static final int TAP_NOISE_VELOCITY = 35;
	private static final int[] RASGUEADO_VELOCITIES = {-26, -18, -10};	// strokes of the first fingers, before the main one
	private static final long RASGUEADO_STROKE = TGDuration.QUARTER_TIME / 8;
	private static final int WAH_RESONANCE = 110;
	private static final int WAH_LOW = 25;	// about 500 Hz
	private static final int WAH_HIGH = 41;	// about 1900 Hz
	private static final long WAH_MOVE = TGDuration.QUARTER_TIME / 4;

	private TGSong song;
	private TGSongManager songManager;
	private int flags;
	private int infoTrack;
	private int metronomeTrack;
	private int metronomeChannelId;
	private int firstTickMove;
	private int tempoPercent;
	private int transpose;
	private int sHeader;
	private int eHeader;
	private long rangeStart;	// first tick to play in the first measure, negative if not used
	private long rangeEnd;		// first tick not to play in the last measure, negative if not used
	private int metronomeVelocity;
	private boolean countIn;
	private long countInLength;
	private TGAutomationCurve tempoCurve;
	private final Map<TGNote, MidiMeasureHelper> legatoTargets = new IdentityHashMap<TGNote, MidiMeasureHelper>();	// not played again
	private MidiAudioSync audioSync;
	private final List<long[]> playedMeasures = new ArrayList<long[]>();
	private TreeMap<Long, TGTempo> tempoMap;	// ordered map of ticks where tempo changes
	private TreeMap<Long, Long> timestampMap;	// ordered map of timestamps (in ms) where tempo changes

	public MidiSequenceParser(TGSong song, TGSongManager songManager, int flags) {
		this.song = song;
		this.songManager = songManager;
		this.flags = flags;
		this.tempoPercent = 100;
		this.transpose = 0;
		this.sHeader = -1;
		this.eHeader = -1;
		this.rangeStart = -1;
		this.rangeEnd = -1;
		this.metronomeVelocity = TGVelocities.DEFAULT;
		this.firstTickMove = (int) ((flags & ADD_FIRST_TICK_MOVE) != 0 ? -TGDuration.QUARTER_TIME : 0);
		this.tempoMap = new TreeMap<Long, TGTempo>();
		this.timestampMap = new TreeMap<Long, Long>();
	}

	/** tempo of the audio track is used instead of the one of the song */
	public void setAudioSync(MidiAudioSync audioSync) {
		this.audioSync = audioSync;
	}

	/** index and first tick of each measure, in the order they are played. Available after parse */
	public List<long[]> getPlayedMeasures() {
		return this.playedMeasures;
	}

	public int getInfoTrack(){
		return this.infoTrack;
	}

	public int getMetronomeTrack(){
		return this.metronomeTrack;
	}

	public TreeMap<Long, TGTempo> getTempoMap() {
		return this.tempoMap;
	}

	public TreeMap<Long, Long> getTimestampMap() {
		return this.timestampMap;
	}

	/** @return tick of the sequence, from a tick of the song (moved by repeats) */
	public long getTick(long tick){
		return (tick + this.firstTickMove + this.countInLength);
	}

	public void setSHeader(int header) {
		this.sHeader = header;
	}

	public void setEHeader(int header) {
		this.eHeader = header;
	}

	/** restrict range defined by first and last headers. Unit: ticks of the song (repeats are not considered) */
	public void setRange(long start, long end) {
		this.rangeStart = start;
		this.rangeEnd = end;
	}

	public void setMetronomeVelocity(int metronomeVelocity) {
		this.metronomeVelocity = metronomeVelocity;
	}

	/** play a measure of metronome before the song. Everything is delayed: this is for exports only */
	public void setCountIn(boolean countIn) {
		this.countIn = countIn;
	}

	private boolean isInRange(TGMeasureHeader header, long tick) {
		if (this.rangeStart >= 0 && header.getNumber() == this.sHeader && tick < this.rangeStart) {
			return false;
		}
		return !(this.rangeEnd >= 0 && header.getNumber() == this.eHeader && tick >= this.rangeEnd);
	}

	public void setMetronomeChannelId(int metronomeChannelId) {
		this.metronomeChannelId = metronomeChannelId;
	}

	public void setTempoPercent(int tempoPercent) {
		this.tempoPercent = tempoPercent;
	}

	public void setTranspose(int transpose) {
		this.transpose = transpose;
	}

	public void parse(MidiSequenceHandler sequence) {
		this.legatoTargets.clear();
		this.infoTrack = 0;
		this.tempoCurve = TGAutomationCurve.forTempo(this.song);
		this.metronomeTrack = (sequence.getTracks() - 1);

		MidiSequenceHelper helper = new MidiSequenceHelper(sequence);
		MidiRepeatController controller = new MidiRepeatController(this.song, this.sHeader, this.eHeader);
		while(!controller.finished()){
			int index = controller.getIndex();
			long move = controller.getRepeatMove();
			controller.process();
			if( controller.shouldPlay()){
				helper.addMeasureHelper(new MidiMeasureHelper(index, move));
				this.playedMeasures.add(new long[] {index, this.song.getMeasureHeader(index).getStart() + move});
			}
		}

		this.countInLength = 0;
		if (this.countIn && !helper.getMeasureHelpers().isEmpty()) {
			this.addCountIn(helper, this.song.getMeasureHeader(helper.getMeasureHelper(0).getIndex()));
		}
		this.addDefaultMessages(helper, this.song);

		boolean existsSoloTrack = false;
		for (int i = 0; i < this.song.countTracks(); i++) {
			existsSoloTrack |= this.song.getTrack(i).isSolo();
		}
		for (int i = 0; i < this.song.countTracks(); i++) {
			TGTrack track = this.song.getTrack(i);
			addTrack(helper, track, !track.isMute() && (!existsSoloTrack || track.isSolo()));
		}
		if (this.rangeEnd >= 0 && !this.playedMeasures.isEmpty() && this.song.countTracks() > 0) {
			// selected area may end with a rest
			long[] last = this.playedMeasures.get(this.playedMeasures.size() - 1);
			long move = last[1] - this.song.getMeasureHeader((int) last[0]).getStart();
			sequence.addControlChange(getTick(this.rangeEnd + move), getInfoTrack(), this.song.getTrack(0).getChannelId(), MidiControllers.EXPRESSION, 127);
		}
		sequence.notifyFinish();
	}

	private void addCountIn(MidiSequenceHelper sh, TGMeasureHeader header) {
		long start = header.getStart();
		long length = header.getTimeSignature().getDenominator().getTime();
		int usq = (int) (header.getTempo().getInUSQ() * 100.00 / this.tempoPercent);
		sh.getSequence().addTempoInUSQ(getTick(start), getInfoTrack(), usq);
		if (this.metronomeChannelId >= 0) {
			for (int i = 0; i < header.getTimeSignature().getNumerator(); i++) {
				addNote(sh, getMetronomeTrack(), DEFAULT_METRONOME_KEY, start + i * length, length, this.metronomeVelocity, this.metronomeChannelId, -1, false);
			}
		}
		this.countInLength = header.getLength();
	}

	private void addDefaultMessages(MidiSequenceHelper sh, TGSong tgSong) {
		if( (this.flags & ADD_DEFAULT_CONTROLS) != 0) {
			Iterator<TGChannel> it = tgSong.getChannels();
			while ( it.hasNext() ){
				int channelId = it.next().getChannelId();
				sh.getSequence().addControlChange(getTick(TGDuration.QUARTER_TIME), getInfoTrack(), channelId, MidiControllers.RPN_MSB, 0);
				sh.getSequence().addControlChange(getTick(TGDuration.QUARTER_TIME), getInfoTrack(), channelId, MidiControllers.RPN_LSB, 0);
				sh.getSequence().addControlChange(getTick(TGDuration.QUARTER_TIME), getInfoTrack(), channelId, MidiControllers.DATA_ENTRY_MSB, 12);
				sh.getSequence().addControlChange(getTick(TGDuration.QUARTER_TIME), getInfoTrack(), channelId, MidiControllers.DATA_ENTRY_LSB, 0);
			}
		}
	}

	private void addTrack(MidiSequenceHelper sh, TGTrack track, boolean shallPlay) {
		TGChannel tgChannel = this.songManager.getChannel(this.song, track.getChannelId() );
		if( tgChannel != null ){
			TGMeasure previous = null;

			this.addBend(sh,track.getNumber(),TGDuration.QUARTER_TIME,DEFAULT_BEND, tgChannel.getChannelId(), -1, false);
			this.makeTrackChannel(sh, tgChannel, track);

			int[] occurrences = new int[this.song.countMeasureHeaders()];
			int mCount = sh.getMeasureHelpers().size();
			for( int mIndex = 0 ; mIndex < mCount ; mIndex++ ){
				MidiMeasureHelper mh = sh.getMeasureHelper( mIndex );

				TGMeasure measure = track.getMeasure(mh.getIndex());
				if(track.getNumber() == 1){
					addTimeSignature(sh,measure, previous, mh.getMove());
					addTempo(sh, measure, mh.getMove(), occurrences[mh.getIndex()]++);
					addMetronome(sh,measure.getHeader(), mh.getMove() );
				}
				if (shallPlay) {
					//agrego los pulsos
					addBeats( sh, tgChannel, track, measure, mIndex, mh.getMove() );
				}
				previous = measure;
			}
			if (shallPlay && this.flags != NO_CONTROL_CHANGE_PROGRAM_CHANGE) {
				addSustainPedal(sh, track, tgChannel.getChannelId());
				addAutomation(sh, track, tgChannel.getChannelId(), TGAutomationType.VOLUME, MidiControllers.VOLUME, tgChannel.getVolume());
				addAutomation(sh, track, tgChannel.getChannelId(), TGAutomationType.PAN, MidiControllers.BALANCE, tgChannel.getBalance());
			}
		}
	}

	private void addBeats(MidiSequenceHelper sh, TGChannel channel, TGTrack track, TGMeasure measure, int mIndex, long startMove) {
		int[] stroke = new int[track.stringCount()];
		TGBeat previous = null;
		for (int bIndex = 0; bIndex < measure.countBeats(); bIndex++) {
			TGBeat beat = measure.getBeat(bIndex);
			if (!isInRange(measure.getHeader(), beat.getStart())) {
				continue;
			}
			addWah(sh, channel, track, beat, previous, startMove);
			addBeatNoises(sh, channel, beat, track.getNumber(), startMove);
			addNotes( sh, channel, track, beat, measure.getTempo(), mIndex, bIndex, startMove, getStroke(beat, previous, stroke) );
			previous = beat;
		}
	}

	private boolean hasNoises(TGChannel channel) {
		return ((this.flags & ADD_GUITAR_NOISES) != 0 && !channel.isPercussionChannel() && MidiGuitarNoise.isAvailable(channel.getBank(), channel.getProgram()));
	}

	/** sounds of the hand on the guitar: also for a rest */
	private void addBeatNoises(MidiSequenceHelper sh, TGChannel channel, TGBeat beat, int track, long startMove) {
		if (!hasNoises(channel)) {
			return;
		}
		long start = beat.getStart() + startMove;
		int velocity = Math.min(127, getBeatVelocity(beat, TGVelocities.DEFAULT) + NOISE_VELOCITY);
		if (beat.hasMark(TGBeatMark.GOLPE_FINGER)) {
			addNote(sh, track, MidiGuitarNoise.GOLPE_FINGER, start, TGDuration.QUARTER_TIME, velocity, channel.getChannelId(), -1, false);
		}
		if (beat.hasMark(TGBeatMark.GOLPE_THUMB)) {
			addNote(sh, track, MidiGuitarNoise.GOLPE_THUMB, start, TGDuration.QUARTER_TIME, velocity, channel.getChannelId(), -1, false);
		}
		if (beat.hasMark(TGBeatMark.DEAD_SLAP)) {
			addNote(sh, track, MidiGuitarNoise.DEAD_SLAP, start, TGDuration.QUARTER_TIME, velocity, channel.getChannelId(), -1, false);
		}
	}

	/** pedal is moved at the start of a beat, and stays there until the next beat. Without symbol, there is no filter */
	private void addWah(MidiSequenceHelper sh, TGChannel channel, TGTrack track, TGBeat beat, TGBeat previous, long startMove) {
		if (this.flags == NO_CONTROL_CHANGE_PROGRAM_CHANGE || channel.isPercussionChannel()) {
			return;
		}
		long start = beat.getStart() + startMove;
		boolean open = beat.hasMark(TGBeatMark.WAH_OPEN);
		if (open || beat.hasMark(TGBeatMark.WAH_CLOSED)) {
			// one tick before, so that the note starts with it
			addFilter(sh, track, start - 1, channel.getChannelId(), WAH_RESONANCE, open ? WAH_LOW : WAH_HIGH);
			int steps = 12;
			for (int i = 1; i <= steps; i++) {
				int value = (open ? WAH_LOW + (WAH_HIGH - WAH_LOW) * i / steps : WAH_HIGH + (WAH_LOW - WAH_HIGH) * i / steps);
				sh.getSequence().addControlChange(getTick(start + WAH_MOVE * i / steps), track.getNumber(), channel.getChannelId(), MidiControllers.FILTER_FREQUENCY, value);
			}
			TGMeasure measure = beat.getMeasure();
			if (measure.getBeats().indexOf(beat) == measure.countBeats() - 1) {
				addFilter(sh, track, measure.getStart() + measure.getLength() + startMove - 2, channel.getChannelId(), 64, 64);
			}
		} else if (previous != null && (previous.hasMark(TGBeatMark.WAH_OPEN) || previous.hasMark(TGBeatMark.WAH_CLOSED))) {
			addFilter(sh, track, start - 2, channel.getChannelId(), 64, 64);
		}
	}

	private void addFilter(MidiSequenceHelper sh, TGTrack track, long tick, int channel, int resonance, int frequency) {
		sh.getSequence().addControlChange(getTick(tick), track.getNumber(), channel, MidiControllers.FILTER_RESONANCE, resonance);
		sh.getSequence().addControlChange(getTick(tick), track.getNumber(), channel, MidiControllers.FILTER_FREQUENCY, frequency);
	}

	/** delay of each string when a finger goes across them, from the lowest sound */
	private int getRasgueadoDelay(TGNote note, long length) {
		int before = 0;
		int count = 0;
		TGBeat beat = note.getVoice().getBeat();
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote other : beat.getVoice(v).getNotes()) {
				if (!other.isTiedNote()) {
					count++;
					before += (other.getString() > note.getString() ? 1 : 0);
				}
			}
		}
		return (int) (length * before / (2 * Math.max(1, count)));
	}

	private void addNotes( MidiSequenceHelper sh, TGChannel tgChannel, TGTrack track, TGBeat beat, TGTempo tempo, int mIndex,int bIndex, long startMove, int[] stroke) {
		for( int vIndex = 0; vIndex < beat.countVoices(); vIndex ++ ){
			TGVoice voice = beat.getVoice(vIndex);

			MidiTickHelper th = checkTripletFeel(voice,bIndex);
			for (int noteIdx = 0; noteIdx < voice.countNotes(); noteIdx++) {
				TGNote note = voice.getNote(noteIdx);
				if (!note.isTiedNote() && this.legatoTargets.get(note) != sh.getMeasureHelper(mIndex)) {
					int key = (this.transpose + track.getPlayedOffset() + note.getValue() + track.getStrings().get(note.getString() - 1).getValue());

					long start = applyStrokeStart(note, (th.getStart() + startMove) , stroke);
					long duration = applyStrokeDuration(note, getRealNoteDuration(sh, track, note, tempo, th.getDuration(), mIndex,bIndex), stroke);
					if (this.rangeEnd >= 0 && beat.getMeasure().getNumber() == this.eHeader) {
						duration = Math.max(1, Math.min(duration, this.rangeEnd + startMove - start));
					}

					int velocity = getRealVelocity(sh, note, track, tgChannel, mIndex, bIndex);
					int channel = tgChannel.getChannelId();
					int midiVoice = note.getString();
					boolean bendMode = false;

					boolean percussionChannel = tgChannel.isPercussionChannel();
					//---Fade In---
					if((note.getEffect().isFadeIn()) && (this.flags != NO_CONTROL_CHANGE_PROGRAM_CHANGE)) {
						addFadeIn(sh,track.getNumber(), start, Math.max(1, duration * note.getEffect().getFadeLength() / TGNoteEffect.MAX_FADE_LENGTH), tgChannel.getVolume(), channel);
					}
					//---Fade Out, Volume Swell---
					if(note.getEffect().hasArticulation(TGArticulation.FADE_OUT) && (this.flags != NO_CONTROL_CHANGE_PROGRAM_CHANGE)) {
						// it ends with the note
						long fade = Math.max(1, duration * note.getEffect().getFadeLength() / TGNoteEffect.MAX_FADE_LENGTH);
						addExpression(sh,track.getNumber(), start + duration - fade, fade, channel, 127, 0);
					}
					if(note.getEffect().hasArticulation(TGArticulation.VOLUME_SWELL) && (this.flags != NO_CONTROL_CHANGE_PROGRAM_CHANGE)) {
						addExpression(sh,track.getNumber(), start, duration / 2, channel, 0, 127);
						addExpression(sh,track.getNumber(), start + duration / 2, duration - duration / 2, channel, 127, 0);
					}
					//---Pick scrape---
					if (hasNoises(tgChannel) && (note.getEffect().hasArticulation(TGArticulation.PICK_SCRAPE_DOWN) || note.getEffect().hasArticulation(TGArticulation.PICK_SCRAPE_UP))) {
						// no note is heard. With a chord, it is played once
						if (isFirstPickScrape(note)) {
							int scrape = (note.getEffect().hasArticulation(TGArticulation.PICK_SCRAPE_DOWN) ? MidiGuitarNoise.PICK_SCRAPE_DOWN : MidiGuitarNoise.PICK_SCRAPE_UP);
							addNote(sh, track.getNumber(), scrape, start, duration, Math.min(127, velocity + NOISE_VELOCITY), channel, -1, false);
						}
						continue;
					}
					//---Tapping---
					if (hasNoises(tgChannel) && isTapped(note)) {
						addNote(sh, track.getNumber(), MidiGuitarNoise.TAP, start, Math.min(duration, TGDuration.QUARTER_TIME / 4), Math.min(127, velocity + TAP_NOISE_VELOCITY), channel, -1, false);
					}
					//---Grace---
					if(note.getEffect().isGrace()) {
						bendMode = !percussionChannel;
						int graceString = note.getEffect().getGrace().getString(note);
						int graceKey = track.getPlayedOffset() + note.getEffect().getGrace().getFret() + track.getStrings().get(graceString - 1).getValue();
						int graceLength = note.getEffect().getGrace().getDurationTime();
						int graceVelocity = note.getEffect().getGrace().getDynamic();
						long graceDuration = ((note.getEffect().getGrace().isDead())?applyStaticDuration(tempo, DEFAULT_DURATION_DEAD, graceLength):graceLength);

						if(note.getEffect().getGrace().isOnBeat() || (start - graceLength) < TGDuration.QUARTER_TIME){
							start += graceLength;
							duration -= graceLength;
						}
						addNote(sh,track.getNumber(), graceKey,start - graceLength,graceDuration,graceVelocity,channel,graceString, bendMode);
						if (!percussionChannel && !note.getEffect().getGrace().isDead() && graceString == note.getString()) {
							int transition = note.getEffect().getGrace().getTransition();
							if (transition == TGEffectGrace.TRANSITION_SLIDE || transition == TGEffectGrace.TRANSITION_BEND) {
								addGraceTransition(sh, track.getNumber(), start - graceLength, start, transition, key - graceKey, channel, midiVoice, bendMode);
							} else if (transition == TGEffectGrace.TRANSITION_HAMMER) {
								// this note is not picked
								velocity = Math.max(TGVelocities.MIN_VELOCITY, velocity - TGVelocities.VELOCITY_INCREMENT);
							}
						}

					}
					//---Trill---
					if(note.getEffect().isTrill() && !percussionChannel ){
						int trillKey = track.getPlayedOffset() + note.getEffect().getTrill().getFret() + track.getStrings().get(note.getString() - 1).getValue();
						long trillLength = note.getEffect().getTrill().getDuration().getTime();

						boolean realKey = true;
						long tick = start;
						while(true){
							if(tick + 10 >= (start + duration)){
								break ;
							}else if( (tick + trillLength) >= (start + duration)){
								trillLength = (((start + duration) - tick) - 1);
							}
							addNote(sh,track.getNumber(),((realKey)?key:trillKey),tick,trillLength,velocity,channel,midiVoice,bendMode);
							realKey = (!realKey);
							tick += trillLength;
						}
						continue;
					}
					//---Mordent, Turn---
					int[] ornament = (percussionChannel ? null : getOrnament(note, key));
					if (ornament != null) {
						// the last note is the main one, it gets all the remaining duration
						long length = Math.min(ORNAMENT_DURATION, duration / ornament.length);
						for (int i = 0; i < ornament.length - 1; i++) {
							addNote(sh,track.getNumber(),key + ornament[i],start,length,velocity,channel,midiVoice,bendMode);
							start += length;
							duration -= length;
						}
					}
					//---Rasgueado---
					if (beat.hasMark(TGBeatMark.RASGUEADO) && !percussionChannel) {
						long length = Math.min(RASGUEADO_STROKE, duration / (RASGUEADO_VELOCITIES.length + 2));
						int delay = getRasgueadoDelay(note, length);
						start += delay;
						duration -= delay;
						for (int change : RASGUEADO_VELOCITIES) {
							addNote(sh,track.getNumber(),key,start,length,Math.max(TGVelocities.MIN_VELOCITY, velocity + change),channel,midiVoice,bendMode);
							start += length;
							duration -= length;
						}
					}
					//---Tremolo Picking---
					if(note.getEffect().isTremoloPicking()){
						long tpLength = note.getEffect().getTremoloPicking().getDuration().getTime();
						long tick = start;
						while(true){
							if(tick + 10 >= (start + duration)){
								break ;
							}else if( (tick + tpLength) >= (start + duration)){
								tpLength = (((start + duration) - tick) - 1);
							}
							addNote(sh,track.getNumber(),key,tick,tpLength,velocity,channel,midiVoice,bendMode);
							tick += tpLength;
						}
						continue;
					}

					//---Bend---
					if( note.getEffect().isBend() && !percussionChannel ){
						bendMode = true;
						addBend(sh,track.getNumber(),start,duration,note.getEffect().getBend(),channel,midiVoice,bendMode);
					}
					//---TremoloBar---
					else if( note.getEffect().isTremoloBar() && !percussionChannel ){
						bendMode = true;
						addTremoloBar(sh,track.getNumber(),start,duration,note.getEffect().getTremoloBar(),channel,midiVoice,bendMode);
					}
					//---Slide---
					else if( note.getEffect().isSlide() && !percussionChannel){
						bendMode = true;
						long legatoDuration = addLegatoSlides(sh, note, track, tempo, mIndex, bIndex, startMove, start, channel, midiVoice);
						if (legatoDuration > 0) {
							duration = legatoDuration;
							if (this.rangeEnd >= 0 && beat.getMeasure().getNumber() + (int) (legatoDuration / Math.max(1, beat.getMeasure().getLength())) >= this.eHeader) {
								duration = Math.max(1, Math.min(duration, this.rangeEnd + startMove - start));
							}
						} else
						addSlide(sh, note, track, mIndex, bIndex, startMove, channel,midiVoice,bendMode);
					}
					//---Vibrato---
					else if( (note.getEffect().isVibrato() || note.getEffect().hasArticulation(TGArticulation.WIDE_VIBRATO)) && !percussionChannel){
						bendMode = true;
						float depth = (note.getEffect().hasArticulation(TGArticulation.WIDE_VIBRATO) ? WIDE_VIBRATO_DEPTH : VIBRATO_DEPTH);
						addVibrato(sh,track.getNumber(),start,duration,channel,midiVoice,bendMode,depth);
					}
					//---Slide in, slide out---
					if( !note.getEffect().isBend() && !note.getEffect().isTremoloBar() && !percussionChannel ){
						bendMode |= addSlideInOut(sh, note, track.getNumber(), start, duration, channel, midiVoice);
					}
					//---Harmonic---
					if( note.getEffect().isHarmonic() && !percussionChannel){
						int orig = key;

						//Natural
						if(note.getEffect().getHarmonic().isNatural()){
							for(int i = 0;i < TGEffectHarmonic.NATURAL_FREQUENCIES.length;i ++){
								if((note.getValue() % 12) ==  (TGEffectHarmonic.NATURAL_FREQUENCIES[i][0] % 12) ){
									key = ((orig + TGEffectHarmonic.NATURAL_FREQUENCIES[i][1]) - note.getValue());
									break;
								}
							}
						}
						//Artificial/Tapped/Pinch/Semi
						else{
							if( note.getEffect().getHarmonic().isSemi() && !percussionChannel ){
								addNote(sh,track.getNumber(),Math.min(127,orig), start, duration,Math.max(TGVelocities.MIN_VELOCITY,velocity - (TGVelocities.VELOCITY_INCREMENT * 3)),channel,midiVoice,bendMode);
							}
							key = (orig + TGEffectHarmonic.NATURAL_FREQUENCIES[note.getEffect().getHarmonic().getData()][1]);

						}
						if( (key - 12) > 0 ){
							int hVelocity = Math.max(TGVelocities.MIN_VELOCITY,velocity - (TGVelocities.VELOCITY_INCREMENT * 4));
							addNote(sh,track.getNumber(),(key - 12), start, duration,hVelocity,channel,midiVoice,bendMode);
						}
					}

					//---Normal Note---
					addNote(sh,track.getNumber(), Math.min(127,key), start, duration, velocity,channel,midiVoice,bendMode);
				}
			}
		}
	}

	private boolean isTapped(TGNote note) {
		return (note.getEffect().isTapping() || note.getEffect().hasArticulation(TGArticulation.LEFT_HAND_TAPPING));
	}

	private boolean isFirstPickScrape(TGNote note) {
		for (TGNote other : note.getVoice().getNotes()) {
			if (!other.isTiedNote() && (other.getEffect().hasArticulation(TGArticulation.PICK_SCRAPE_DOWN) || other.getEffect().hasArticulation(TGArticulation.PICK_SCRAPE_UP))) {
				return (other == note);
			}
		}
		return false;
	}

	private void addNote(MidiSequenceHelper sh,int track, int key, long start, long duration, int velocity, int channel, int midiVoice, boolean bendMode) {
		sh.getSequence().addNoteOn(getTick(start),track,channel,fix(key),fix(velocity), midiVoice, bendMode);
		if( duration > 0 ){
			sh.getSequence().addNoteOff(getTick(start + duration),track,channel,fix(key),fix(velocity), midiVoice, bendMode);
		}
	}

	private void makeTrackChannel(MidiSequenceHelper sh, TGChannel channel, TGTrack track) {
		long tick = getTick(TGDuration.QUARTER_TIME);
		int trackNum = track.getNumber();
		if((this.flags & ADD_MIXER_MESSAGES) != 0){
			int channelId = channel.getChannelId();
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.VOLUME,fix(channel.getVolume()));
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.BALANCE,fix(channel.getBalance()));
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.CHORUS,fix(channel.getChorus()));
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.REVERB,fix(channel.getReverb()));
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.PHASER,fix(channel.getPhaser()));
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.TREMOLO,fix(channel.getTremolo()));
			sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.EXPRESSION, 127);
			if((this.flags & ADD_BANK_SELECT) != 0) {
				sh.getSequence().addControlChange(tick,trackNum,channelId,MidiControllers.BANK_SELECT, fix(channel.getBank(), 0, 128));
			}
			sh.getSequence().addProgramChange(tick,trackNum,channelId,fix(channel.getProgram()));
		}
		sh.getSequence().addTrackName(tick,trackNum,track.getName());
	}

	public void addMetronome(MidiSequenceHelper sh,TGMeasureHeader header, long startMove){
		if( (this.flags & ADD_METRONOME) != 0) {
			if( this.metronomeChannelId >= 0 ){
				long start = (startMove + header.getStart());
				long length = header.getTimeSignature().getDenominator().getTime();
				for(int i = 1; i <= header.getTimeSignature().getNumerator();i ++){
					if (isInRange(header, start - startMove)) {
						addNote(sh,getMetronomeTrack(),DEFAULT_METRONOME_KEY,start,length,this.metronomeVelocity,this.metronomeChannelId,-1,false);
					}
					start += length;
				}
			}
		}
	}


	private void addBend(MidiSequenceHelper sh,int track, long tick,int bend, int channel, int midiVoice, boolean bendMode) {
		sh.getSequence().addPitchBend(getTick(tick), track, channel, fix(bend), midiVoice, bendMode);
	}

	/** @return true if pitch is modified */
	private boolean addSlideInOut(MidiSequenceHelper sh, TGNote note, int track, long start, long duration, int channel, int midiVoice) {
		TGNoteEffect effect = note.getEffect();
		long length = Math.min(SLIDE_IN_OUT_DURATION, duration / 2);
		int lower = -Math.min(SLIDE_IN_OUT_FRETS, note.getValue());
		int in = (effect.hasArticulation(TGArticulation.SLIDE_IN_BELOW) ? lower : effect.hasArticulation(TGArticulation.SLIDE_IN_ABOVE) ? SLIDE_IN_OUT_FRETS : 0);
		int out = (effect.hasArticulation(TGArticulation.SLIDE_OUT_DOWN) ? lower : effect.hasArticulation(TGArticulation.SLIDE_OUT_UP) ? SLIDE_IN_OUT_FRETS : 0);
		if (in != 0) {
			addGlide(sh, track, start, length, in, 0, channel, midiVoice);
		}
		if (out != 0 && !effect.isSlide()) {
			addGlide(sh, track, start + duration - length, length, 0, out, channel, midiVoice);
			addBend(sh, track, start + duration, DEFAULT_BEND, channel, midiVoice, true);
		}
		return (in != 0 || (out != 0 && !effect.isSlide()));
	}

	private void addGlide(MidiSequenceHelper sh, int track, long start, long length, int fromFrets, int toFrets, int channel, int midiVoice) {
		int steps = 8;
		for (int i = 0; i <= steps; i++) {
			float frets = fromFrets + (float)(toFrets - fromFrets) * i / steps;
			addBend(sh, track, start + length * i / steps, DEFAULT_BEND + Math.round(frets * DEFAULT_BEND_SEMI_TONE * 2), channel, midiVoice, true);
		}
	}

	public void addVibrato(MidiSequenceHelper sh,int track,long start, long duration,int channel, int midiVoice, boolean bendMode){
		this.addVibrato(sh, track, start, duration, channel, midiVoice, bendMode, VIBRATO_DEPTH);
	}

	private void addVibrato(MidiSequenceHelper sh,int track,long start, long duration,int channel, int midiVoice, boolean bendMode, float depth){
		long nextStart = start;
		long end = nextStart + duration;

		while(nextStart < end){
			nextStart = ((nextStart + 160 > end)?end:nextStart + 160);
			addBend(sh, track, nextStart, DEFAULT_BEND, channel, midiVoice, bendMode);
			nextStart = ((nextStart + 160 > end)?end:nextStart + 160);
			addBend(sh, track, nextStart, DEFAULT_BEND + (int)(DEFAULT_BEND_SEMI_TONE * depth), channel, midiVoice, bendMode);
		}
		addBend(sh, track, nextStart, DEFAULT_BEND, channel, midiVoice, bendMode);
	}

	public void addBend(MidiSequenceHelper sh,int track,long start, long duration, TGEffectBend bend, int channel, int midiVoice, boolean bendMode){
		List<BendPoint> points = bend.getPoints();
		for(int i=0;i<points.size();i++){
			TGEffectBend.BendPoint point = points.get(i);
			long bendStart = start + point.getTime(duration);
			int value = DEFAULT_BEND + (int)(point.getValue() * DEFAULT_BEND_SEMI_TONE / TGEffectBend.SEMITONE_LENGTH);
			value = ((value <= 127)?value:127);
			value = ((value >= 0)?value:0);
			addBend(sh, track, bendStart, value, channel, midiVoice, bendMode);

			if(points.size() > i + 1){
				TGEffectBend.BendPoint nextPoint = points.get(i + 1);
				int nextValue = DEFAULT_BEND + (int)(nextPoint.getValue() * DEFAULT_BEND_SEMI_TONE / TGEffectBend.SEMITONE_LENGTH);
				long nextBendStart = start + nextPoint.getTime(duration);
				if(nextValue != value){
					double width = ( (nextBendStart - bendStart) / Math.abs(  (nextValue - value) ) );
					//ascendente
					if(value < nextValue){
						while(value < nextValue){
							value ++;
							bendStart +=width;
							addBend(sh, track, bendStart,((value <= 127) ? value : 127), channel, midiVoice, bendMode);
						}
						//descendente
					}else if(value > nextValue){
						while(value > nextValue){
							value --;
							bendStart +=width;
							addBend(sh, track, bendStart,((value >= 0) ? value : 0), channel, midiVoice, bendMode);
						}
					}
				}
			}
		}
		addBend(sh, track, start + duration, DEFAULT_BEND, channel, midiVoice, bendMode);
	}

	public void addTremoloBar(MidiSequenceHelper sh,int track,long start, long duration, TGEffectTremoloBar effect, int channel, int midiVoice, boolean bendMode){
		List<TremoloBarPoint> points = effect.getPoints();
		for(int i=0;i<points.size();i++){
			TGEffectTremoloBar.TremoloBarPoint point = points.get(i);
			long pointStart = start + point.getTime(duration);
			int value = DEFAULT_BEND + (int)(point.getValue() * (DEFAULT_BEND_SEMI_TONE * 2) );
			value = ((value <= 127)?value:127);
			value = ((value >= 0)?value:0);
			addBend(sh, track, pointStart, value, channel, midiVoice, bendMode);
			if(points.size() > i + 1){
				TGEffectTremoloBar.TremoloBarPoint nextPoint = points.get(i + 1);
				int nextValue = DEFAULT_BEND + (int)(nextPoint.getValue() * (DEFAULT_BEND_SEMI_TONE * 2));
				long nextPointStart = start + nextPoint.getTime(duration);
				if(nextValue != value){
					double width = ( (nextPointStart - pointStart) / Math.abs(  (nextValue - value) ) );
					//ascendente
					if(value < nextValue){
						while(value < nextValue){
							value ++;
							pointStart +=width;
							addBend(sh, track, pointStart,((value <= 127) ? value : 127), channel, midiVoice, bendMode);
						}
					//descendente
					}else if(value > nextValue){
						while(value > nextValue){
							value --;
							pointStart += width;
							addBend(sh, track, pointStart,((value >= 0) ? value : 0), channel, midiVoice, bendMode);
						}
					}
				}
			}
		}
		addBend(sh, track, start + duration, DEFAULT_BEND, channel, midiVoice, bendMode);
	}

	private void addSlide(MidiSequenceHelper sh, TGNote note, TGTrack track, int mIndex, int bIndex, long startMove ,int channel, int midiVoice, boolean bendMode){
		MidiNoteHelper nextNote = this.getNextNote(sh, note, track, mIndex, bIndex, true);
		if( nextNote != null ){
			int value1 = note.getValue();
			int value2 = nextNote.getNote().getValue();

			long tick1 = note.getVoice().getBeat().getStart() + startMove;
			long tick2 = nextNote.getNote().getVoice().getBeat().getStart() + nextNote.getMeasure().getMove();

			// Make the Slide
			this.addSlide(sh, track.getNumber(), tick1, value1, tick2, value2, channel, midiVoice, bendMode);
			// Normalize the Bend
			this.addBend(sh,track.getNumber(), tick2 ,DEFAULT_BEND, channel, midiVoice, bendMode);
		}
	}

	/** go from pitch of the grace note to pitch of the main one. Slide: fret by fret, in the second half. Bend: continuous */
	private void addGraceTransition(MidiSequenceHelper sh, int track, long start, long end, int transition, int semitones, int channel, int midiVoice, boolean bendMode) {
		if (semitones == 0 || Math.abs(semitones) > MAX_BEND_SEMITONES) {
			return;
		}
		boolean slide = (transition == TGEffectGrace.TRANSITION_SLIDE);
		long from = (slide ? (start + end) / 2 : start);
		int points = (slide ? Math.abs(semitones) : GRACE_BEND_STEPS);
		for (int i = 1; i <= points; i++) {
			// main note starts at end: pitch has to be normal again
			long tick = from + (end - from) * i / (points + 1);
			addBend(sh, track, tick, DEFAULT_BEND + Math.round(semitones * i * DEFAULT_BEND_SEMI_TONE * 2 / points), channel, midiVoice, bendMode);
		}
		addBend(sh, track, end, DEFAULT_BEND, channel, midiVoice, bendMode);
	}

	public void addSlide(MidiSequenceHelper sh,int track,long tick1,int value1,long tick2,int value2,int channel, int midiVoice, boolean bendMode){
		long distance = (value2 - value1);
		long length = (tick2 - tick1);
		int points = (int)(length / (TGDuration.QUARTER_TIME / 8));
		for(int i = 1;i <= points; i ++){
			float tone = ((((length / points) * (float)i) * distance) / length);
			int bend = (DEFAULT_BEND + (int)(tone * (DEFAULT_BEND_SEMI_TONE * 2)));
			addBend(sh, track, tick1 + ( (length / points) * i), bend, channel, midiVoice, bendMode);
		}
	}

	private void addFadeIn(MidiSequenceHelper sh,int track,long start,long duration,int volume3,int channel){
		int expression = 31;
		int expressionIncrement = 1;
		long tick = start;
		long tickIncrement = (duration / ((127 - expression) / expressionIncrement));
		while( tick < (start + duration) && expression < 127 ) {
			sh.getSequence().addControlChange(getTick(tick),track,channel,MidiControllers.EXPRESSION, fix(expression));
			tick += tickIncrement;
			expression += expressionIncrement;
		}
		sh.getSequence().addControlChange(getTick((start + duration)),track,channel, MidiControllers.EXPRESSION, 127);
	}

	private void addExpression(MidiSequenceHelper sh, int track, long start, long duration, int channel, int from, int to) {
		int steps = Math.min(32, (int)Math.max(1, duration / 10));
		for (int i = 0; i < steps; i++) {
			int value = from + (to - from) * i / steps;
			sh.getSequence().addControlChange(getTick(start + duration * i / steps), track, channel, MidiControllers.EXPRESSION, fix(value));
		}
		// back to default value for next note
		sh.getSequence().addControlChange(getTick(start + duration), track, channel, MidiControllers.EXPRESSION, 127);
	}

	private void addTimeSignature(MidiSequenceHelper sh, TGMeasure currMeasure, TGMeasure prevMeasure, long startMove){
		boolean addTimeSignature = false;
		if (prevMeasure == null) {
			addTimeSignature = true;
		} else {
			int currNumerator = currMeasure.getTimeSignature().getNumerator();
			int currValue = currMeasure.getTimeSignature().getDenominator().getValue();
			int prevNumerator = prevMeasure.getTimeSignature().getNumerator();
			int prevValue = prevMeasure.getTimeSignature().getDenominator().getValue();
			if (currNumerator != prevNumerator || currValue != prevValue) {
				addTimeSignature = true;
			}
		}
		if (addTimeSignature) {
			sh.getSequence().addTimeSignature(getTick(currMeasure.getStart() + startMove), getInfoTrack(), currMeasure.getTimeSignature());
		}
	}

	private void addTempo(MidiSequenceHelper sh, TGMeasure measure, long startMove, int occurrence) {
		long start = measure.getStart();
		long end = start + measure.getLength();
		List<long[]> fermatas = getFermatas(measure.getHeader());
		TreeSet<Long> times = new TreeSet<Long>(this.tempoCurve.getTimes(start, end, AUTOMATION_STEP));
		for (long[] fermata : fermatas) {
			times.add(fermata[0]);
			if (fermata[1] < end) {
				times.add(fermata[1]);
			}
		}
		if (this.audioSync != null) {
			for (long offset : this.audioSync.getChanges(measure.getNumber() - 1, occurrence)) {
				times.add(start + offset);
			}
		}
		for (long time : times) {
			double value = this.tempoCurve.getValue(time);
			TGTempo tempo = measure.getTempo();
			for (long[] fermata : fermatas) {
				if (time >= fermata[0] && time < fermata[1]) {
					value = Math.min(value, this.tempoCurve.getValue(time) * 100 / fermata[2]);
				}
			}
			if (this.audioSync != null) {
				value = this.audioSync.getTempo(measure.getNumber() - 1, occurrence, time - start, value);
			}
			// keep unit defined by user when possible
			if (Math.abs(value - tempo.getPreciseQuarterValue()) > 0.001) {
				tempo = this.songManager.getFactory().newTempo();
				tempo.setQuarterValue(value);
			}
			this.addTempo(sh, getTick(time + startMove), tempo);
		}
	}

	private void addTempo(MidiSequenceHelper sh, long tick, TGTempo tempo) {
		Map.Entry<Long, TGTempo> last = this.tempoMap.lastEntry();
		if (last != null && last.getValue().getInUSQ() == tempo.getInUSQ()) {
			return;
		}
		sh.getSequence().addTempoInUSQ(tick, getInfoTrack(), (int)(tempo.getInUSQ() * 100.00 / this.tempoPercent));
		long timestamp = (last == null ? 0l : this.timestampMap.lastEntry().getValue() + last.getValue().getTicksInMillis(tick - last.getKey()));
		this.timestampMap.put(tick, timestamp);
		this.tempoMap.put(tick, tempo);
	}

	/** start, end, and duration (in percent) of beats which are held, on any track */
	private List<long[]> getFermatas(TGMeasureHeader header) {
		List<long[]> fermatas = new ArrayList<long[]>();
		for (int i = 0; i < this.song.countTracks(); i++) {
			TGMeasure measure = this.song.getTrack(i).getMeasure(header.getNumber() - 1);
			for (int b = 0; measure != null && b < measure.countBeats(); b++) {
				TGBeat beat = measure.getBeat(b);
				int percent = (beat.hasMark(TGBeatMark.FERMATA_SHORT) ? 150 : beat.hasMark(TGBeatMark.FERMATA) ? 200 : beat.hasMark(TGBeatMark.FERMATA_LONG) ? 300 : 0);
				if (percent > 0) {
					long end = (b + 1 < measure.countBeats() ? measure.getBeat(b + 1).getStart() : header.getStart() + header.getLength());
					fermatas.add(new long[] {beat.getStart(), end, percent});
				}
			}
		}
		return fermatas;
	}

	private void addAutomation(MidiSequenceHelper sh, TGTrack track, int channelId, TGAutomationType type, int controller, int defaultValue) {
		TGAutomationCurve curve = TGAutomationCurve.forTrack(track, type);
		if (curve.isEmpty()) {
			return;
		}
		int last = -1;
		for (MidiMeasureHelper mh : sh.getMeasureHelpers()) {
			TGMeasure measure = track.getMeasure(mh.getIndex());
			for (long time : curve.getTimes(measure.getStart(), measure.getStart() + measure.getLength(), AUTOMATION_STEP)) {
				Double value = curve.getValue(time);
				int controllerValue = fix(value == null ? defaultValue : (int) Math.round(value));
				if (controllerValue != last) {
					sh.getSequence().addControlChange(getTick(time + mh.getMove()), track.getNumber(), channelId, controller, controllerValue);
					last = controllerValue;
				}
			}
		}
	}

	private long getRealNoteDuration(MidiSequenceHelper sh, TGTrack track, TGNote note, TGTempo tempo, long duration,int mIndex, int bIndex) {
		boolean letRing = (note.getEffect().isLetRing());
		boolean letRingBeatChanged = false;
		long lastEnd = (note.getVoice().getBeat().getStart() + note.getVoice().getDuration().getTime() + sh.getMeasureHelper(mIndex).getMove());
		long realDuration = duration;
		int nextBIndex = (bIndex + 1);
		int mCount = sh.getMeasureHelpers().size();
		for (int m = mIndex; m < mCount; m++) {
			MidiMeasureHelper mh = sh.getMeasureHelper( m );
			TGMeasure measure = track.getMeasure( mh.getIndex() );

			int beatCount = measure.countBeats();
			for (int b = nextBIndex; b < beatCount; b++) {
				TGBeat beat = measure.getBeat(b);
				TGVoice voice = beat.getVoice(note.getVoice().getIndex());
				if(!voice.isEmpty()){
					if(voice.isRestVoice()){
						return applyDurationEffects(note, tempo, realDuration);
					}
					int noteCount = voice.countNotes();
					for (int n = 0; n < noteCount; n++) {
						TGNote nextNote = voice.getNote( n );
						if (!nextNote.equals(note) || mIndex != m ) {
							if (letRing) {
								// letRing does not survive a repeat close
								if ((mIndex != m) && (note.getVoice().getBeat().getMeasure().getRepeatClose() > 0)) {
									return applyDurationEffects(note, tempo, realDuration);
								}
								// end of letRing chain?
								if (!nextNote.getEffect().isLetRing()) {
									realDuration += voice.getDuration().getTime();
									return applyDurationEffects(note, tempo, realDuration);
								}
							}
							if (nextNote.getString() == note.getString()) {
								if (nextNote.isTiedNote()) {
									realDuration += (mh.getMove() + beat.getStart() - lastEnd) + (nextNote.getVoice().getDuration().getTime());
									lastEnd = (mh.getMove() + beat.getStart() + voice.getDuration().getTime());
									letRing = (nextNote.getEffect().isLetRing());
									letRingBeatChanged = true;
								} else {
									return applyDurationEffects(note, tempo, realDuration);
								}
							}
						}
					}
					if(letRing && !letRingBeatChanged){
						realDuration += ( voice.getDuration().getTime() );
						lastEnd += voice.getDuration().getTime();
					}
					letRingBeatChanged = false;
				}
			}
			nextBIndex = 0;
		}
		return applyDurationEffects(note, tempo, realDuration);
	}

	private long applyDurationEffects(TGNote note, TGTempo tempo, long duration){
		//dead note
		if(note.getEffect().isDeadNote()){
			return applyStaticDuration(tempo, DEFAULT_DURATION_DEAD, duration);
		}
		//palm mute
		if(note.getEffect().isPalmMute()){
			long muted = duration;
			if (note.getEffect().hasArticulation(TGArticulation.PALM_MUTE_LIGHT)) {
				muted = applyStaticDuration(tempo, DEFAULT_DURATION_PM * 4, duration * 3 / 4);
			} else if (note.getEffect().hasArticulation(TGArticulation.PALM_MUTE_MEDIUM)) {
				muted = applyStaticDuration(tempo, DEFAULT_DURATION_PM * 2, duration / 2);
			} else {
				muted = applyStaticDuration(tempo, DEFAULT_DURATION_PM, duration);
			}
			return (note.getEffect().isStaccato() ? Math.min(muted, duration / 2) : muted);
		}
		//staccato
		if(note.getEffect().isStaccato()){
			// staccato and tenuto: notes are a bit longer
			return (note.getEffect().hasArticulation(TGArticulation.TENUTO) ? duration * 3 / 4 : duration / 2);
		}
		return duration;
	}

	private long applyStaticDuration(TGTempo tempo, long duration, long maximum ){
		long value = (long) ( tempo.getPreciseQuarterValue() * duration / 60 );
		return (value < maximum ? value : maximum );
	}

	private int getRealVelocity(MidiSequenceHelper sh, TGNote note, TGTrack tgTrack, TGChannel tgChannel, int mIndex,int bIndex){
		int velocity = getHairpinVelocity(note, tgTrack);

		//Check for Hammer effect
		if(!tgChannel.isPercussionChannel()){
			MidiNoteHelper previousNote = getPreviousNote(sh, note,tgTrack,mIndex,bIndex,false);
			if(previousNote != null && (previousNote.getNote().getEffect().isHammer() || previousNote.getNote().getEffect().hasArticulation(TGArticulation.LEGATO_SLIDE))){
				velocity = Math.max(TGVelocities.MIN_VELOCITY,(velocity - 25));
			} else if (isTapped(note)) {
				velocity = Math.max(TGVelocities.MIN_VELOCITY, velocity - TAPPING_VELOCITY);
			}
		}
		if (note.getEffect().hasArticulation(TGArticulation.TENUTO)) {
			velocity += TENUTO_VELOCITY;
		}

		//Check for GhostNote effect
		if(note.getEffect().isGhostNote()){
			velocity = Math.max(TGVelocities.MIN_VELOCITY,(velocity - TGVelocities.VELOCITY_INCREMENT));
		}else if(note.getEffect().isAccentuatedNote()){
			velocity = Math.max(TGVelocities.MIN_VELOCITY,(velocity + TGVelocities.VELOCITY_INCREMENT));
		}else if(note.getEffect().isHeavyAccentuatedNote()){
			velocity = Math.max(TGVelocities.MIN_VELOCITY,(velocity + (TGVelocities.VELOCITY_INCREMENT * 2)));
		}

		return ((velocity > 127)?127:velocity);
	}

	/**
	 * Velocity of a note, considering crescendo and decrescendo.
	 * Dynamics written inside the span have priority: only notes with the same dynamic as the beginning are concerned.
	 */
	private int getHairpinVelocity(TGNote note, TGTrack track) {
		TGBeat beat = note.getVoice().getBeat();
		TGSpan span = (beat.isInSpan(TGSpan.CRESCENDO) ? TGSpan.CRESCENDO : (beat.isInSpan(TGSpan.DECRESCENDO) ? TGSpan.DECRESCENDO : null));
		if (span == null) {
			return note.getVelocity();
		}
		// first beat of the span
		TGBeat first = beat;
		TGBeat previous = getAdjacentBeat(track, first, -1);
		while (!first.isSpanStart(span) && previous != null && previous.isInSpan(span)) {
			first = previous;
			previous = getAdjacentBeat(track, first, -1);
		}
		int from = getBeatVelocity(first, note.getVelocity());
		if (note.getVelocity() != from) {
			return note.getVelocity();
		}
		// first beat after the span
		TGBeat last = beat;
		TGBeat next = getAdjacentBeat(track, last, 1);
		while (next != null && next.isInSpan(span) && !next.isSpanStart(span)) {
			last = next;
			next = getAdjacentBeat(track, last, 1);
		}
		int sign = (span == TGSpan.CRESCENDO ? 1 : -1);
		int to = (next != null ? getBeatVelocity(next, from) : from);
		if ((to - from) * sign <= 0) {
			// no explicit target
			to = from + sign * HAIRPIN_DEFAULT_STEPS * TGVelocities.VELOCITY_INCREMENT;
		}
		long end = (next != null ? next.getStart() : last.getMeasure().getStart() + last.getMeasure().getLength());
		long length = end - first.getStart();
		if (length <= 0) {
			return from;
		}
		return fix((int)(from + ((to - from) * (beat.getStart() - first.getStart())) / length), TGVelocities.MIN_VELOCITY, 127);
	}

	private int getBeatVelocity(TGBeat beat, int defaultValue) {
		int velocity = -1;
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote note : beat.getVoice(v).getNotes()) {
				velocity = Math.max(velocity, note.getVelocity());
			}
		}
		return (velocity < 0 ? defaultValue : velocity);
	}

	// next or previous beat in score, does not consider repeats
	private TGBeat getAdjacentBeat(TGTrack track, TGBeat beat, int offset) {
		TGMeasure measure = beat.getMeasure();
		int index = measure.getBeats().indexOf(beat) + offset;
		while (index < 0 || index >= measure.countBeats()) {
			measure = track.getMeasure(measure.getNumber() - 1 + offset);
			if (measure == null) {
				return null;
			}
			index = (offset > 0 ? 0 : measure.countBeats() - 1);
		}
		return measure.getBeat(index);
	}

	private void addSustainPedal(MidiSequenceHelper sh, TGTrack track, int channel) {
		boolean pressed = false;
		long end = 0;
		for (MidiMeasureHelper mh : sh.getMeasureHelpers()) {
			TGMeasure measure = track.getMeasure(mh.getIndex());
			for (TGBeat beat : measure.getBeats()) {
				long tick = beat.getStart() + mh.getMove();
				boolean press = beat.isInSpan(TGSpan.SUSTAIN_PEDAL);
				if (pressed && (!press || beat.isSpanStart(TGSpan.SUSTAIN_PEDAL))) {
					sh.getSequence().addControlChange(getTick(tick), track.getNumber(), channel, MidiControllers.SUSTAIN, 0);
					pressed = false;
				}
				if (press && !pressed) {
					sh.getSequence().addControlChange(getTick(tick + PEDAL_DELAY), track.getNumber(), channel, MidiControllers.SUSTAIN, 127);
					pressed = true;
				}
			}
			end = measure.getStart() + measure.getLength() + mh.getMove();
		}
		if (pressed) {
			sh.getSequence().addControlChange(getTick(end), track.getNumber(), channel, MidiControllers.SUSTAIN, 0);
		}
	}

	/**
	 * Notes to play for a mordent or a turn: offsets (in semitones) from main note. Null if note has no such ornament.
	 * Neighbour notes belong to the scale of current key signature.
	 */
	private int[] getOrnament(TGNote note, int key) {
		TGNoteEffect effect = note.getEffect();
		int keySignature = note.getVoice().getBeat().getMeasure().getKeySignature();
		if (effect.hasArticulation(TGArticulation.UPPER_MORDENT)) {
			return new int[] {0, getNeighbour(key, keySignature, 1), 0};
		}
		if (effect.hasArticulation(TGArticulation.LOWER_MORDENT)) {
			return new int[] {0, getNeighbour(key, keySignature, -1), 0};
		}
		if (effect.hasArticulation(TGArticulation.TURN)) {
			return new int[] {getNeighbour(key, keySignature, 1), 0, getNeighbour(key, keySignature, -1), 0};
		}
		if (effect.hasArticulation(TGArticulation.INVERTED_TURN)) {
			return new int[] {getNeighbour(key, keySignature, -1), 0, getNeighbour(key, keySignature, 1), 0};
		}
		return null;
	}

	private int getNeighbour(int key, int keySignature, int direction) {
		// pitch class of the major scale: one fifth per sharp, minus one fifth per flat
		int tonic = (keySignature <= 7 ? keySignature * 7 : (keySignature - 7) * 5) % 12;
		for (int offset = direction; ; offset += direction) {
			int degree = Math.floorMod(key + offset - tonic, 12);
			if (degree == 0 || degree == 2 || degree == 4 || degree == 5 || degree == 7 || degree == 9 || degree == 11) {
				return offset;
			}
		}
	}

	private int[] getStroke(TGBeat beat, TGBeat previous, int[] stroke){
		int direction = beat.getStroke().getDirection();
		if( previous == null || !(direction == TGStroke.STROKE_NONE && previous.getStroke().getDirection() == TGStroke.STROKE_NONE)){
			if( direction == TGStroke.STROKE_NONE ){
				for( int i = 0 ; i < stroke.length ; i ++ ){
					stroke[ i ] = 0;
				}
			}else{
				int stringUseds = 0;
				int stringCount = 0;
				for( int vIndex = 0; vIndex < beat.countVoices(); vIndex ++ ){
					TGVoice voice = beat.getVoice(vIndex);
					for (int nIndex = 0; nIndex < voice.countNotes(); nIndex++) {
						TGNote note = voice.getNote(nIndex);
						if( !note.isTiedNote() ){
							stringUseds |= 0x01 << ( note.getString() - 1 );
							stringCount ++;
						}
					}
				}
				if( stringCount > 0 ){
					int strokeMove = 0;
					int strokeIncrement = beat.getStroke().getIncrementTime(beat);
					for( int i = 0 ; i < stroke.length ; i ++ ){
						int index = ( direction == TGStroke.STROKE_DOWN ? (stroke.length - 1) - i : i );
						if( (stringUseds & ( 0x01 << index ) ) != 0 ){
							stroke[ index ] = strokeMove;
							strokeMove += strokeIncrement;
						}
					}
				}
			}
		}
		return stroke;
	}

	private long applyStrokeStart( TGNote note, long start , int[] stroke){
		return (start + stroke[ note.getString() - 1 ]);
	}

	private long applyStrokeDuration( TGNote note, long duration , int[] stroke){
		return (duration > stroke[note.getString() - 1] ? (duration - stroke[ note.getString() - 1 ]) : duration );
	}

	private MidiTickHelper checkTripletFeel(TGVoice voice,int bIndex){
		long bStart = voice.getBeat().getStart();
		long bDuration =  voice.getDuration().getTime();
		if(voice.getBeat().getMeasure().getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_EIGHTH){
			if(voice.getDuration().isEqual(newDuration(TGDuration.EIGHTH))){
				//first time
				if( (bStart % TGDuration.QUARTER_TIME) == 0){
					TGVoice v = getNextBeat(voice,bIndex);
					if(v == null || ( v.getBeat().getStart() > (bStart + voice.getDuration().getTime()) || v.getDuration().isEqual(newDuration(TGDuration.EIGHTH)))  ){
						TGDuration duration = newDuration(TGDuration.EIGHTH);
						duration.getDivision().setEnters(3);
						duration.getDivision().setTimes(2);
						bDuration = (duration.getTime() * 2);
					}
				}
				//second time
				else if( (bStart % (TGDuration.QUARTER_TIME / 2)) == 0){
					TGVoice v = getPreviousBeat(voice,bIndex);
					if(v == null || ( v.getBeat().getStart() < (bStart - voice.getDuration().getTime())  || v.getDuration().isEqual(newDuration(TGDuration.EIGHTH)) )){
						TGDuration duration = newDuration(TGDuration.EIGHTH);
						duration.getDivision().setEnters(3);
						duration.getDivision().setTimes(2);
						bStart = ( (bStart - voice.getDuration().getTime()) + (duration.getTime() * 2));
						bDuration = duration.getTime();
					}
				}
			}
		}else if(voice.getBeat().getMeasure().getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_SIXTEENTH){
			if(voice.getDuration().isEqual(newDuration(TGDuration.SIXTEENTH))){
				//first time
				if( (bStart % (TGDuration.QUARTER_TIME / 2)) == 0){
					TGVoice v = getNextBeat(voice,bIndex);
					if(v == null || ( v.getBeat().getStart() > (bStart + voice.getDuration().getTime()) || v.getDuration().isEqual(newDuration(TGDuration.SIXTEENTH)))  ){
						TGDuration duration = newDuration(TGDuration.SIXTEENTH);
						duration.getDivision().setEnters(3);
						duration.getDivision().setTimes(2);
						bDuration = (duration.getTime() * 2);
					}
				}
				//second time
				else if( (bStart % (TGDuration.QUARTER_TIME / 4)) == 0){
					TGVoice v = getPreviousBeat(voice,bIndex);
					if(v == null || ( v.getBeat().getStart() < (bStart - voice.getDuration().getTime())  || v.getDuration().isEqual(newDuration(TGDuration.SIXTEENTH)) )){
						TGDuration duration = newDuration(TGDuration.SIXTEENTH);
						duration.getDivision().setEnters(3);
						duration.getDivision().setTimes(2);
						bStart = ( (bStart - voice.getDuration().getTime()) + (duration.getTime() * 2));
						bDuration = duration.getTime();
					}
				}
			}
		}
		return new MidiTickHelper(bStart, bDuration);
	}

	private TGDuration newDuration(int value){
		TGDuration duration = this.songManager.getFactory().newDuration();
		duration.setValue(value);
		return duration;
	}

	private TGVoice getPreviousBeat(TGVoice beat,int bIndex){
		TGVoice previous = null;
		for (int b = bIndex - 1; b >= 0; b--) {
			TGBeat current = beat.getBeat().getMeasure().getBeat( b );
			if(current.getStart() < beat.getBeat().getStart() && !current.getVoice(beat.getIndex()).isEmpty()){
				if(previous == null || current.getStart() > previous.getBeat().getStart()){
					previous = current.getVoice(beat.getIndex());
				}
			}
		}
		return previous;
	}

	private TGVoice getNextBeat(TGVoice beat,int bIndex){
		TGVoice next = null;
		for (int b = bIndex + 1; b < beat.getBeat().getMeasure().countBeats(); b++) {
			TGBeat current = beat.getBeat().getMeasure().getBeat( b );
			if(current.getStart() > beat.getBeat().getStart() && !current.getVoice(beat.getIndex()).isEmpty()){
				if(next == null || current.getStart() < next.getBeat().getStart()){
					next = current.getVoice(beat.getIndex());
				}
			}
		}
		return next;
	}

	/**
	 * Legato slides: pitch goes to the next note, which is not played again. There may be several ones in a row.
	 * @return duration of the whole sound, 0 if this is another kind of slide
	 */
	private long addLegatoSlides(MidiSequenceHelper sh, TGNote first, TGTrack track, TGTempo tempo, int mIndex, int bIndex, long startMove, long start, int channel, int midiVoice) {
		TGNote note = first;
		long tick = note.getVoice().getBeat().getStart() + startMove;
		long duration = 0;
		int m = mIndex;
		int b = bIndex;
		while (note.getEffect().hasArticulation(TGArticulation.LEGATO_SLIDE)) {
			MidiNoteHelper next = this.getNextNote(sh, note, track, m, b, true);
			if (next == null || !isLegatoTarget(first, next.getNote())) {
				break;
			}
			long nextTick = next.getNote().getVoice().getBeat().getStart() + next.getMeasure().getMove();
			// pitch is steady, and moves at the end
			long from = (tick + nextTick) / 2;
			int value1 = note.getValue() - first.getValue();
			int value2 = next.getNote().getValue() - first.getValue();
			int points = Math.max(1, Math.abs(value2 - value1) * 2);
			for (int i = 1; i <= points; i++) {
				float semitones = value1 + (value2 - value1) * i / (float) points;
				addBend(sh, track.getNumber(), from + (nextTick - from) * i / points, DEFAULT_BEND + Math.round(semitones * DEFAULT_BEND_SEMI_TONE * 2), channel, midiVoice, true);
			}
			this.legatoTargets.put(next.getNote(), next.getMeasure());
			while (sh.getMeasureHelper(m) != next.getMeasure()) {
				m++;
			}
			note = next.getNote();
			b = note.getVoice().getBeat().getMeasure().getBeats().indexOf(note.getVoice().getBeat());
			tick = nextTick;
			duration = tick + getRealNoteDuration(sh, track, note, tempo, note.getVoice().getDuration().getTime(), m, b) - start;
		}
		if (duration > 0) {
			addBend(sh, track.getNumber(), start + duration, DEFAULT_BEND, channel, midiVoice, true);
		}
		return duration;
	}

	/** other notes have to be played again, even at the end of a legato slide */
	private boolean isLegatoTarget(TGNote first, TGNote target) {
		TGNoteEffect effect = target.getEffect();
		return (Math.abs(target.getValue() - first.getValue()) <= MAX_BEND_SEMITONES && !target.isTiedNote() && !effect.isBend() && !effect.isTremoloBar()
				&& !effect.isTrill() && !effect.isGrace() && !effect.isTremoloPicking() && !effect.isHarmonic() && !effect.isDeadNote()
				&& !effect.isVibrato() && !effect.hasArticulation(TGArticulation.WIDE_VIBRATO)
				&& (!effect.isSlide() || effect.hasArticulation(TGArticulation.LEGATO_SLIDE))
				&& !effect.hasArticulation(TGArticulation.SLIDE_IN_ABOVE) && !effect.hasArticulation(TGArticulation.SLIDE_IN_BELOW)
				&& !effect.hasArticulation(TGArticulation.SLIDE_OUT_DOWN) && !effect.hasArticulation(TGArticulation.SLIDE_OUT_UP)
				&& target.getVoice().getBeat().getOttava() == first.getVoice().getBeat().getOttava());
	}

	private MidiNoteHelper getNextNote(MidiSequenceHelper sh, TGNote note,TGTrack track, int mIndex, int bIndex, boolean breakAtRest){
		int nextBIndex = (bIndex + 1);
		int measureCount = sh.getMeasureHelpers().size();
		for (int m = mIndex; m < measureCount; m++) {
			MidiMeasureHelper mh = sh.getMeasureHelper( m );

			TGMeasure measure = track.getMeasure( mh.getIndex() );
			int beatCount = measure.countBeats();
			for (int b = nextBIndex; b < beatCount; b++) {
				TGBeat beat = measure.getBeat( b );
				TGVoice voice = beat.getVoice( note.getVoice().getIndex() );
				if( !voice.isEmpty() ){
					int noteCount = voice.countNotes();
					for (int n = 0; n < noteCount; n++) {
						TGNote nextNote = voice.getNote( n );
						if(nextNote.getString() == note.getString()){
							return new MidiNoteHelper(mh,nextNote);
						}
					}
					if( breakAtRest ){
						return null;
					}
				}
			}
			nextBIndex = 0;
		}
		return null;
	}

	private MidiNoteHelper getPreviousNote(MidiSequenceHelper pHelper, TGNote note,TGTrack track, int mIndex, int bIndex, boolean breakAtRest){
		int nextBIndex = bIndex;
		for (int m = mIndex; m >= 0; m--) {
			MidiMeasureHelper mh = pHelper.getMeasureHelper( m );

			TGMeasure measure = track.getMeasure( mh.getIndex() );
			if( this.sHeader == -1 || this.sHeader <= measure.getNumber() ){
				nextBIndex = (nextBIndex < 0 ? measure.countBeats() : nextBIndex);
				for (int b = (nextBIndex - 1); b >= 0; b--) {
					TGBeat beat = measure.getBeat( b );
					TGVoice voice = beat.getVoice( note.getVoice().getIndex() );
					if( !voice.isEmpty() ){
						int noteCount = voice.countNotes();
						for (int n = 0; n < noteCount; n ++) {
							TGNote current = voice.getNote( n );
							if(current.getString() == note.getString()){
								return new MidiNoteHelper(mh,current);
							}
						}
						if( breakAtRest ){
							return null;
						}
					}
				}
			}
			nextBIndex = -1;
		}
		return null;
	}

	private int fix(int value, int minimum, int maximum) {
		return (value >= minimum ? value <= maximum ? value : maximum : minimum);
	}

	private int fix(int value) {
		return this.fix(value, 0, 127);
	}

	private class MidiTickHelper{
		private long start;
		private long duration;

		public MidiTickHelper(long start,long duration){
			this.start = start;
			this.duration = duration;
		}

		public long getDuration() {
			return this.duration;
		}

		public long getStart() {
			return this.start;
		}
	}

	private class MidiNoteHelper {

		private MidiMeasureHelper measure;
		private TGNote note;

		public MidiNoteHelper(MidiMeasureHelper measure, TGNote note){
			this.measure = measure;
			this.note = note;
		}

		public MidiMeasureHelper getMeasure() {
			return this.measure;
		}

		public TGNote getNote() {
			return this.note;
		}
	}

	private class MidiMeasureHelper {

		private int index;
		private long move;

		public MidiMeasureHelper(int index,long move){
			this.index = index;
			this.move = move;
		}

		public int getIndex() {
			return this.index;
		}

		public long getMove() {
			return this.move;
		}
	}

	private class MidiSequenceHelper {

		private List<MidiMeasureHelper> measureHeaderHelpers;
		private MidiSequenceHandler sequence;

		public MidiSequenceHelper(MidiSequenceHandler sequence){
			this.sequence = sequence;
			this.measureHeaderHelpers = new ArrayList<MidiMeasureHelper>();
		}

		public MidiSequenceHandler getSequence(){
			return this.sequence;
		}

		public void addMeasureHelper( MidiMeasureHelper helper ){
			this.measureHeaderHelpers.add( helper );
		}

		public List<MidiMeasureHelper> getMeasureHelpers(){
			return this.measureHeaderHelpers;
		}

		public MidiMeasureHelper getMeasureHelper( int index ){
			return this.measureHeaderHelpers.get( index );
		}

	}
}
