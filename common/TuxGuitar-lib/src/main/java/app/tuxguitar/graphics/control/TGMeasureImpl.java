// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
/*
 * Created on 26-nov-2005
 *
 * TODO To change the template for this generated file go to
 * Window - Preferences - Java - Code Style - Code Templates
 */
package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.helpers.TGAutomationCurve;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.Iterator;
import java.util.List;

import app.tuxguitar.graphics.control.painters.TGClefPainter;
import app.tuxguitar.graphics.control.painters.TGKeySignaturePainter;
import app.tuxguitar.graphics.control.painters.TGNumberPainter;
import app.tuxguitar.graphics.control.painters.TGTempoPainter;
import app.tuxguitar.graphics.control.painters.TGTripletFeelPainter;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMarker;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.ui.resource.UIColor;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.resource.UIRectangle;
import app.tuxguitar.ui.resource.UIResourceFactory;
import app.tuxguitar.util.TGMusicKeyUtils;

/**
 * @author julian
 *
 * TODO To change the template for this generated type comment go to Window - Preferences - Java - Code Style - Code Templates
 */
public class TGMeasureImpl extends TGMeasure{

	public static final int SCORE_KEY_SHARP_POSITIONS[][] = new int[][]{
		new int[] { 1 , 4, 0, 3, 6, 2 , 5 } ,
		new int[] { 3 , 6, 2, 5, 8, 4 , 7 } ,
		new int[] { 7 , 3, 6, 2, 5, 1 , 4 } ,
		new int[] { 2 , 5, 1, 4, 7, 3 , 6 } ,
	};

	public static final int SCORE_KEY_FLAT_POSITIONS[][] = new int[][]{
		new int[] { 5, 2, 6, 3, 7, 4, 8 } ,
		new int[] { 7, 4, 8, 5, 9, 6, 10 } ,
		new int[] { 4, 1, 5, 2, 6, 3, 7 } ,
		new int[] { 6, 3, 7, 4, 8, 5, 9 } ,
	};

	private static final int SELECTION_ALPHA = 18;
	private static final int MAX_TEXT_MEASURES = 4;	// a long text can cross them

	/**
	 * Espacio por defecto de la clave
	 */
	private static final int DEFAULT_CLEF_WIDTH = 16;

	private static final String[] DYNAMICS = new String[] {"ppp", "pp", "p", "mp", "mf", "f", "ff", "fff"};
	private static final float DYNAMIC_HEIGHT = 16f;
	private static final float SLUR_HEIGHT = 11f;
	private static final float DIRECTION_HEIGHT = 15f;
	private static final float FINGERING_MARGIN = 4f;

	/**
	 * Posicion X
	 */
	private float posX;
	/**
	 * Posicion Y
	 */
	private float posY;
	/**
	 * Espacio entre negras
	 */
	private float quarterSpacing;
	/**
	 * Espacio entre pulsos
	 */
	private long divisionLength;
	/**
	 * Boolean para saber si hay que pintar la clave
	 */
	private boolean paintClef = true;
	/**
	 * Boolean para saber si hay que pintar el KeySignature
	 */
	private boolean paintKeySignature = true;
	/**
	 * Compas anterior
	 */
	private TGMeasureImpl previousMeasure;
	/**
	 * Boolean para saber si el compas esta en el area de pantalla
	 */
	private boolean outOfBounds;
	
	private boolean firstOfLine;
	private boolean lastOfLine;

	private boolean compactMode;

	private float spacing;

	private TGTrackSpacing ts;

	private float maxY;

	private float minY;

	private int notEmptyVoices;

	private int notEmptyBeats;

	private float widthBeats = 0;

	private List<TGBeatGroup>[] voiceGroups;

	private TGMeasureBuffer buffer;

	private boolean bufferCreated;

	private int lyricBeatIndex;
	private float width;

	private float beatEffectVerticalSpacing;
	private float effectWidth;
	private List<Float> textRowEnds;
	private boolean text;
	private boolean chord;
	private boolean division1;
	private boolean division2;
	private boolean pickStroke;
	private boolean bend;

	private boolean[][] registeredAccidentals;

	private final Map<TGSpan, List<TGBeatRun>> spans = new EnumMap<TGSpan, List<TGBeatRun>>(TGSpan.class);
	private List<TGBeatRun> palmMutes = Collections.emptyList();
	private List<TGBeatRun> letRings = Collections.emptyList();
	private final Map<TGBeat, String> dynamics = new LinkedHashMap<TGBeat, String>();
	private int maxLeftFingerings;
	private int maxRightFingerings;

	private boolean readyToPaint;

	private boolean wasPlayingWhenLastPainted;
	private boolean wasLastWhenLastPainted;

	@SuppressWarnings("unchecked")
	public TGMeasureImpl(TGMeasureHeader header) {
		super(header);
		this.readyToPaint = false;
		this.registeredAccidentals = new boolean[11][7];
		this.voiceGroups = (List<TGBeatGroup>[]) new List<?>[TGBeat.MAX_VOICES];
		for(int v = 0 ; v < TGBeat.MAX_VOICES; v ++){
			this.voiceGroups[v] = new ArrayList<TGBeatGroup>();
		}
	}

	/**
	 * Crea los valores necesarios
	 */
	public void create(TGLayout layout) {
		this.readyToPaint = false;
		this.divisionLength = TGSongManager.getDivisionLength(getHeader());
		this.resetSpacing();
		this.autoCompleteSilences(layout.getSongManager());
		this.orderBeats(layout.getSongManager());
		this.checkCompactMode(layout);
		this.clearRegisteredAccidentals();
		this.calculateBeats(layout);
		this.calculateWidth(layout);
		this.setFirstOfLine(false);
		this.setLastOfLine(false);
	}

	/**
	 * Actualiza los valores para dibujar
	 */
	public void update(TGLayout layout) {
		this.registerBuffer(layout);
		this.updateComponents(layout);
		this.setOutOfBounds(true);
		this.setBufferCreated(false);
		this.readyToPaint = true;
	}
	public boolean getCompactMode() {
		return this.compactMode;
	}
	private void checkCompactMode(TGLayout layout){
		boolean compactMode = ( (layout.getStyle(getTrack()) & TGLayout.DISPLAY_COMPACT) != 0 );
		if(compactMode && (layout.getStyle(getTrack()) & TGLayout.DISPLAY_MULTITRACK) != 0){
			compactMode = (layout.getSong().countTracks() == 1);
		}
		this.compactMode = compactMode;
	}

	private void clearRegisteredAccidentals(){
		for( int i = 0 ; i < 11 ; i ++ ){
			for( int n = 0 ; n < 7 ; n ++ ){
				this.registeredAccidentals[i][n] = false;
			}
		}
	}

	public void calculateWidth(TGLayout layout) {
		if( this.compactMode ){
			this.width = this.widthBeats;
		}
		else {
			// nb of quarters in measure may vary (e.g. if measure is invalid)
			TGBeat lastBeat = getBeats().get(countBeats()-1);
			long lastBeatPreciseEnd = lastBeat.getPreciseStart() + layout.getSongManager().getMeasureManager().getMaximumDuration(lastBeat).getPreciseTime();
			long measurePreciseDuration = lastBeatPreciseEnd - this.getPreciseStart();
			int nbQuarters = (int) Math.ceil(((double)measurePreciseDuration) / (double)TGDuration.toPreciseTime(TGDuration.QUARTER_TIME));
			this.width = this.getMaxQuarterSpacing(layout) * nbQuarters;
			this.width += this.getMaxEffectWidth(layout);
		}

		this.width += (this.getRepeatClose() > 0) ? (20f * layout.getScale()) : 0;
		this.width *= this.getWidthScale();
		this.width += getFirstNoteSpacing(layout);
		this.width += getHeaderImpl().getLeftSpacing(layout);
		this.width += getHeaderImpl().getRightSpacing(layout);

		this.getHeaderImpl().notifyWidth(this.width);
	}

	private void calculateBeats(TGLayout layout) {
		TGChord previousChord = null;
		TGDuration minDuration = null;
		TGBeatImpl previousBeat = null;
		TGVoiceImpl[] previousVoices = new TGVoiceImpl[TGBeat.MAX_VOICES];
		TGBeatGroup[] groups = new TGBeatGroup[TGBeat.MAX_VOICES];

		int style = layout.getStyle(getTrack());
		long minimumChordLength = 0;

		boolean[] notEmptyVoicesChecked = new boolean[TGBeat.MAX_VOICES];
		boolean chordEnabled = ((style & (TGLayout.DISPLAY_CHORD_DIAGRAM | TGLayout.DISPLAY_CHORD_NAME)) != 0);
		this.widthBeats = 0;
		this.notEmptyBeats = 0;
		this.notEmptyVoices = 0;
		this.effectWidth = 0.0f;
		for(int v = 0 ; v < TGBeat.MAX_VOICES; v ++){
			this.voiceGroups[v].clear();
		}

		for (int i = 0; i < countBeats(); i++) {
			TGBeatImpl beat = (TGBeatImpl)getBeat(i);
			beat.reset();

			if(chordEnabled && beat.getChord() != null){
				if(previousChord != null){
					long length = (beat.getStart() - previousChord.getBeat().getStart());
					minimumChordLength = (minimumChordLength > 0) ? Math.min(minimumChordLength, Math.abs(length)) : length;
				}
				previousChord = beat.getChord();
			}
			boolean emptyBeat = true;
			float beatEffectWidth = 0.0f;
			for( int v = 0; v < TGBeat.MAX_VOICES; v ++){
				TGVoiceImpl voice = (TGVoiceImpl)beat.getVoice(v);
				if(!voice.isEmpty()){
					emptyBeat = false;

					voice.reset();
					if (minDuration == null || voice.getDuration().getTime() <= minDuration.getTime()) {
						minDuration = voice.getDuration();
					}
					if( !notEmptyVoicesChecked[v] ){
						notEmptyVoicesChecked[v] = true;
						this.notEmptyVoices ++;
					}

					Iterator<TGNote> it = voice.getNotes().iterator();
					while(it.hasNext()){
						TGNoteImpl note = (TGNoteImpl)it.next();
						voice.check(layout, note);
					}
					float voiceEffectWidth = voice.getEffectWidth(layout);
					if (voiceEffectWidth > beatEffectWidth) beatEffectWidth = voiceEffectWidth;

					if(!voice.isRestVoice()){
						beat.check( layout, voice.getMinNote() );
						beat.check( layout, voice.getMaxNote() );
						if( ( groups[v] == null ) || !canJoin(layout.getSongManager(),voice,previousVoices[v]) ){
							groups[v] = new TGBeatGroup(v);
							this.voiceGroups[v].add(groups[v]);
						}
						groups[v].check(layout, voice);
					}else{
						for( int v2 = 0; v2 < TGBeat.MAX_VOICES; v2 ++){
							if(v2 != voice.getIndex()){
								TGVoiceImpl voice2 = beat.getVoiceImpl(v2);
								if( !voice2.isEmpty() && voice2.getDuration().isEqual(voice.getDuration())){
									if(!voice2.isRestVoice() || !voice2.isHiddenSilence()){
										voice.setHiddenSilence(true);
										break;
									}
								}
							}
						}
					}
					makeVoice(layout, voice, previousVoices[v], groups[v], voiceEffectWidth);
					previousVoices[v] = voice;
				}
			}
			beat.setEffectWidth(beatEffectWidth);
			if (emptyBeat){
				System.out.println( "Empty Beat !!!!!! " + beat.getStart() + "  " + i);
			}
			this.effectWidth += beatEffectWidth;
			makeBeat(layout,beat,previousBeat,chordEnabled);
			previousBeat = beat;
		}
		this.getHeaderImpl().notifyEffectWidth(this.effectWidth);

		for(int v = 0; v < this.voiceGroups.length; v ++){
			Iterator<TGBeatGroup> voiceGroups = this.voiceGroups[v].iterator();
			while (voiceGroups.hasNext()) {
				TGBeatGroup group = voiceGroups.next();
				group.finish(layout,this);
			}
		}

		if(!this.compactMode) {
			this.quarterSpacing = (minDuration != null ? layout.getSpacingForQuarter(minDuration): layout.getMinimumDurationWidth());
			if(chordEnabled && minimumChordLength > 0){
				float chordWidth = (layout.getChordFretIndexSpacing() + layout.getChordStringSpacing() + (((float)getTrack().stringCount()) * layout.getChordStringSpacing()));
				float minimumSpacing = ((((float)TGDuration.QUARTER_TIME) * chordWidth) / ((float)minimumChordLength));
				this.quarterSpacing = Math.max(minimumSpacing,this.quarterSpacing);
			}
			this.getHeaderImpl().notifyQuarterSpacing(this.quarterSpacing);
		}
	}

	public boolean canJoin(TGSongManager manager,TGVoiceImpl b1,TGVoiceImpl b2){
		if( b1 == null || b2 == null || b1.isRestVoice() || b2.isRestVoice() ){
			return false;
		}

		long divisionLength = getDivisionLength();
		long preciseStart = getPreciseStart();
		long start1 = TGDuration.toTime(b1.getBeat().getPreciseStart() - preciseStart);
		long start2 = TGDuration.toTime(b2.getBeat().getPreciseStart() - preciseStart);

		if(b1.getDuration().getValue() < TGDuration.EIGHTH || b2.getDuration().getValue() < TGDuration.EIGHTH ){
			return ( start1 == start2);
		}

		long p1 = ((divisionLength + start1) / divisionLength);
		long p2 = ((divisionLength + start2) / divisionLength);

		return  (   p1 == p2  );
	}

	private void makeVoice(TGLayout layout,TGVoiceImpl voice,TGVoiceImpl previousVoice,TGBeatGroup group, float voiceEffectWidth){
		voice.setWidth(layout.getDurationWidth(voice.getDuration()) + voiceEffectWidth);
		voice.setBeatGroup( group );

		if(previousVoice != null){
			voice.setPreviousBeat(previousVoice);
			previousVoice.setNextBeat(voice);
		}
	}

	private void makeBeat(TGLayout layout,TGBeatImpl beat,TGBeatImpl previousBeat, boolean chordEnabled){
		float minimumWidth = -1;
		boolean restBeat = true;
		for(int v = 0 ; v < TGBeat.MAX_VOICES; v ++){
			TGVoiceImpl voice = beat.getVoiceImpl(v);
			if(!voice.isEmpty()){
				if( minimumWidth < 0 || voice.getWidth() < minimumWidth ){
					minimumWidth = voice.getWidth();
				}
				if( !voice.isRestVoice() ){
					restBeat = false;
				}
			}
		}

		beat.setWidth( minimumWidth );
		this.notEmptyBeats += (restBeat ? 0 : 1);
		this.widthBeats += beat.getMinimumWidth();

		if(previousBeat != null){
			beat.setPreviousBeat(previousBeat);
			previousBeat.setNextBeat(beat);

			if(chordEnabled && beat.isChordBeat() && previousBeat.isChordBeat()){
				float previousWidth = previousBeat.getMinimumWidth();
				float chordWidth = (layout.getChordFretIndexSpacing() + layout.getChordStringSpacing() + (getTrack().stringCount() * layout.getChordStringSpacing()));
				previousBeat.setWidth(Math.max(chordWidth,previousWidth));
				this.widthBeats -= previousWidth;
				this.widthBeats += previousBeat.getMinimumWidth();
			}
		}
	}

	/**
	 * Calcula si debe pintar el TimeSignature
	 */
	public void calculateMeasureChanges(TGLayout layout) {
		this.paintClef = false;
		this.paintKeySignature = false;
		this.previousMeasure = (layout.isFirstMeasure(this) ? null : (TGMeasureImpl) layout.getSongManager().getTrackManager().getPrevMeasure(this));
		if((layout.getStyle(getTrack()) & TGLayout.DISPLAY_SCORE) != 0 ){
			if(this.previousMeasure == null || getClef() != this.previousMeasure.getClef() || getClefShift() != this.previousMeasure.getClefShift()){
				this.paintClef = true;
				this.getHeaderImpl().notifyClefSpacing(calculateClefSpacing(layout));
			}
			if(this.previousMeasure == null || getKeySignature() != this.previousMeasure.getKeySignature()){
				this.paintKeySignature = true;
				this.getHeaderImpl().notifyKeySignatureSpacing(calculateKeySignatureSpacing(layout));
			}
		}
	}

	/**
	 * Calcula si hay espacios libres. y crea nuevos silencios
	 */
	private void autoCompleteSilences(TGSongManager manager){
		manager.getMeasureManager().autoCompleteSilences(this);
	}

	public void registerBuffer(TGLayout layout) {
		TGResourceBuffer buffer = layout.getResourceBuffer();

		// Measure Buffer
		this.getBuffer().register(buffer);

		// Marker Color
		String markerKey = this.getMarkerRegistryKey();
		if( this.hasMarker() ) {
			buffer.register(markerKey);
		} else if (buffer.isRegistered(markerKey)) {
			buffer.unregister(markerKey);
		}
	}

	/**
	 * Llama a update de todas las notas del compas
	 */
	private void updateComponents(TGLayout layout) {
		this.maxY = 0;
		this.minY = 0;

		float spacing = getFirstNoteSpacing(layout);
		float tmpX = spacing;
		this.effectWidth = 0.0f;
		for (TGBeat beat : getBeats()) {
			float beatEffectWidth = 0.0f;
			for (int i=0; i< beat.countVoices();i++) {
				float voiceEffectWidth = ((TGVoiceImpl)beat.getVoice(i)).getEffectWidth(layout);
				beatEffectWidth = (voiceEffectWidth > beatEffectWidth ? voiceEffectWidth : beatEffectWidth);
			}
			this.effectWidth += beatEffectWidth;
		}

		float noteEffectOffset = 0.0f;
		for (int i = 0; i < countBeats(); i++) {
			TGBeatImpl beat = (TGBeatImpl) getBeat(i);
			beat.registerBuffer(layout);
			beat.resetEffectsSpacing(layout);

			if(this.compactMode){
				beat.setPosX(tmpX);
				tmpX += beat.getMinimumWidth();
			}
			else{
				float quarterWidth = getMaxQuarterSpacing(layout) + (this.getMaxEffectWidth(layout)-this.effectWidth)/this.getTimeSignature().getQuartersInSignature();
				float x1 = (spacing + getDisplayPosition(beat.getStart(), quarterWidth));
				float minimumWidth = -1;
				for(int v = 0 ; v < beat.countVoices(); v ++){
					TGVoiceImpl voice = beat.getVoiceImpl(v);
					if(!voice.isEmpty()){
						float x2 = (spacing + getDisplayPosition(beat.getStart() + voice.getDuration().getTime(), quarterWidth));
						float width = ( x2 - x1 );
						if( minimumWidth < 0 || width < minimumWidth ){
							minimumWidth = width;
						}
						voice.setWidth( width );
					}
				}
				beat.setPosX( x1 + noteEffectOffset);
				beat.setWidth( minimumWidth );
			}

			float beatEffectWidth = 0.0f;
			for(int v = 0 ; v < beat.countVoices(); v ++){
				TGVoiceImpl voice = beat.getVoiceImpl(v);
				if(!voice.isEmpty()){
					Iterator<TGNote> notes = voice.getNotes().iterator();
					while(notes.hasNext()){
						TGNoteImpl note = (TGNoteImpl)notes.next();
						beat.updateEffectsSpacing(layout, note.getEffect());
						note.update(layout);
					}
					float voiceEffectWidth = voice.getEffectWidth(layout);
					if (!this.compactMode) {
						voice.setWidth(voice.getWidth() + voiceEffectWidth);
						if (voiceEffectWidth > beatEffectWidth) beatEffectWidth = voiceEffectWidth;
					}
					voice.update(layout);

					if(!this.division1 && (v % 2 == 0) && !voice.getDuration().getDivision().isEqual(TGDivisionType.NORMAL)){
						this.division1 = true;
					}
					if(!this.division2 && (v % 2 == 1) && !voice.getDuration().getDivision().isEqual(TGDivisionType.NORMAL)){
						this.division2 = true;
					}
					if( (layout.getStyle(getTrack()) & TGLayout.DISPLAY_SCORE) == 0 || (voice.isRestVoice() && !voice.isHiddenSilence()) ){
						if( voice.getMaxY() > this.maxY ){
							this.maxY = voice.getMaxY();
						}
						if( voice.getMinY() < this.minY ){
							this.minY = voice.getMinY();
						}
					}
				}
			}
			if (!this.compactMode) {
				beat.setWidth(beat.getMinimumWidth() + beatEffectWidth);
				noteEffectOffset += beatEffectWidth;
			}
			float bsSize = beat.getEffectsSpacing(layout);
			if( bsSize > this.beatEffectVerticalSpacing ){
				this.beatEffectVerticalSpacing = bsSize;
			}

			if(!this.chord && beat.isChordBeat()){
				this.chord = true;
			}

			if(!this.text && beat.isTextBeat()){
				this.text = true;
			}
			if(!this.pickStroke && beat.isPickStroke()) {
				this.pickStroke = true;
			}
			if (!this.bend && beat.isBend()) {
				this.bend = true;
			}
		}

		if( (layout.getStyle(getTrack()) & TGLayout.DISPLAY_SCORE) != 0){
			for(int i = 0; i < this.voiceGroups.length; i ++){
				Iterator<TGBeatGroup> groups = this.voiceGroups[i].iterator();
				while (groups.hasNext()) {
					TGBeatGroup group = groups.next();
					checkValue(layout,group.getMinNote(),group.getDirection());
					checkValue(layout,group.getMaxNote(),group.getDirection());
				}
			}
		}
		this.updateSpans(layout);
		this.updateDynamics(layout);
		this.updateFingerings(layout);
	}

	private void updateSpans(TGLayout layout) {
		this.spans.clear();
		for (TGSpan span : TGSpan.values()) {
			List<TGBeatRun> runs = TGBeatRun.find(layout, this, b -> b.isInSpan(span), b -> b.isSpanStart(span));
			if (!runs.isEmpty()) {
				this.spans.put(span, runs);
			}
		}
		this.palmMutes = new ArrayList<TGBeatRun>();
		for (String label : new String[] {"P.M.", "P.m.", "p.m."}) {
			this.palmMutes.addAll(TGBeatRun.find(layout, this, b -> label.equals(getPalmMuteLabel(b)), b -> false));
		}
		this.letRings = TGBeatRun.find(layout, this, b -> hasNote(b, n -> n.getEffect().isLetRing()), b -> false);
	}

	private static boolean hasNote(TGBeat beat, Predicate<TGNote> condition) {
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote note : beat.getVoice(v).getNotes()) {
				if (condition.test(note)) return true;
			}
		}
		return false;
	}

	/** dynamics are only displayed when they change */
	private void updateDynamics(TGLayout layout) {
		this.dynamics.clear();
		if ((layout.getStyle(getTrack()) & TGLayout.HIDE_DYNAMICS) != 0) {
			return;
		}
		int current = -1;
		for (TGMeasure measure = getTrack().getMeasure(getNumber() - 2); measure != null && current < 0; measure = getTrack().getMeasure(measure.getNumber() - 2)) {
			layout.addUpdateDependant(measure.getHeader(), getHeader());
			for (int i = measure.countBeats() - 1; i >= 0 && current < 0; i--) {
				current = getDynamic(measure.getBeat(i));
			}
		}
		if (current < 0) {
			current = getDynamicIndex(TGVelocities.DEFAULT);
		}
		for (TGBeat beat : getBeats()) {
			int dynamic = getDynamic(beat);
			if (dynamic >= 0 && dynamic != current) {
				this.dynamics.put(beat, DYNAMICS[dynamic]);
				current = dynamic;
			}
		}
	}

	private static int getDynamicIndex(int velocity) {
		int index = Math.round((velocity - TGVelocities.MIN_VELOCITY) / (float) TGVelocities.VELOCITY_INCREMENT);
		return Math.min(Math.max(index, 0), DYNAMICS.length - 1);
	}

	// loudest note, -1 if no new note is played
	private static int getDynamic(TGBeat beat) {
		int velocity = -1;
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote note : beat.getVoice(v).getNotes()) {
				if (!note.isTiedNote()) {
					velocity = Math.max(velocity, note.getVelocity());
				}
			}
		}
		return (velocity < 0 ? -1 : getDynamicIndex(velocity));
	}

	public Map<TGBeat, String> getDynamics() {
		return Collections.unmodifiableMap(this.dynamics);
	}

	public List<TGBeatRun> getSpanRuns(TGSpan span) {
		List<TGBeatRun> runs = this.spans.get(span);
		return (runs == null ? Collections.<TGBeatRun>emptyList() : runs);
	}

	private void updateFingerings(TGLayout layout) {
		this.maxLeftFingerings = 0;
		this.maxRightFingerings = 0;
		for (TGBeat beat : getBeats()) {
			this.maxLeftFingerings = Math.max(this.maxLeftFingerings, getFingers(beat, true).size());
			this.maxRightFingerings = Math.max(this.maxRightFingerings, getFingers(beat, false).size());
		}
	}

	// from first string to last one
	private static List<String> getFingers(TGBeat beat, boolean leftHand) {
		TreeMap<Integer, String> fingers = new TreeMap<Integer, String>();
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote note : beat.getVoice(v).getNotes()) {
				if (note.getFinger(leftHand) != null) {
					fingers.put(note.getString(), note.getFinger(leftHand).getLabel());
				}
			}
		}
		return new ArrayList<String>(fingers.values());
	}

	public float getDisplayPosition(long start, float quarterWidth){
		long newStart = (start - this.getStart());
		float displayPosition = 0f;
		if( newStart > 0 ){
			float position = ((float)newStart / (float)TGDuration.QUARTER_TIME);
			displayPosition = (position * quarterWidth);
		}
		return displayPosition;
	}

	// returns note accidental to display, considering key signature and preceding notes in measure
	public int getNoteAccidental(int noteValue, boolean altEnharmonic){
		if( noteValue >= 0 && noteValue < 128 ){
			int keySignature = getKeySignature();
			int noteIndex = TGMusicKeyUtils.noteIndex(noteValue, keySignature, altEnharmonic);
			int octave = TGMusicKeyUtils.noteOctave(noteValue, keySignature, altEnharmonic);
			int accidentalValue = TGMusicKeyUtils.noteAccidental(noteValue, keySignature, altEnharmonic);
			if (accidentalValue!=TGMusicKeyUtils.NONE && !this.registeredAccidentals[octave][noteIndex]) {
				this.registeredAccidentals[octave][noteIndex] = true;
				return accidentalValue;
			}
			if (accidentalValue==TGMusicKeyUtils.NONE && this.registeredAccidentals[octave][noteIndex]) {
				this.registeredAccidentals[octave][noteIndex] = false;
				return TGMusicKeyUtils.noteAlteration(noteValue, keySignature);
			}
		}
		return TGMusicKeyUtils.NONE;
	}

	private void checkValue(TGLayout layout, TGNoteImpl note, int direction){
		float y = note.getScorePosY();
		float upOffset = TGBeatGroup.getUpOffset(layout);
		float downOffset = TGBeatGroup.getDownOffset(layout);

		if(direction == TGBeatGroup.DIRECTION_UP && y > this.maxY ){
			this.maxY = y;
		}else if(direction == TGBeatGroup.DIRECTION_DOWN && (y + downOffset) > this.maxY ){
			this.maxY = (y + downOffset + 2f);
		}

		if(direction == TGBeatGroup.DIRECTION_UP && (y - upOffset) < this.minY ){
			this.minY = (y - upOffset - 2f);
		}else if(direction == TGBeatGroup.DIRECTION_DOWN && y < this.minY ){
			this.minY = y;
		}
	}

	private void resetSpacing(){
		this.text = false;
		this.chord = false;
		this.division1 = false;
		this.division2 = false;
		this.pickStroke = false;
		this.bend = false;
		this.beatEffectVerticalSpacing = 0.0f;
		this.effectWidth = 0.0f;
	}

	/** @return right side of the last measure of the line. Only the next measures are checked: a text is never longer */
	float getLineEnd(TGLayout layout) {
		TGMeasureImpl last = this;
		for (int i = 0; i < MAX_TEXT_MEASURES; i++) {
			TGMeasureImpl next = (TGMeasureImpl) getTrack().getMeasure(last.getNumber());
			if (next == null || next.getPosY() != getPosY() || next.getPosX() <= last.getPosX()) {
				break;
			}
			last = next;
		}
		return last.getPosX() + last.getWidth(layout) + last.getSpacing();
	}

	/** measures are always registered from left to right. @return number of rows used by the texts of this measure, and by the end of previous ones */
	private int updateTextRows(TGLayout layout) {
		List<Float> rows = new ArrayList<Float>();	// end of the last text of each row
		if (this.previousMeasure != null && this.previousMeasure.textRowEnds != null) {
			for (float end : this.previousMeasure.textRowEnds) {
				rows.add(end - this.previousMeasure.getWidth(layout));
			}
		}
		for (TGBeat beat : getBeats()) {
			if (beat.isTextBeat()) {
				TGTextImpl beatText = (TGTextImpl) beat.getText();
				float x = beatText.getEstimatedX(layout);
				int row = 0;
				while (row < rows.size() && rows.get(row) > x) {
					row++;
				}
				if (row == rows.size()) {
					rows.add(0f);
				}
				rows.set(row, x + beatText.getEstimatedWidth(layout));
				if (row != beatText.getRow()) {
					beatText.setRow(row);
					this.setBufferCreated(false);
				}
			}
		}
		while (!rows.isEmpty() && rows.get(rows.size() - 1) <= 0f) {
			rows.remove(rows.size() - 1);
		}
		this.textRowEnds = rows;
		return rows.size();
	}

	public void registerSpacing(TGLayout layout,TGTrackSpacing ts){
		if(layout.hasLoopMarker( this.getHeader() )){
			ts.setSize(TGTrackSpacing.POSITION_LOOP_MARKER,layout.getLoopMarkerSpacing());
		}
		if(this.hasMarker()){
			ts.setSize(TGTrackSpacing.POSITION_MARKER,layout.getMarkerSpacing());
		}
		if(this.chord){
			ts.setSize(TGTrackSpacing.POSITION_CHORD,layout.getDefaultChordSpacing());
		}
		int textRows = this.updateTextRows(layout);
		if (textRows > 0) {
			ts.setSize(TGTrackSpacing.POSITION_TEXT, textRows * layout.getTextSpacing());
		}
		if(this.getHeader().getRepeatAlternative() > 0){
			ts.setSize(TGTrackSpacing.POSITION_REPEAT_ENDING,layout.getRepeatEndingSpacing());
		}
		if(this.division1){
			ts.setSize(TGTrackSpacing.POSITION_DIVISION_TYPE_1,this.getDivisionTypeHeight(layout, 0));
		}
		if(this.division2){
			ts.setSize(TGTrackSpacing.POSITION_DIVISION_TYPE_2,this.getDivisionTypeHeight(layout, 1));
		}
		if(this.pickStroke){
			ts.setSize(TGTrackSpacing.POSITION_PICK_STROKES,layout.getPickStrokeSpacing());
		}
		if( this.beatEffectVerticalSpacing > 0 ){
			ts.setSize(TGTrackSpacing.POSITION_EFFECTS, this.beatEffectVerticalSpacing );
		}
		if (!this.getHeader().getDirections().isEmpty() || !this.getHeader().getAutomations().getItems().isEmpty() || this.isCapoDisplayed()) {
			ts.setSize(TGTrackSpacing.POSITION_DIRECTION, DIRECTION_HEIGHT * layout.getScale());
		}
		for (TGSpan span : this.spans.keySet()) {
			if (span.getOctaves() != 0) {
				ts.setSize(TGTrackSpacing.POSITION_OTTAVA, layout.getEffectSpacing() + 2f * layout.getScale());
			} else if (span == TGSpan.SLUR) {
				ts.setSize(TGTrackSpacing.POSITION_SLUR, SLUR_HEIGHT * layout.getScale());
			} else if (span == TGSpan.SUSTAIN_PEDAL) {
				ts.setSize(TGTrackSpacing.POSITION_PEDAL, layout.getEffectSpacing() + 4f * layout.getScale());
			} else {
				ts.setSize(TGTrackSpacing.POSITION_DYNAMIC, DYNAMIC_HEIGHT * layout.getScale());
			}
		}
		if (!this.dynamics.isEmpty()) {
			ts.setSize(TGTrackSpacing.POSITION_DYNAMIC, DYNAMIC_HEIGHT * layout.getScale());
		}
		if (!this.palmMutes.isEmpty()) {
			ts.setSize(TGTrackSpacing.POSITION_PALM_MUTE, layout.getEffectSpacing());
		}
		if (!this.letRings.isEmpty()) {
			ts.setSize(TGTrackSpacing.POSITION_LET_RING, layout.getEffectSpacing());
		}
		if (this.maxLeftFingerings > 0) {
			ts.setSize(TGTrackSpacing.POSITION_LEFT_FINGERING, this.maxLeftFingerings * layout.getEffectSpacing() + FINGERING_MARGIN * layout.getScale());
		}
		if (this.maxRightFingerings > 0) {
			ts.setSize(TGTrackSpacing.POSITION_RIGHT_FINGERING, this.maxRightFingerings * layout.getEffectSpacing() + FINGERING_MARGIN * layout.getScale());
		}
		if (TGNumberedNotationPainter.isEnabled(layout)) {
			ts.setSize(TGTrackSpacing.POSITION_NUMBERED, new TGNumberedNotationPainter(layout, this).getHeight());
		}
		// bends are only displayed if tab is shown
		if (this.bend && (layout.getStyle(getTrack()) & TGLayout.DISPLAY_TABLATURE) != 0 ) {
			ts.setSize(TGTrackSpacing.POSITION_BEND, layout.getBendSpacing());
		}
	}

	private void orderBeats(TGSongManager manager){
		manager.getMeasureManager().orderBeats(this);
	}

	public void paintMeasure(TGLayout layout,UIPainter painter) {
		if( this.readyToPaint ) {
			this.setOutOfBounds(false);

			boolean bufferEnabled = layout.isBufferEnabled();
			TGResourceBuffer resourceBuffer = layout.getResourceBuffer();

			UIColor background = this.isPlaying(layout) ? layout.getResources().getBackgroundColorPlaying() : layout.getResources().getBackgroundColor();
			painter.setBackground(background);

			if(!bufferEnabled || shouldRepaintBuffer(resourceBuffer, this.isPlaying(layout), layout.isLastMeasure(this))){
				UIPainter bufferPainter = painter;
				float x = (bufferEnabled ? 0 : getPosX());
				float y = (bufferEnabled ? 0 : getPosY());
				if( bufferEnabled ){
					UIResourceFactory factory = layout.getComponent().getResourceFactory();
					bufferPainter = getBuffer().createBuffer(resourceBuffer, factory, getWidth(layout) + getSpacing(), getTs().getSize(), background);
				}
				// change color of lines if measure validity is KO
				boolean measureIsValid = (layout.getSongManager().getMeasureManager().isMeasureDurationValid(this));
				paintBeatBackgrounds(layout, bufferPainter, x, y);
				layout.paintLines(getTrackImpl(), getTs(), bufferPainter, x, y, getWidth(layout) + getSpacing(), measureIsValid);
				paintTimeSignature(layout, bufferPainter, x, y);
				paintClef(layout, bufferPainter, x, y);
				paintKeySignature(layout, bufferPainter, x, y);
				paintComponents(layout, bufferPainter, x, y);
				paintDivisions(layout,bufferPainter, x, y);
				paintMarker(layout, bufferPainter, x, y);
				paintTexts(layout, bufferPainter, x, y);
				paintTempo(layout, bufferPainter, x, y);
				paintTripletFeel(layout, bufferPainter, x, y);
				paintRepeatEnding(layout, bufferPainter, x, y);
				paintLoopMarker(layout, bufferPainter, x, y);
				paintDirections(layout, bufferPainter, x, y);
				paintTempoChanges(layout, bufferPainter, x, y);
				paintSpans(layout, bufferPainter, x, y);
				paintDynamics(layout, bufferPainter, x, y);
				paintFingerings(layout, bufferPainter, x, y);
				if (TGNumberedNotationPainter.isEnabled(layout)) {
					new TGNumberedNotationPainter(layout, this).paint(bufferPainter, x + getHeaderImpl().getLeftSpacing(layout), x, x + getWidth(layout) + getSpacing() - layout.getScale(),
							y + getTs().getPosition(TGTrackSpacing.POSITION_NUMBERED), getTs().getSize(TGTrackSpacing.POSITION_NUMBERED));
				}
				
				if( bufferEnabled ){
					bufferPainter.dispose();
				}
				setBufferCreated(true);
			}
			if( bufferEnabled ){
				painter.setBackground(background);
				getBuffer().paintBuffer(resourceBuffer, painter, getPosX(), getPosY());
			}
		}
		this.wasPlayingWhenLastPainted = this.isPlaying(layout);
		this.wasLastWhenLastPainted = layout.isLastMeasure(this);
	}

	private boolean shouldRepaintBuffer(TGResourceBuffer resourceBuffer, boolean isPlaying, boolean isLast){
		return (!isBufferCreated() || getBuffer().isDisposed(resourceBuffer) || (isPlaying != this.wasPlayingWhenLastPainted)
				|| (isLast != this.wasLastWhenLastPainted));
	}

	private void paintRepeatEnding(TGLayout layout,UIPainter painter, float fromX, float fromY){
		if(getHeader().getRepeatAlternative() > 0){
			float scale = layout.getScale();
			float x1 = (fromX + getHeaderImpl().getLeftSpacing(layout) + getFirstNoteSpacing(layout));
			float x2 = (fromX + getWidth(layout) + getSpacing());
			float y1 = (fromY + getTs().getPosition(TGTrackSpacing.POSITION_REPEAT_ENDING));
			float y2 = (y1 + (layout.getRepeatEndingSpacing() * 0.75f ));
			String string = new String();
			for(int i = 0; i < 8; i ++){
				if((getHeader().getRepeatAlternative() & (1 << i)) != 0){
					string += ((string.length() > 0)?(", ") + Integer.toString(i + 1):Integer.toString(i + 1));
				}
			}
			layout.setRepeatEndingStyle(painter);
			painter.initPath();
			painter.setAntialias(false);
			painter.moveTo(x1, y2);
			painter.lineTo(x1, y1);
			painter.moveTo(x1, y1);
			painter.lineTo(x2, y1);
			painter.closePath();
			painter.drawString(string, (x1 + (5.0f * scale)), (y1 + painter.getFMTopLine() + (4f * scale)));
		}
	}

	/**
	 * Pinta las notas
	 */
	public void paintComponents(TGLayout layout,UIPainter painter, float fromX, float fromY) {
		float x = (fromX + getHeaderImpl().getLeftSpacing(layout));

		Iterator<TGBeat> it = getBeats().iterator();
		while(it.hasNext()) {
			TGBeatImpl beat = (TGBeatImpl)it.next();
			beat.paint(layout, painter, x, fromY, false);
		}

		this.paintDivisionTypes(layout, painter, x, fromY);
	}

	public void paintDivisionTypes(TGLayout layout, UIPainter painter, float fromX, float fromY){
		for(int v = 0; v < TGBeat.MAX_VOICES; v ++) {
			if((this.division1 && v % 2 == 0) || (this.division2 && v % 2 == 1)) {
				this.paintDivisionTypes(layout, painter, fromX, fromY, v);
			}
		}
	}

	public void paintDivisionTypes(TGLayout layout, UIPainter painter, float fromX, float fromY, int voiceIndex){
		this.paintDivisionTypes(layout, painter, fromX, fromY, voiceIndex, false);
		if (this.hasNestedDivision(voiceIndex % 2)) {
			this.paintDivisionTypes(layout, painter, fromX, fromY, voiceIndex, true);
		}
	}

	/** @param parity 0 for voices which have tuplets above the notes, 1 for the other ones */
	private boolean hasNestedDivision(int parity) {
		for (TGBeat beat : getBeats()) {
			for (int v = parity; v < beat.countVoices(); v += 2) {
				if (!beat.getVoice(v).isEmpty() && beat.getVoice(v).getDuration().isNested()) {
					return true;
				}
			}
		}
		return false;
	}

	private float getDivisionTypeHeight(TGLayout layout, int parity) {
		return layout.getDivisionTypeSpacing() * (this.hasNestedDivision(parity) ? 2f : 1f);
	}

	private void paintDivisionTypes(TGLayout layout, UIPainter painter, float fromX, float fromY, int voiceIndex, boolean nested) {
		float x1 = 0;
		float x2 = 0;
		long time = 0;		// sum of all notes precise duration inside the tuplet
		long shortest = 0;	// the shortest note duration inside the tuplet. Tuplets nested in this one are ignored
		TGDivisionType current = null;
		TGDivisionType currentParent = null;
		for (TGBeat tgBeat : getBeats()) {
			TGBeatImpl beat = (TGBeatImpl) tgBeat;
			TGVoiceImpl voice = beat.getVoiceImpl(voiceIndex);
			if (voice.isEmpty()) {
				continue;
			}
			TGDuration duration = voice.getDuration();
			TGDivisionType division = (!nested ? duration.getDivision() : duration.isNested() ? duration.getNestedDivision() : TGDivisionType.NORMAL);
			// end of tuplet?
			// change of time division OR tuplet effective duration is a multiple of shortest note * Enters
			// e.g. for a triolet of eighth, shortest in triolet is (2/3)*(1/8), so duration shall reach a multiple of (2/3) * (1/8) * 3 = 2*1/8 = 2 eighth
			if (current != null && (!division.isEqual(current) || (nested && !duration.getDivision().isEqual(currentParent)) || time % (current.getEnters() * shortest) == 0)) {
				this.paintDivisionType(layout, painter, current, x1, x2, fromY, voiceIndex, nested);
				current = null;
			}
			if (!division.isEqual(TGDivisionType.NORMAL)) {
				x2 = (fromX + beat.getPosX() + beat.getSpacing(layout));
				long preciseTime = duration.getPreciseTime();
				long written = (duration.isNested() && !nested ? preciseTime * duration.getNestedDivision().getEnters() / duration.getNestedDivision().getTimes() : preciseTime);
				if (current == null) {
					current = division;
					currentParent = duration.getDivision();
					x1 = x2;
					time = 0;
					shortest = written;
				}
				time += preciseTime;
				shortest = Math.min(shortest, written);
			}
		}
		// end of measure, with a tuplet already started?
		if (current != null) {
			this.paintDivisionType(layout, painter, current, x1, x2, fromY, voiceIndex, nested);
		}
	}

	public void paintDivisionType(TGLayout layout, UIPainter painter, TGDivisionType divisionType, float beatX1, float beatX2, float fromY, int voice, boolean nested) {
		layout.setDivisionTypeStyle(painter);

		String label = Integer.toString(divisionType.getEnters());
		float scale = layout.getScale();
		float labelWidth = painter.getFMWidth(label);
		float y = (fromY + getTs().getPosition(voice % 2 == 0 ? TGTrackSpacing.POSITION_DIVISION_TYPE_1 : TGTrackSpacing.POSITION_DIVISION_TYPE_2));
		// a nested tuplet is nearer to the notes
		if (voice % 2 == 0) {
			y += getTs().getSize(TGTrackSpacing.POSITION_DIVISION_TYPE_1) - (nested ? layout.getDivisionTypeSpacing() : this.getDivisionTypeHeight(layout, 0));
		} else if (!nested) {
			y += this.getDivisionTypeHeight(layout, 1) - layout.getDivisionTypeSpacing();
		}
		float yMove = ((layout.getDivisionTypeSpacing() / 2f) - scale);
		float xMove = ((((layout.getStyle(getTrack()) & TGLayout.DISPLAY_SCORE) != 0 ? layout.getScoreNoteWidth() : layout.getStringSpacing()) / 2f) + scale);
		float y1 = (y + yMove + (yMove * (voice % 2 == 0 ? 1 : -1)));
		float y2 = (y + yMove);
		float x1 = (beatX1 - xMove);
		float x2 = (beatX2 + (xMove * 2f));
		float xCenter = (x1 + ((x2 - x1) / 2f));

		if( beatX2 > beatX1 ) {
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_DRAW);
			painter.moveTo(x1, y1);
			painter.lineTo(x1, y2);
			painter.lineTo(xCenter - (labelWidth / 2f) - scale, y2);

			painter.moveTo(x2, y1);
			painter.lineTo(x2, y2);
			painter.lineTo(xCenter + (labelWidth / 2f) + scale, y2);

			painter.closePath();
		}

		painter.drawString(label, (xCenter - (labelWidth / 2f)), (y2 + painter.getFMMiddleLine()));
	}

	/**
	 * Pinta las divisiones del compas
	 */
	private void paintDivisions(TGLayout layout,UIPainter painter, float fromX, float fromY) {
		float x1 = fromX;
		float x2 = x1 + getWidth(layout);
		float y1 = 0;
		float y2 = 0;
		float offsetY = 0;
		int style = layout.getStyle(getTrack());
		boolean addInfo = false;
		//-----SCORE ------------------------------------//
		if((style & TGLayout.DISPLAY_SCORE) != 0 ){
			y1 = fromY + getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES);
			y2 = y1 + (layout.getScoreLineSpacing() * 4);
			addInfo = true;
			if( (style & TGLayout.DISPLAY_TABLATURE) != 0 && (layout.isFirstMeasure(this) || isFirstOfLine())){
				offsetY = ( fromY + getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE)) - y2;
			}
			paintDivisions(layout, painter, x1, y1, x2, y2, offsetY, addInfo );
		}
		//-----TABLATURE ------------------------------------//
		if( (style & TGLayout.DISPLAY_TABLATURE) != 0 ){
			y1 = fromY + getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE);
			y2 = y1 + (getTrack().stringCount() > 1 ? ((getTrack().stringCount() - 1 ) * layout.getStringSpacing()) : 0f);
			if( y1 == y2 ) {
				y1 -= layout.getStringSpacing();
				y2 += layout.getStringSpacing();
			}
			addInfo = ( (style & TGLayout.DISPLAY_SCORE) == 0 );
			offsetY = 0;
			paintDivisions(layout, painter, x1, y1, x2, y2, offsetY, addInfo );
		}
	}

	private void paintDivisions(TGLayout layout,UIPainter painter,float x1, float y1, float x2, float y2, float offsetY, boolean addInfo) {
		float scale = layout.getScale();
		float lineWidthSmall = layout.getLineWidth(1);
		float lineWidthBig = layout.getLineWidth(3);

		//numero de compas
		if( addInfo ){
			String number = Integer.toString(this.getNumber());
			layout.setMeasureNumberStyle(painter);
			painter.drawString(number, x1 + scale, y1 + painter.getFMBaseLine() - (2f * scale));
		}

		layout.setDivisionsStyle(painter, true);

		//principio
		if( this.isRepeatOpen() || layout.isFirstMeasure(this) ){
			painter.setLineWidth(layout.getLineWidth(0));
			painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
			painter.setAntialias(false);
			painter.addRectangle(x1, y1, lineWidthBig, (y2 + offsetY) - y1);
			painter.closePath();

			painter.setLineWidth(layout.getLineWidth(0));
			painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
			painter.setAntialias(false);
			painter.addRectangle(x1 + lineWidthBig + (2f * scale), y1, lineWidthSmall, (y2 + offsetY) - y1);
			painter.closePath();

			if( this.isRepeatOpen() ){
				float size = layout.getLineWidth(4);
				float xMove = (((lineWidthBig + scale + lineWidthSmall) + (2f * scale)) + size);
				float yMove = size;

				painter.setLineWidth(lineWidthSmall);
				painter.initPath(UIPainter.PATH_FILL);
				painter.moveTo(x1 + xMove, y1 + ((y2 - y1) / 2f) - yMove);
				painter.addCircle(x1 + xMove, y1 + ((y2 - y1) / 2f) - yMove, size);
				painter.moveTo(x1 + xMove, y1 + ((y2 - y1) / 2f) + yMove);
				painter.addCircle(x1 + xMove, y1 + ((y2 - y1) / 2f) + yMove, size);
				painter.closePath();
			}
		} else {
			painter.setLineWidth(layout.getLineWidth(0));
			painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
			painter.setAntialias(false);
			painter.moveTo(x1, y1);
			painter.lineTo(x1, (y2 + offsetY));
			painter.closePath();
		}

		//fin
		if( this.getRepeatClose() > 0 || layout.isLastMeasure(this) ){
			painter.setLineWidth(layout.getLineWidth(0));
			painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
			painter.setAntialias(false);
			painter.addRectangle((x2 + getSpacing()) - (lineWidthBig + lineWidthSmall + (2f * scale)), y1, lineWidthSmall, (y2 - y1));
			painter.closePath();

			painter.setLineWidth(layout.getLineWidth(0));
			painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
			painter.setAntialias(false);
			painter.addRectangle((x2 + getSpacing()) - lineWidthBig, y1, lineWidthBig, (y2 - y1));
			painter.closePath();

			if( this.getRepeatClose() > 0 ){
				float size = layout.getLineWidth(4);
				float xMove = (((lineWidthBig + scale + lineWidthSmall) + (2f * scale)) + size);
				float yMove = size;

				painter.setLineWidth(lineWidthSmall);
				painter.initPath(UIPainter.PATH_FILL);
				painter.moveTo((x2 - xMove) + getSpacing(), y1 + ((y2 - y1) / 2f) - yMove);
				painter.addCircle((x2 - xMove) + getSpacing(), y1 + ((y2 - y1) / 2f) - yMove, size);
				painter.moveTo((x2 - xMove) + getSpacing(), y1 + ((y2 - y1) / 2f) + yMove);
				painter.addCircle((x2 - xMove) + getSpacing(), y1 + ((y2 - y1) / 2f) + yMove, size);
				painter.closePath();
				if( addInfo ){
					layout.setDivisionsStyle(painter,false);

					String repetitions = ("x" + this.getRepeatClose());
					painter.drawString(repetitions, x2 - painter.getFMWidth(repetitions) + getSpacing() - size, y1 + painter.getFMBaseLine() - (2f * scale));
				}
			}
		} else {
			if (islastOfLine()) {
				painter.setLineWidth(layout.getLineWidth(0));
				painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
				painter.setAntialias(false);
				painter.moveTo((x2 + getSpacing())-1, y1);
				painter.lineTo((x2 + getSpacing())-1, y2);
				painter.closePath();
			}
		}

		painter.setLineWidth(lineWidthSmall);
	}

	/**
	 * Pinta la Clave
	 */
	private void paintClef(TGLayout layout, UIPainter painter,float fromX, float fromY) {
		//-----SCORE ------------------------------------//
		if((layout.getStyle(getTrack()) & TGLayout.DISPLAY_SCORE) != 0 && this.paintClef){
			float x = (fromX + getHeaderImpl().getLeftSpacing(layout));
			float y = (fromY + getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES));
			if (!this.getTrack().isPercussion()) {
				y -= getClefShift() * layout.getScoreLineSpacing() / 2f;
			}
			layout.setClefStyle(painter);
			painter.initPath(UIPainter.PATH_FILL);

			if(this.getTrack().isPercussion()) {
				TGClefPainter.paintNeutral(painter, x, y, layout.getScoreLineSpacing());
			}
			else if(this.getClef() == TGMeasure.CLEF_TREBLE){
				TGClefPainter.paintTreble(painter, x, y,layout.getScoreLineSpacing());
			}
			else if(this.getClef() == TGMeasure.CLEF_BASS){
				TGClefPainter.paintBass(painter, x, y,layout.getScoreLineSpacing());
			}
			else if(this.getClef() == TGMeasure.CLEF_TENOR){
				TGClefPainter.paintTenor(painter, x, y,layout.getScoreLineSpacing());
			}
			else if(this.getClef() == TGMeasure.CLEF_ALTO){
				TGClefPainter.paintAlto(painter, x, y,layout.getScoreLineSpacing());
			}
			painter.closePath();
		}
	}

	/**
	 * Pinta la Armadura de Clave
	 */
	/** alterations follow the clef, but stay on the staff */
	private int getKeyPosition(int position) {
		int shifted = position - getClefShift();
		while (shifted < 0) {
			shifted += 7;
		}
		while (shifted > 9) {
			shifted -= 7;
		}
		return shifted;
	}

	private void paintKeySignature(TGLayout layout,UIPainter painter, float fromX, float fromY) {
		if((layout.getStyle(getTrack()) & TGLayout.DISPLAY_SCORE) != 0 && this.paintKeySignature){
			float scale = layout.getScoreLineSpacing();
			float x = (fromX + getHeaderImpl().getLeftSpacing(layout) + getClefSpacing(layout));
			float y = (fromY + getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES));
			int clefIndex = (this.getClef() - 1);
			int currentKey = this.getKeySignature();
			int previousKey = (this.previousMeasure != null ? this.previousMeasure.getKeySignature() : 0);

			layout.setKeySignatureStyle(painter);

			//natural
			if(previousKey >= 1 && previousKey <= 7){
				int naturalFrom =  (currentKey >= 1 && currentKey <= 7) ? currentKey : 0;
				for(int i = naturalFrom; i < previousKey; i ++ ){
					float offset =  ( ( (scale / 2) * getKeyPosition(SCORE_KEY_SHARP_POSITIONS[clefIndex][i]) )  - (scale / 2) );
					painter.initPath(UIPainter.PATH_FILL);
					TGKeySignaturePainter.paintNatural(painter,x, (y +  offset  ), scale);
					painter.closePath();
					x += (scale - (scale / 4));
				}
			}
			else if(previousKey >= 8 && previousKey <= 14){
				int naturalFrom =  (currentKey >= 8 && currentKey <= 14) ? currentKey : 7;
				for(int i = naturalFrom; i < previousKey; i ++ ){
					float offset =  ( ( (scale / 2) * getKeyPosition(SCORE_KEY_FLAT_POSITIONS[clefIndex][i - 7]) )  - (scale / 2) );
					painter.initPath(UIPainter.PATH_FILL);
					TGKeySignaturePainter.paintNatural(painter,x, (y +  offset  ), scale);
					painter.closePath();
					x += (scale - (scale / 4));
				}
			}

			//sharps
			if(currentKey >= 1 && currentKey <= 7){
				for(int i = 0; i < currentKey; i ++ ){
					float offset =  ( ( (scale / 2) * getKeyPosition(SCORE_KEY_SHARP_POSITIONS[clefIndex][i]) )  - (scale / 2) );
					painter.initPath(UIPainter.PATH_FILL);
					TGKeySignaturePainter.paintSharp(painter,x, (y +  offset  ), scale);
					painter.closePath();
					x += (scale - (scale / 4));
				}
			}
			//flats
			else if(currentKey >= 8 && currentKey <= 14){
				for(int i = 7; i < currentKey; i ++ ){
					float offset =  ( ( (scale / 2) * getKeyPosition(SCORE_KEY_FLAT_POSITIONS[clefIndex][i - 7]) )  - (scale / 2) );
					painter.initPath(UIPainter.PATH_FILL);
					TGKeySignaturePainter.paintFlat(painter,x, (y +  offset  ), scale);
					painter.closePath();
					x += (scale - (scale / 4));
				}
			}
		}
	}

	private void paintTimeSignature(TGLayout layout,UIPainter painter, float fromX, float fromY){
		if(this.getHeaderImpl().shouldPaintTimeSignature()){
			int style = layout.getStyle(getTrack());
			float x = (fromX + getHeaderImpl().getLeftSpacing(layout) + getClefSpacing(layout) + getKeySignatureSpacing(layout));
			float yMiddle = 0f;
			float height = 0;
			if((style & TGLayout.DISPLAY_SCORE) != 0 ) {
				yMiddle = getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) + (getTrackImpl().getScoreHeight() / 2.0f);
				height = ((layout.getScoreLineSpacing() * 2f) - layout.getScale());
			} else if((style & TGLayout.DISPLAY_TABLATURE) != 0 ) {
				yMiddle = getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) + (getTrackImpl().getTabHeight() / 2.0f);
				height = ((layout.getStringSpacing() * 3f) / 2f);
			}

			float w1 = TGNumberPainter.getDigitsWidth(getTimeSignature().getNumerator(), height);
			float w2 = TGNumberPainter.getDigitsWidth(getTimeSignature().getDenominator().getValue(), height);
			float wMove1 = (w2 > w1 ? (w2 - w1) / 2f : 0f);
			float wMove2 = (w1 > w2 ? (w1 - w2) / 2f : 0f);

			layout.setTimeSignatureStyle(painter);
			TGNumberPainter.paintDigits(getTimeSignature().getNumerator(), painter, x + wMove1, fromY + yMiddle - height, height);
			TGNumberPainter.paintDigits(getTimeSignature().getDenominator().getValue(), painter, x + wMove2, fromY + yMiddle, height);
		}
	}

	private void paintTempo(TGLayout layout,UIPainter painter, float fromX, float fromY){
		if(this.getHeaderImpl().shouldPaintTempo()){
			float scale = 5f * layout.getScale();
			float x = (fromX + getHeaderImpl().getLeftSpacing(layout));
			float y = fromY;
			float lineSpacing = (Math.max(layout.getScoreLineSpacing() , layout.getStringSpacing()));
			int style = layout.getStyle(getTrack());
			if( (style & TGLayout.DISPLAY_SCORE) != 0 ){
				y += ( getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - lineSpacing );
			}else if( (style & TGLayout.DISPLAY_TABLATURE) != 0 ){
				y += ( getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) - (getTrack().stringCount() > 1 ? lineSpacing : (lineSpacing * 2f)));
			}

			layout.setTempoStyle(painter, false);
			float imgX = x;
			float imgY = (y - (Math.round(scale * 3.5f ) + 2));

			TGTempoPainter.paintTempo(painter, imgX, imgY, scale, getTempo().getBase(), getTempo().isDotted());

			layout.setTempoStyle(painter, true);
			String value = (" = " + getTempo().getRawValueLabel());
			float fontX = x + (Math.round( (1.75f * scale) ) + 1 );
			float fontY = (y - (0.75f * scale) + painter.getFMBaseLine());
			painter.drawString(value , fontX, fontY);
		}
	}

	private void paintTripletFeel(TGLayout layout,UIPainter painter, float fromX, float fromY){
		if(this.getHeaderImpl().shouldPaintTripletFeel()){
			float scale = (5f * layout.getScale());
			float x = (fromX + getHeaderImpl().getLeftSpacing(layout) + getHeaderImpl().getTempoSpacing(layout));
			float y = fromY;
			float lineSpacing = (Math.max(layout.getScoreLineSpacing() , layout.getStringSpacing()));
			int style = layout.getStyle(getTrack());
			if( (style & TGLayout.DISPLAY_SCORE) != 0 ){
				y += ( getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - lineSpacing );
			}else if( (style & TGLayout.DISPLAY_TABLATURE) != 0 ){
				y += ( getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) - (getTrack().stringCount() > 1 ? lineSpacing : (lineSpacing * 2f)));
			}

			layout.setTripletFeelStyle(painter, true);
			String equal = (" = ");
			float fontX = (x + (3.2f * scale));
			float fontY = (y - (0.75f * scale) + painter.getFMBaseLine());
			painter.drawString(equal, fontX , fontY);

			layout.setTripletFeelStyle(painter, false);
			float x1 = x;
			float x2 = x + ( (3.2f * scale) + painter.getFMWidth(equal));
			float y1 = y - (( (1.0f * scale) + (2.5f * scale) ) + 2);
			float y2 = y - (( (1.0f * scale) + (2.5f * scale) + (1.0f * scale)) + 2);

			if(getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_NONE && this.previousMeasure != null){
				int previous = this.previousMeasure.getTripletFeel();
				if(previous == TGMeasureHeader.TRIPLET_FEEL_EIGHTH){
					TGTripletFeelPainter.paintTripletFeel8(painter, x1, y2, scale );
					TGTripletFeelPainter.paintTripletFeelNone8(painter, x2 , y1, scale );
				}
				else if(previous == TGMeasureHeader.TRIPLET_FEEL_SIXTEENTH){
					TGTripletFeelPainter.paintTripletFeel16(painter, x1, y2, scale );
					TGTripletFeelPainter.paintTripletFeelNone16(painter, x2 , y1, scale );
				}
			}
			else if(getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_EIGHTH){
				TGTripletFeelPainter.paintTripletFeelNone8(painter, x1, y1, scale );
				TGTripletFeelPainter.paintTripletFeel8(painter, x2 , y2, scale );
			}
			else if(getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_SIXTEENTH){
				TGTripletFeelPainter.paintTripletFeelNone16(painter, x1, y1, scale );
				TGTripletFeelPainter.paintTripletFeel16(painter, x2 , y2, scale );
			}
		}
	}

	private void paintLoopMarker(TGLayout layout,UIPainter painter, float fromX, float fromY){
		if( layout.hasLoopMarker( this ) ){
			int size = Math.round( layout.getLoopMarkerSpacing() - (1f * layout.getScale()));
			if( layout.getComponent().isLoopSHeader(this.getHeader())){
				float x = (fromX + Math.round(size / 2f) );
				float y = (fromY + getTs().getPosition(TGTrackSpacing.POSITION_LOOP_MARKER));
				layout.setLoopSMarkerStyle(painter);
				paintLoopMarker(painter, x, y, size);
			}
			if( layout.getComponent().isLoopEHeader(this.getHeader())){
				float x = (fromX + getWidth(layout) + getSpacing() - size );
				float y = (fromY + getTs().getPosition(TGTrackSpacing.POSITION_LOOP_MARKER));
				layout.setLoopEMarkerStyle(painter);
				paintLoopMarker(painter, x, y, size);
			}
		}
	}

	private void paintLoopMarker(UIPainter painter, float x, float y, float size){
		painter.initPath( UIPainter.PATH_FILL );
		painter.addRectangle(x, y, size, size);
		painter.closePath();
	}

	private void paintMarker(TGLayout layout, UIPainter painter, float fromX, float fromY){
		if( this.hasMarker() ){
			float x = (fromX + getHeaderImpl().getLeftSpacing(layout) + getFirstNoteSpacing(layout));
			float y = (fromY + getTs().getPosition(TGTrackSpacing.POSITION_MARKER));

			layout.setMarkerStyle(painter, getMarkerColor(layout.getResourceBuffer(), layout.getComponent().getResourceFactory()));
			painter.drawString(getMarker().getTitle(), x, y);
		}
	}

	private void paintTexts(TGLayout layout,UIPainter painter, float fromX, float fromY){
		Iterator<TGBeat> it = getBeats().iterator();
		while(it.hasNext()){
			TGBeat beat = it.next();
			if( beat.isTextBeat() ){
				TGTextImpl text = (TGTextImpl)beat.getText();
				text.paint(layout, painter,(fromX + getHeaderImpl().getLeftSpacing(layout) ),fromY);
			}
		}
		// end of long texts which started before
		TGMeasure other = getTrack().getMeasure(getNumber() - 2);
		for (int i = 0; i < MAX_TEXT_MEASURES && other != null; i++) {
			TGMeasureImpl measure = (TGMeasureImpl) other;
			if (measure.getPosY() != getPosY() || measure.getTs() == null) {
				break;
			}
			layout.addUpdateDependant(measure.getHeader(), getHeader());
			for (TGBeat beat : measure.getBeats()) {
				if (beat.isTextBeat()) {
					((TGTextImpl) beat.getText()).paint(layout, painter, fromX + measure.getPosX() - getPosX() + measure.getHeaderImpl().getLeftSpacing(layout), fromY);
				}
			}
			other = getTrack().getMeasure(measure.getNumber() - 2);
		}
	}

	private boolean isCapoDisplayed() {
		return (getNumber() == 1 && getTrack().getCapo() > 0 && !getTrack().isPercussion());
	}

	private void paintDirections(TGLayout layout, UIPainter painter, float fromX, float fromY) {
		float scale = layout.getScale();
		float y = fromY + getTs().getPosition(TGTrackSpacing.POSITION_DIRECTION);
		float x = fromX + getHeaderImpl().getLeftSpacing(layout);
		float right = fromX + getWidth(layout) + getSpacing() - 4f * scale;
		layout.setTextStyle(painter);
		float yText = y + painter.getFMTopLine() + 3f * scale;
		if (this.isCapoDisplayed()) {
			String text = "Capo " + getTrack().getCapo();
			painter.drawString(text, x, yText);
			x += painter.getFMWidth(text) + 8f * scale;
		}
		// from right to left: jump, then fine or coda
		List<TGDirection> directions = new ArrayList<TGDirection>(getHeader().getDirections());
		Collections.reverse(directions);
		for (TGDirection direction : directions) {
			layout.setTextStyle(painter);
			if (direction.isSign()) {
				TGSymbolPainter.paintSign(layout, painter, direction, x, y);
			} else {
				String text = TGSymbolPainter.getLabel(direction);
				right -= painter.getFMWidth(text);
				painter.drawString(text, right, yText);
				right -= 8f * scale;
			}
		}
	}

	/** tempo changes inside measure, and gradual changes */
	private void paintTempoChanges(TGLayout layout, UIPainter painter, float fromX, float fromY) {
		if (this.getHeader().getAutomations().getItems().isEmpty()) {
			return;
		}
		float scale = layout.getScale();
		float y = fromY + getTs().getPosition(TGTrackSpacing.POSITION_DIRECTION);
		TGAutomationCurve curve = TGAutomationCurve.forTempo(getHeader().getSong());
		// after segno, coda and capo
		float minimumX = fromX;
		for (TGDirection direction : getHeader().getDirections()) {
			if (direction.isSign()) {
				boolean twice = (direction == TGDirection.SEGNO_SEGNO || direction == TGDirection.DOUBLE_CODA);
				minimumX = fromX + getHeaderImpl().getLeftSpacing(layout) + (twice ? 32f : 18f) * scale;
			}
		}
		if (this.isCapoDisplayed()) {
			layout.setTextStyle(painter);
			minimumX = Math.max(minimumX, fromX + getHeaderImpl().getLeftSpacing(layout)) + painter.getFMWidth("Capo " + getTrack().getCapo()) + 8f * scale;
		}
		for (TGAutomation automation : this.getHeader().getAutomations().getItems()) {
			if (automation.getPosition() >= getLength()) {
				continue;
			}
			float x = Math.max(minimumX, fromX + getTimeX(layout, getStart() + automation.getPosition()));
			if (automation.getPosition() > 0) {
				float noteScale = 3.5f * scale;
				layout.setTempoStyle(painter, false);
				TGTempoPainter.paintTempo(painter, x, y + scale, noteScale, TGDuration.QUARTER, false);
				x += 2f * noteScale;
				layout.setTextStyle(painter);
				String text = "= " + TGTempo.formatValue(automation.getValue());
				painter.drawString(text, x, y + painter.getFMTopLine() + 3f * scale);
				x += painter.getFMWidth(text) + 6f * scale;
			}
			Double next = curve.getNextValue(getStart() + automation.getPosition());
			if (automation.isGradual() && next != null) {
				double value = curve.getValue(getStart() + automation.getPosition());
				layout.setTextStyle(painter);
				String text = (next < value ? "rit." : "accel.");
				painter.drawString(text, x, y + painter.getFMTopLine() + 3f * scale);
				x += painter.getFMWidth(text) + 6f * scale;
			}
			minimumX = x;
		}
	}

	private float getTimeX(TGLayout layout, long time) {
		float x1 = getHeaderImpl().getLeftSpacing(layout);
		long time1 = getStart();
		for (TGBeat beat : getBeats()) {
			float x = getBeatX(layout, (TGBeatImpl) beat);
			if (beat.getStart() >= time) {
				return (beat.getStart() == time1 ? x : x1 + (x - x1) * (time - time1) / (beat.getStart() - time1));
			}
			x1 = x;
			time1 = beat.getStart();
		}
		float x2 = getWidth(layout) + getSpacing();
		return x1 + (x2 - x1) * (time - time1) / Math.max(1, getStart() + getLength() - time1);
	}

	// horizontal position of a beat, relative to the measure
	private float getBeatX(TGLayout layout, TGBeatImpl beat) {
		return getHeaderImpl().getLeftSpacing(layout) + beat.getPosX() + beat.getSpacing(layout);
	}

	// right limit of a run
	private float getRunEndX(TGLayout layout, TGBeatRun run) {
		float right = getWidth(layout) + getSpacing();
		if (!run.isEnded()) {
			return right;
		}
		int next = getBeats().indexOf(run.getLast()) + 1;
		return (next < countBeats() ? getBeatX(layout, (TGBeatImpl) getBeat(next)) : right) - 4f * layout.getScale();
	}

	/** beats highlighted by user */
	private void paintBeatBackgrounds(TGLayout layout, UIPainter painter, float fromX, float fromY) {
		float left = 6f * layout.getScale();
		float right = getWidth(layout) + getSpacing();
		for (int i = 0; i < countBeats(); i++) {
			TGBeatImpl beat = (TGBeatImpl) getBeat(i);
			if (beat.getBackgroundColor() != null) {
				float x1 = getBeatX(layout, beat) - left;
				float x2 = (i + 1 < countBeats() ? getBeatX(layout, (TGBeatImpl) getBeat(i + 1)) - left : right);
				layout.fillBackground(painter, new UIRectangle(fromX + x1, fromY, x2 - x1, getTs().getSize()), beat.getBackgroundColor());
			}
		}
	}

	/** gradations of palm mute, the first one is the strongest. @return null if there is none in this beat */
	private static String getPalmMuteLabel(TGBeat beat) {
		for (int v = 0; v < beat.countVoices(); v++) {
			for (TGNote note : beat.getVoice(v).getNotes()) {
				if (note.getEffect().isPalmMute()) {
					return (note.getEffect().hasArticulation(TGArticulation.PALM_MUTE_LIGHT) ? "p.m." : note.getEffect().hasArticulation(TGArticulation.PALM_MUTE_MEDIUM) ? "P.m." : "P.M.");
				}
			}
		}
		return null;
	}

	private void paintSpans(TGLayout layout, UIPainter painter, float fromX, float fromY) {
		float scale = layout.getScale();
		for (Map.Entry<TGSpan, List<TGBeatRun>> entry : this.spans.entrySet()) {
			TGSpan span = entry.getKey();
			for (TGBeatRun run : entry.getValue()) {
				float x1 = fromX + (run.isStarted() ? getBeatX(layout, run.getFirst()) : 0f);
				float x2 = fromX + getRunEndX(layout, run);
				if (span.getOctaves() != 0) {
					float y = fromY + getTs().getPosition(TGTrackSpacing.POSITION_OTTAVA);
					paintDashedSpan(layout, painter, span.getCode(), run, x1, x2, y, (span.getOctaves() > 0 ? 6f : -6f));
				} else if (span == TGSpan.SLUR) {
					paintSlur(layout, painter, run, x1, (run.isEnded() ? fromX + getBeatX(layout, run.getLast()) + 6f * scale : x2), fromY);
				} else if (span == TGSpan.SUSTAIN_PEDAL) {
					paintPedal(layout, painter, run, x1, x2, fromY + getTs().getPosition(TGTrackSpacing.POSITION_PEDAL));
				} else {
					paintHairpin(layout, painter, span, run, x1, x2, fromY);
				}
			}
		}
		for (TGBeatRun run : this.palmMutes) {
			paintDashedSpan(layout, painter, getPalmMuteLabel(run.getFirst()), run, fromX + (run.isStarted() ? getBeatX(layout, run.getFirst()) : 0f), fromX + getRunEndX(layout, run),
					fromY + getTs().getPosition(TGTrackSpacing.POSITION_PALM_MUTE), 5f);
		}
		for (TGBeatRun run : this.letRings) {
			paintDashedSpan(layout, painter, "let ring", run, fromX + (run.isStarted() ? getBeatX(layout, run.getFirst()) : 0f), fromX + getRunEndX(layout, run),
					fromY + getTs().getPosition(TGTrackSpacing.POSITION_LET_RING), 5f);
		}
	}

	/** label, followed by a dashed line, ended by a hook */
	private void paintDashedSpan(TGLayout layout, UIPainter painter, String label, TGBeatRun run, float x1, float x2, float y, float hookHeight) {
		float scale = layout.getScale();
		float yLine = y + 4f * scale;
		float x = x1;
		layout.setOfflineEffectStyle(painter);
		if (run.isStarted()) {
			painter.drawString(label, x1, y + painter.getFMTopLine() + 2f * scale);
			x += painter.getFMWidth(label) + 3f * scale;
			if (run.isEnded() && run.getFirst() == run.getLast()) {
				return;	// only one beat: label is enough
			}
		}
		painter.setLineWidth(layout.getLineWidth(0));
		painter.initPath();
		while (x < x2) {
			painter.moveTo(x, yLine);
			painter.lineTo(Math.min(x + 4f * scale, x2), yLine);
			x += 7f * scale;
		}
		if (run.isEnded()) {
			painter.moveTo(x2, yLine);
			painter.lineTo(x2, yLine + hookHeight * scale);
		}
		painter.closePath();
	}

	private void paintPedal(TGLayout layout, UIPainter painter, TGBeatRun run, float x1, float x2, float y) {
		float scale = layout.getScale();
		float yLine = y + 9f * scale;
		float x = x1;
		layout.setOfflineEffectStyle(painter);
		if (run.isStarted()) {
			painter.drawString("Ped.", x1, y + painter.getFMTopLine() + 3f * scale);
			x += painter.getFMWidth("Ped.") + 3f * scale;
		}
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath();
		if (x < x2) {
			painter.moveTo(x, yLine);
			painter.lineTo(x2, yLine);
		}
		if (run.isEnded()) {
			painter.moveTo(x2, yLine);
			painter.lineTo(x2, yLine - 6f * scale);
		}
		painter.closePath();
	}

	private void paintHairpin(TGLayout layout, UIPainter painter, TGSpan span, TGBeatRun run, float x1, float x2, float fromY) {
		float scale = layout.getScale();
		float yCenter = fromY + getTs().getPosition(TGTrackSpacing.POSITION_DYNAMIC) + (DYNAMIC_HEIGHT / 2f) * scale;
		float from = x1;
		if (this.dynamics.containsKey(run.getFirst())) {
			// leave some space for dynamic
			layout.setDynamicStyle(painter);
			from += painter.getFMWidth(this.dynamics.get(run.getFirst())) + 3f * scale;
		}
		float p1 = run.getProgress(run.isStarted() ? run.getFirst().getStart() : getStart(), false);
		float p2 = run.getProgress(TGBeatRun.getEnd(run.getLast()), false);
		if (span == TGSpan.DECRESCENDO) {
			p1 = 1f - p1;
			p2 = 1f - p2;
		}
		float height = 4.5f * scale;
		layout.setOfflineEffectStyle(painter);
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath();
		painter.moveTo(from, yCenter - p1 * height);
		painter.lineTo(x2, yCenter - p2 * height);
		painter.moveTo(from, yCenter + p1 * height);
		painter.lineTo(x2, yCenter + p2 * height);
		painter.closePath();
	}

	private void paintSlur(TGLayout layout, UIPainter painter, TGBeatRun run, float x1, float x2, float fromY) {
		float scale = layout.getScale();
		float yBottom = fromY + getTs().getPosition(TGTrackSpacing.POSITION_SLUR) + (SLUR_HEIGHT - 1f) * scale;
		float p1 = run.getProgress(run.isStarted() ? run.getFirst().getStart() : getStart(), true);
		float p2 = run.getProgress(run.isEnded() ? run.getLast().getStart() : getStart() + getLength(), true);
		int steps = 16;
		layout.setOfflineEffectStyle(painter);
		painter.setBackground(layout.getDarkColor(layout.getResources().getScoreNoteColor()));
		painter.setLineWidth(layout.getLineWidth(0));
		painter.initPath(UIPainter.PATH_FILL);
		for (int i = 0; i <= 2 * steps; i++) {
			// upper side from left to right, then lower side from right to left
			float ratio = (i <= steps ? i : 2 * steps - i) / (float) steps;
			float progress = p1 + (p2 - p1) * ratio;
			float height = 4f * progress * (1f - progress) * (SLUR_HEIGHT - 3f) * scale;
			float thickness = (i <= steps ? 4f * progress * (1f - progress) * 1.5f * scale : 0f);
			float x = x1 + (x2 - x1) * ratio;
			if (i == 0) {
				painter.moveTo(x, yBottom - height - thickness);
			} else {
				painter.lineTo(x, yBottom - height - thickness);
			}
		}
		painter.closePath();
	}

	private void paintDynamics(TGLayout layout, UIPainter painter, float fromX, float fromY) {
		if (!this.dynamics.isEmpty()) {
			layout.setDynamicStyle(painter);
			float y = fromY + getTs().getPosition(TGTrackSpacing.POSITION_DYNAMIC) + (DYNAMIC_HEIGHT / 2f) * layout.getScale() + painter.getFMMiddleLine();
			for (Map.Entry<TGBeat, String> entry : this.dynamics.entrySet()) {
				painter.drawString(entry.getValue(), fromX + getBeatX(layout, (TGBeatImpl) entry.getKey()), y);
			}
		}
	}

	private void paintFingerings(TGLayout layout, UIPainter painter, float fromX, float fromY) {
		for (boolean leftHand : new boolean[] {true, false}) {
			if ((leftHand ? this.maxLeftFingerings : this.maxRightFingerings) > 0) {
				int position = (leftHand ? TGTrackSpacing.POSITION_LEFT_FINGERING : TGTrackSpacing.POSITION_RIGHT_FINGERING);
				float bottom = fromY + getTs().getPosition(position) + getTs().getSize(position) - FINGERING_MARGIN * layout.getScale();
				layout.setOfflineEffectStyle(painter);
				for (TGBeat beat : getBeats()) {
					List<String> fingers = getFingers(beat, leftHand);
					float y = bottom - fingers.size() * layout.getEffectSpacing();
					for (String finger : fingers) {
						painter.drawString(finger, fromX + getBeatX(layout, (TGBeatImpl) beat), y + painter.getFMTopLine() + 2f * layout.getScale());
						y += layout.getEffectSpacing();
					}
				}
			}
		}
	}

	// returns vertical position of measure, only y data is relevant
	public UIRectangle getVerticalPosition(TGLayout layout){
		float y1 = getPosY();
		float y2 = y1;
		int style = layout.getStyle(getTrack());
		if( (style & (TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE)) == (TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE) ){
			y1 += (getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - layout.getScoreLineSpacing());
			y2 += (getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) + getTrackImpl().getTabHeight() + layout.getStringSpacing());
		}else if( (style & TGLayout.DISPLAY_SCORE) != 0 ){
			y1 += (getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - layout.getScoreLineSpacing());
			y2 += (getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) + (layout.getScoreLineSpacing() * 5));
		} else if( (style & TGLayout.DISPLAY_TABLATURE) != 0 ){
			y1 += (getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) - layout.getStringSpacing());
			y2 += (getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) + getTrackImpl().getTabHeight() + layout.getStringSpacing());
		}
		return new UIRectangle(0,y1,0,y2-y1);
	}

	/**
	 * Retorna true si se esta reproduciendo y la posicion del player esta en este compas.
	 */
	public boolean isPlaying(TGLayout layout){
		return layout.getComponent().isRunning(this);
	}

	private float getWidthScale() {
		return this.getHeader().getWidthPercent() / (float) TGMeasureHeader.DEFAULT_WIDTH_PERCENT;
	}

	/** @return percentage to use, so that the end of the measure is moved */
	public int getWidthPercentAfterMove(TGLayout layout, float move) {
		float padding = getFirstNoteSpacing(layout) + getHeaderImpl().getLeftSpacing(layout) + getHeaderImpl().getRightSpacing(layout);
		float width = Math.max(1f, this.getWidth(layout) - padding);
		return Math.round(this.getHeader().getWidthPercent() * (width + move) / width);
	}

	public float getBeatSpacing(TGLayout layout, TGBeatImpl beat){
		float bMargin = getFirstNoteSpacing(layout);
		float mPadding = (bMargin + getHeaderImpl().getLeftSpacing(layout) + getHeaderImpl().getRightSpacing(layout));
		float mWidth = (this.getWidth(layout) - mPadding);
		float mWidthWithSpacing = (mWidth + getSpacing());
		float minimumDurationWidth = layout.getMinimumDurationWidth();
		if( mWidthWithSpacing < minimumDurationWidth ) {
			mWidthWithSpacing = minimumDurationWidth;
		}

		float beatX = (beat.getPosX() - bMargin);
		// positions are the ones of the default width
		float moveX = (mWidthWithSpacing * beatX * this.getWidthScale() / mWidth);

		return (moveX - beatX);
	}

	public boolean hasTrack(int number){
		return (getTrack().getNumber() == number);
	}

	/**
	 * Retorna el ancho del Compas
	 */
	public float getWidth(TGLayout layout) {
		return ((layout.getStyle(getTrack()) & TGLayout.DISPLAY_MULTITRACK) != 0 ?this.getHeaderImpl().getMaxWidth():this.width);
	}

	private float calculateClefSpacing(TGLayout layout) {
		return (Math.round(DEFAULT_CLEF_WIDTH * layout.getScale()) + Math.round(layout.getClefSpacing()));
	}

	private float calculateKeySignatureSpacing(TGLayout layout){
		float spacing = 0;
		if( this.paintKeySignature) {
			if( this.getKeySignature() <= 7){
				spacing += Math.round( ( 6f * layout.getScale() ) * this.getKeySignature() ) ;
			}else{
				spacing += Math.round( ( 6f * layout.getScale() ) * (this.getKeySignature() - 7) ) ;
			}
			if( this.previousMeasure != null ){
				if(this.previousMeasure.getKeySignature() <= 7){
					spacing += Math.round( ( 6f * layout.getScale() ) * this.previousMeasure.getKeySignature() ) ;
				}else{
					spacing += Math.round( ( 6f * layout.getScale() ) * (this.previousMeasure.getKeySignature() - 7) ) ;
				}
			}
			if( spacing > 0 ) {
				spacing += layout.getKeySignatureSpacing();
			}
		}
		return spacing;
	}

	public float getFirstNoteSpacing(TGLayout layout){
		return getHeaderImpl().getFirstNoteSpacing(layout,this);
	}

	public float getClefSpacing(TGLayout layout){
		return getHeaderImpl().getClefSpacing(layout, this);
	}

	public float getKeySignatureSpacing(TGLayout layout){
		return getHeaderImpl().getKeySignatureSpacing(layout, this);
	}

	public long getDivisionLength(){
		return this.divisionLength;
	}

	public boolean isBufferCreated() {
		return this.bufferCreated;
	}

	public void setBufferCreated(boolean bufferCreated) {
		this.bufferCreated = bufferCreated;
	}

	/**
	 * Retorna la posicion X dentro del compas
	 */
	public float getPosX() {
		return this.posX;
	}

	/**
	 * Asigna la posicion X dentro del compas
	 */
	public void setPosX(float posX) {
		this.posX = posX;
	}

	/**
	 * Retorna la posicion Y dentro del compas
	 */
	public float getPosY() {
		return this.posY;
	}

	/**
	 * Asigna la posicion Y dentro del compas
	 */
	public void setPosY(float posY) {
		this.posY = posY;
	}

	/**
	 * Retorna el spacing de negras
	 */
	private float getMaxQuarterSpacing(TGLayout layout){
		return (((layout.getStyle(getTrack()) & TGLayout.DISPLAY_MULTITRACK) != 0)?getHeaderImpl().getMaxQuarterSpacing():this.quarterSpacing);
	}

	private float getMaxEffectWidth(TGLayout layout){
		return (((layout.getStyle(getTrack()) & TGLayout.DISPLAY_MULTITRACK) != 0)?getHeaderImpl().getMaxEffectWidth():this.effectWidth);
	}

	public TGMeasureHeaderImpl getHeaderImpl(){
		return (TGMeasureHeaderImpl)super.getHeader();
	}

	public float getSpacing() {
		return this.spacing;
	}

	public void setSpacing(float spacing) {
		if(spacing != this.spacing){
			setBufferCreated(false);
		}
		this.spacing = spacing;
	}

	public boolean isOutOfBounds() {
		return this.outOfBounds;
	}

	public void setOutOfBounds(boolean outOfBounds) {
		this.outOfBounds = outOfBounds;
	}

	public boolean isFirstOfLine() {
		return this.firstOfLine;
	}

	public void setFirstOfLine(boolean firstOfLine) {
		this.firstOfLine = firstOfLine;
	}

	public boolean islastOfLine() {
		return this.lastOfLine;
	}

	public void setLastOfLine(boolean lastOfLine) {
		this.lastOfLine = lastOfLine;
	}

	public TGTrackImpl getTrackImpl(){
		return (TGTrackImpl)super.getTrack();
	}

	public TGTrackSpacing getTs() {
		return this.ts;
	}

	public void setTs(TGTrackSpacing ts) {
		if(getTs() == null){
			setBufferCreated(false);
		}else if(getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) != ts.getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES)){
			setBufferCreated(false);
		}else if(getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) != ts.getPosition(TGTrackSpacing.POSITION_TABLATURE)){
			setBufferCreated(false);
		}else if(!getTs().isEqual(ts)){
			setBufferCreated(false);
		}
		this.ts = ts;
	}

	public float getMaxY() {
		return this.maxY;
	}

	public float getMinY() {
		return this.minY;
	}

	public int getNotEmptyBeats(){
		return this.notEmptyBeats;
	}

	public int getNotEmptyVoices(){
		return this.notEmptyVoices;
	}

	public int getLyricBeatIndex() {
		return this.lyricBeatIndex;
	}

	public void setLyricBeatIndex(int lyricBeatIndex) {
		this.lyricBeatIndex = lyricBeatIndex;
	}

	public boolean isPaintClef() {
		return this.paintClef;
	}

	public boolean isPaintKeySignature() {
		return this.paintKeySignature;
	}

	public TGMeasureBuffer getBuffer(){
		if( this.buffer == null ){
			this.buffer = new TGMeasureBuffer();
		}
		return this.buffer;
	}

	public TGMeasureImpl getPreviousMeasure() {
		return this.previousMeasure;
	}

	public String getMarkerRegistryKey() {
		return (TGMarker.class.getName() + "-" + this.getHeader().getNumber());
	}

	public UIColor getMarkerColor(TGResourceBuffer buffer, UIResourceFactory factory){
		String resourceKey = this.getMarkerRegistryKey();
		TGMarker m = getMarker();
		UIColor markerColor = buffer.getResource(resourceKey);
		if( markerColor != null && !markerColor.isDisposed() ){
			if( markerColor.getRed() != m.getColor().getR() || markerColor.getGreen() != m.getColor().getG() || markerColor.getBlue() != m.getColor().getB() ){
				buffer.disposeResource(resourceKey);
			}
		}
		if( markerColor == null || markerColor.isDisposed() ){
			markerColor = factory.createColor(m.getColor().getR(), m.getColor().getG(), m.getColor().getB());

			buffer.setResource(resourceKey, markerColor);
		}
		return markerColor;
	}
	public void paintInternalSelection(TGLayout layout, UIPainter painter, TGBeat from, TGBeat to) {
		float x = getBeatLeftEdge(layout, (TGBeatImpl) from);
		float y = getTopEdge(layout);
		float width = getBeatRightEdge(layout, (TGBeatImpl) to) - x;
		float height = getBottomEdge(layout) - y;

		for (int style : new int[] {UIPainter.PATH_FILL, UIPainter.PATH_DRAW}) {
			initSelectionPath(layout, painter, style);
			painter.setAlpha(style == UIPainter.PATH_FILL ? SELECTION_ALPHA : 255);
			painter.addRectangle(x, y, width, height);
			painter.closePath();
		}
	}

	public void paintSelectionStart(TGLayout layout, UIPainter painter, TGBeat from) {
		float x1 = getBeatLeftEdge(layout, (TGBeatImpl) from);
		float x2 = getRightEdge(layout);
		float y1 = getTopEdge(layout);
		float y2 = getBottomEdge(layout);

		initSelectionPath(layout, painter, UIPainter.PATH_FILL);
		painter.setAlpha(SELECTION_ALPHA);
		painter.addRectangle(x1, y1, x2 - x1, y2 - y1);
		painter.closePath();

		initSelectionPath(layout, painter, UIPainter.PATH_DRAW);
		painter.setAlpha(255);
		painter.moveTo(x2, y2);
		painter.lineTo(x1, y2);
		painter.lineTo(x1, y1);
		painter.lineTo(x2, y1);
		painter.closePath();
	}

	private float getBeatLeftEdge(TGLayout layout, TGBeatImpl beat) {
		return getPosX() + beat.getPosX() + beat.getSpacing(layout) + getHeaderImpl().getLeftSpacing(layout) * .5f;
	}

	public void paintSelectionEnd(TGLayout layout, UIPainter painter, TGBeat to) {
		float x1 = getPosX();
		float x2 = getBeatRightEdge(layout, (TGBeatImpl) to);
		float y1 = getTopEdge(layout);
		float y2 = getBottomEdge(layout);

		initSelectionPath(layout, painter, UIPainter.PATH_FILL);
		painter.setAlpha(SELECTION_ALPHA);
		painter.addRectangle(x1, y1, x2 - x1, y2 - y1);
		painter.closePath();

		initSelectionPath(layout, painter, UIPainter.PATH_DRAW);
		painter.setAlpha(255);
		painter.moveTo(x1, y2);
		painter.lineTo(x2, y2);
		painter.lineTo(x2, y1);
		painter.lineTo(x1, y1);
		painter.closePath();
	}

	private float getBeatRightEdge(TGLayout layout, TGBeatImpl beat) {
		return getPosX() + beat.getPosX() + beat.getSpacing(layout) + beat.getMinimumWidth() + getHeaderImpl().getLeftSpacing(layout) * .5f;
	}

	public void paintFullSelection(TGLayout layout, UIPainter painter) {
		float x1 = getPosX();
		float x2 = getRightEdge(layout);
		float y1 = getTopEdge(layout);
		float y2 = getBottomEdge(layout);

		initSelectionPath(layout, painter, UIPainter.PATH_FILL);
		painter.setAlpha(SELECTION_ALPHA);
		painter.addRectangle(x1, y1, x2 - x1, y2 - y1);
		painter.closePath();

		initSelectionPath(layout, painter, UIPainter.PATH_DRAW);
		painter.setAlpha(255);
		painter.moveTo(x1, y1);
		painter.lineTo(x2, y1);
		painter.moveTo(x1, y2);
		painter.lineTo(x2, y2);
		painter.closePath();
	}

	private void initSelectionPath(TGLayout layout, UIPainter painter, int style) {
		float scale = layout.getScale();
		painter.setLineWidth(1f * scale);
		painter.setForeground(layout.getResources().getSelectionColor());
		painter.setBackground(layout.getResources().getSelectionColor());
		painter.initPath(style);
		painter.setAntialias(false);
	}

	private float getRightEdge(TGLayout layout) {
		return getPosX() + getWidth(layout) + getSpacing();
	}

	private float getTopEdge(TGLayout layout) {
		int style = layout.getStyle(getTrack());
		if ((style & (TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE)) == (TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE)) {
			return getPosY() + (getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - layout.getScoreLineSpacing());
		} else if ((style & TGLayout.DISPLAY_SCORE) != 0) {
			return getPosY() + (getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) - layout.getScoreLineSpacing());
		} else if ((style & TGLayout.DISPLAY_TABLATURE) != 0) {
			return getPosY() + (getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) - layout.getStringSpacing());
		}
		return getPosY();
	}

	private float getBottomEdge(TGLayout layout) {
		int style = layout.getStyle(getTrack());
		if ((style & (TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE)) == (TGLayout.DISPLAY_SCORE | TGLayout.DISPLAY_TABLATURE)) {
			return getPosY() + (getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) + getTrackImpl().getTabHeight() + layout.getStringSpacing());
		} else if ((style & TGLayout.DISPLAY_SCORE) != 0) {
			return getPosY() + (getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES) + (layout.getScoreLineSpacing() * 5));
		} else if ((style & TGLayout.DISPLAY_TABLATURE) != 0) {
			return getPosY() + (getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) + getTrackImpl().getTabHeight() + layout.getStringSpacing());
		}
		return getPosY();
	}

	public boolean isLineBreak() {
		return getHeaderImpl().isLineBreak();
	}
}
