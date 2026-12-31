// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.song.managers;

import app.tuxguitar.util.TGMusicKeyUtils;
import app.tuxguitar.song.models.TGBeat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.helpers.TGMeasureError;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGColor;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMarker;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGMessagesManager;

public class TGSongManager {

	public static final short MAX_CHANNELS = 16;

	private static final TGColor DEFAULT_TRACK_COLOR = TGColor.newColor(224, 96, 96);
	private static final float GOLDEN_RATIO = 0.618034f;
	private static final int FIRST_BASS = 32;
	private static final int LAST_BASS = 39;
	private static final int VIOLIN = 40;
	private static final int VIOLA = 41;
	private static final int CELLO = 42;
	private static final int CONTRABASS = 43;
	private static final int BANJO = 105;

	public static final int[][] DEFAULT_TUNING_VALUES = {
		{43,38,33,28},
		{43,38,33,28,23},
		{64,59,55,50,45,40},
		{64,59,55,50,45,40,35},
	};

	private TGFactory factory;
	private TGTrackManager trackManager;
	private TGMeasureManager measureManager;
	private boolean freeEditionMode;

	public TGSongManager(){
		this(new TGFactory());
	}

	public TGSongManager(TGFactory factory){
		this.factory = factory;
	}

	public TGFactory getFactory(){
		return this.factory;
	}

	public void setFactory(TGFactory factory){
		this.factory = factory;
	}

	public TGTrackManager getTrackManager(){
		if(this.trackManager == null){
			this.trackManager = new TGTrackManager(this);
		}
		return this.trackManager;
	}

	public TGMeasureManager getMeasureManager(){
		if(this.measureManager == null){
			this.measureManager = new TGMeasureManager(this);
		}
		return this.measureManager;
	}

	public void toggleFreeEditionMode() {
		this.freeEditionMode = !this.freeEditionMode;
	}
	
	public void setFreeEditionMode(boolean newMode) {
		this.freeEditionMode = newMode;
	}
	
	public boolean isFreeEditionMode(TGMeasure measure) {
		return (this.freeEditionMode || !getMeasureManager().isMeasureDurationValid(measure));
	}
	
	public List<TGMeasureError> getMeasureErrors(TGSong song) {
		TGMeasureManager measureManager = getMeasureManager();
		List<TGMeasureError> list = new ArrayList<TGMeasureError>();
		Iterator<TGTrack> itTrack = song.getTracks();
		while (itTrack.hasNext()) {
			Iterator<TGMeasure> itMeasure = itTrack.next().getMeasures();
			while (itMeasure.hasNext()) {
				List<TGMeasureError> measureErrors = measureManager.getMeasureErrors(itMeasure.next());
				list.addAll(measureErrors);
			}
		}
		return list;
	}
	
	// major error present in song?
	public boolean hasMajorError(TGSong song) {
		for (TGMeasureError err : this.getMeasureErrors(song)) {
			if (err.getErrorType() == TGMeasureError.TYPE_VOICE_DURATION_ERROR) {
				return true;
			}
		}
		return false;
	}

	
	// duration of one measure for all tracks OK?
	public boolean areAllMeasuresValid(TGSong song, TGMeasureHeader header) {
		boolean OK = true;
		Iterator<TGTrack> tracks = song.getTracks();
		while (tracks.hasNext()) {
			TGTrack track = tracks.next();
			OK &= getMeasureManager().isMeasureDurationValid(track.getMeasure(header.getNumber()-1));
		}
		return OK;
	}
	

	public void setProperties(TGSong song, String name,String artist,String album,String author,String date,String copyright,String writer,String transcriber,String comments){
		song.setName(name);
		song.setArtist(artist);
		song.setAlbum(album);
		song.setAuthor(author);
		song.setDate(date);
		song.setCopyright(copyright);
		song.setWriter(writer);
		song.setTranscriber(transcriber);
		song.setComments(comments);
	}

	public void clearSong(TGSong song){
		song.clear();
	}

	public void fillSong(TGSong song){
		TGChannel channel = getFactory().newChannel();
		channel.setChannelId(1);
		channel.setName(createDefaultChannelName(song, channel));

		TGMeasureHeader header = getFactory().newHeader();
		header.setNumber(1);
		header.setStart(TGDuration.QUARTER_TIME);
		header.getTimeSignature().setNumerator(4);
		header.getTimeSignature().getDenominator().setValue(TGDuration.QUARTER);

		TGTrack track = getFactory().newTrack();
		track.setNumber(1);
		track.setName(getDefaultTrackName(track));
		track.setChannelId(channel.getChannelId());
		track.setStrings(createDefaultInstrumentStrings());
		track.addMeasure(getFactory().newMeasure(header));
		track.getColor().copyFrom(DEFAULT_TRACK_COLOR);

		song.addChannel(channel);
		song.addMeasureHeader(header);
		song.addTrack(track);
	}

	public TGSong newSong(){
		TGSong song = getFactory().newSong();

		this.fillSong(song);

		return song;
	}

	public void copySongFrom(TGSong song, TGSong from){
		song.copyFrom(getFactory(), from);
	}

	public TGChannel createChannel(){
		return getFactory().newChannel();
	}

	public TGChannel addChannel(TGSong tgSong){
		TGChannel tgChannel = addChannel(tgSong, createChannel());
		tgChannel.setName(this.createDefaultChannelName(tgSong, tgChannel));
		return tgChannel;
	}

	public TGChannel addChannel(TGSong song, TGChannel tgChannel){
		if( tgChannel != null ){
			if( tgChannel.getChannelId() <= 0 ){
				tgChannel.setChannelId( getNextChannelId(song) );
			}
			song.addChannel(tgChannel);
		}
		return tgChannel;
	}

	public TGChannel addPercussionChannel(TGSong tgSong){
		TGChannel tgChannel = addChannel(tgSong, createChannel());
		tgChannel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
		tgChannel.setProgram(TGChannel.DEFAULT_PERCUSSION_PROGRAM);
		tgChannel.setName(this.createChannelNameFromProgram(tgSong, tgChannel));
		return tgChannel;
	}

	public void removeChannel(TGSong song, TGChannel channel){
		if( channel != null ){
			song.removeChannel(channel);
		}
	}

	public void removeAllChannels(TGSong song){
		while( song.countChannels() > 0 ){
			removeChannel(song, song.getChannel(0) );
		}
	}

	public TGChannel getChannel(TGSong song, int channelId){
		Iterator<TGChannel> it = song.getChannels();
		while( it.hasNext() ){
			TGChannel channel = it.next();
			if( channel.getChannelId() == channelId ){
				return channel;
			}
		}
		return null;
	}

	public List<TGChannel> getChannels(TGSong song){
		List<TGChannel> channels = new ArrayList<TGChannel>();

		Iterator<TGChannel> it = song.getChannels();
		while( it.hasNext() ){
			channels.add(it.next());
		}

		return channels;
	}

	public List<TGChannel> findChannelsByName(TGSong song, String name){
		List<TGChannel> channels = new ArrayList<TGChannel>();

		Iterator<TGChannel> it = song.getChannels();
		while( it.hasNext() ){
			TGChannel channel = it.next();
			if( channel.getName().equals(name) ) {
				channels.add(channel);
			}
		}

		return channels;
	}

	public int getNextChannelId(TGSong song){
		int maximumId = 0;

		Iterator<TGChannel> it = song.getChannels();
		while( it.hasNext() ){
			TGChannel channel = it.next();
			if( maximumId < channel.getChannelId() ){
				maximumId = channel.getChannelId();
			}
		}

		return (maximumId + 1);
	}

	public TGChannel updateChannel(TGSong song, TGChannel source){
		TGChannel channel = getChannel(song, source.getChannelId());
		if( channel != null ){
			channel.copyFrom(getFactory(), source);
		}
		return channel;
	}

	public boolean isPercussionChannel(TGSong song, int channelId ){
		TGChannel channel = getChannel(song, channelId);
		if( channel != null ){
			return channel.isPercussionChannel();
		}
		return false;
	}

	public boolean isAnyPercussionChannel(TGSong song){
		Iterator<TGChannel> it = song.getChannels();
		while( it.hasNext() ){
			TGChannel channel = it.next();
			if( channel.isPercussionChannel() ){
				return true;
			}
		}
		return false;
	}

	public boolean isAnyTrackConnectedToChannel(TGSong song, int channelId ){
		Iterator<TGTrack> it = song.getTracks();
		while( it.hasNext() ){
			TGTrack track = it.next();
			if( track.getChannelId() == channelId ){
				return true;
			}
		}
		return false;
	}

	public void ensurePercussionChannel(TGSong song) {
		if(!this.isAnyPercussionChannel(song)) {
			this.addPercussionChannel(song);
		}
	}

	public String createChannelName(TGSong song, TGChannel channel, String prefix) {
		int number = 0;

		String unusedName = null;
		while( unusedName == null ) {
			number ++;
			String name = (prefix + " " + number);
			if( this.findChannelsByName(song, name).isEmpty() ) {
				unusedName = name;
			}
		}
		return unusedName;
	}

	public String createDefaultChannelName(TGSong song, TGChannel channel) {
		return this.createChannelName(song, channel, TGMessagesManager.getProperty("file.save.default-name"));
	}

	public String createChannelNameFromProgram(TGSong song, TGChannel channel) {
		if( channel.isPercussionChannel() ) {
			return this.createChannelName(song, channel, TGMessagesManager.getProperty("instrument.drumkit"));
		}
		if( channel.getProgram() >= 0 && channel.getProgram() < TGMessagesManager.getMidiInstrumentsNumber() ) {
			return this.createChannelName(song, channel, TGMessagesManager.getMidiInstrument(channel.getProgram()).getName());
		}
		return this.createDefaultChannelName(song, channel);
	}

	// -------------------------------------------------------------- //

	private TGTrack createTrack(TGSong song){
		TGTrack tgTrack = getFactory().newTrack();
		tgTrack.setNumber(getNextTrackNumber(song));
		tgTrack.setName(getDefaultTrackName(tgTrack));

		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			TGMeasure measure = getFactory().newMeasure(header);
			tgTrack.addMeasure(measure);
		}
		tgTrack.setStrings(createDefaultInstrumentStrings());
		tgTrack.getColor().copyFrom(getTrackColor(song, song.countTracks()));

		return tgTrack;
	}

	public TGTrack addTrack(TGSong song){
		if( song.isEmpty() ){
			this.fillSong(song);
			return getLastTrack(song);
		}
		TGChannel tgChannel = addChannel(song);
		tgChannel.setName(createChannelNameFromProgram(song, tgChannel));

		TGTrack tgTrack = createTrack(song);
		tgTrack.setChannelId(tgChannel.getChannelId());
		addTrack(song, tgTrack);
		return tgTrack;
	}

	public void addTrack(TGSong song, TGTrack trackToAdd){
		this.orderTracks(song);
		int addIndex = -1;
		for(int i = 0;i < song.countTracks();i++){
			TGTrack track = song.getTrack(i);
			if( addIndex == -1 && track.getNumber() == trackToAdd.getNumber() ){
				addIndex = i;
			}
			if( addIndex >= 0 ){
				track.setNumber(track.getNumber() + 1);
			}
		}
		if( addIndex < 0 ){
			addIndex = song.countTracks();
		}
		song.addTrack(addIndex,trackToAdd);
	}

	public void removeTrack(TGSong song, TGTrack track){
		removeTrack(song, track.getNumber());
	}

	public void removeTrack(TGSong song, int number){
		int nextNumber = number;
		TGTrack trackToRemove = null;
		orderTracks(song);
		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack currTrack = it.next();
			if(trackToRemove == null && currTrack.getNumber() == nextNumber){
				trackToRemove = currTrack;
			}else if(currTrack.getNumber() == (nextNumber + 1)){
				currTrack.setNumber(nextNumber);
				nextNumber ++;
			}

		}
		song.removeTrack(trackToRemove);
	}

	private void orderTracks(TGSong song){
		for(int i = 0;i < song.countTracks();i++){
			TGTrack minTrack = null;
			for(int trackIdx = i;trackIdx < song.countTracks();trackIdx++){
				TGTrack track = song.getTrack(trackIdx);
				if(minTrack == null || track.getNumber() < minTrack.getNumber()){
					minTrack = track;
				}
			}
			song.moveTrack(i,minTrack);
		}
	}

	public TGTrack getTrack(TGSong song, int number){
		TGTrack track = null;
		for (int i = 0; i < song.countTracks(); i++) {
			TGTrack currTrack = song.getTrack(i);
			if(currTrack.getNumber() == number){
				track = currTrack;
				break;
			}
		}
		return track;
	}

	public TGTrack getFirstTrack(TGSong song){
		TGTrack track = null;
		if(!song.isEmpty()){
			track = song.getTrack(0);
		}
		return track;
	}

	public TGTrack getLastTrack(TGSong song){
		TGTrack track = null;
		if(!song.isEmpty()){
			track = song.getTrack(song.countTracks() - 1);
		}
		return track;
	}

	public int getNextTrackNumber(TGSong song){
		return (song.countTracks() + 1);
	}

	public String getDefaultTrackName(TGTrack tgTrack){
		if( tgTrack != null && tgTrack.getNumber() > 0 ){
			return new String(TGMessagesManager.getProperty("track") + " " + tgTrack.getNumber());
		}
		return new String();
	}

	public TGTrack cloneTrack(TGSong song, TGTrack track){
		TGTrack clone = track.clone(getFactory(),song);
		clone.setNumber(getNextTrackNumber(song));
		addTrack(song, clone);
		return clone;
	}

	public boolean moveTrackUp(TGSong song, TGTrack track){
		if(track.getNumber() > 1){
			TGTrack prevTrack = getTrack(song, track.getNumber() - 1);
			prevTrack.setNumber(prevTrack.getNumber() + 1);
			track.setNumber(track.getNumber() - 1);
			orderTracks(song);
			return true;
		}
		return false;
	}

	public boolean moveTrackDown(TGSong song, TGTrack track){
		if(track.getNumber() < song.countTracks()){
			TGTrack nextTrack = getTrack(song, track.getNumber() + 1);
			nextTrack.setNumber(nextTrack.getNumber() - 1);
			track.setNumber(track.getNumber() + 1);
			orderTracks(song);
			return true;
		}
		return false;
	}

	public void changeTimeSignature(TGSong song, TGMeasureHeader header,TGTimeSignature timeSignature,boolean toEnd){
		boolean movedNextHeader = false;
		//asigno el nuevo ritmo
		header.getTimeSignature().copyFrom(timeSignature);
		autoCompleteSilences(song, header);

		long nextStart = header.getStart() + header.getLength();
		List<TGMeasureHeader> measures = getMeasureHeadersBeforeEnd(song, header.getStart() + 1);
		Iterator<TGMeasureHeader> it = measures.iterator();
		while(it.hasNext()){
			TGMeasureHeader nextHeader = it.next();
			long theMove = nextStart - nextHeader.getStart();
			if (!this.freeEditionMode || areAllMeasuresValid(song, header)) {
				moveMeasureHeader(nextHeader,theMove,0);
				movedNextHeader = true;
			}
			if(toEnd){
				nextHeader.getTimeSignature().copyFrom(timeSignature);
			}
			nextStart = nextHeader.getStart() + nextHeader.getLength();
		}
		if (this.freeEditionMode) {
			if (movedNextHeader) {
				updatePreciseStart(song, header.getPreciseStart());
			}
		} else {
			moveOutOfBoundsBeatsToNewMeasure(song, header.getStart());
		}
	}

	/** same as above, but notes never go to another measure: missing time is filled with rests, notes out of the measure are removed */
	public void changeTimeSignatureOfMeasures(TGSong song, TGMeasureHeader first, TGTimeSignature timeSignature, int count) {
		int firstNumber = first.getNumber();
		long nextStart = first.getPreciseStart();
		for (int number = firstNumber; number <= song.countMeasureHeaders(); number++) {
			TGMeasureHeader header = song.getMeasureHeader(number - 1);
			long move = nextStart - header.getPreciseStart();
			header.setPreciseStart(nextStart);
			boolean modified = (number < firstNumber + count);
			if (modified) {
				header.getTimeSignature().copyFrom(timeSignature);
			}
			for (int t = 0; t < song.countTracks(); t++) {
				TGMeasure measure = song.getTrack(t).getMeasure(number - 1);
				for (TGBeat beat : measure.getBeats()) {
					beat.setPreciseStart(beat.getPreciseStart() + move);
				}
				if (modified) {
					getMeasureManager().cutVoicesOutOfTime(measure);
					getMeasureManager().autoCompleteSilences(measure);
				}
			}
			nextStart += header.getPreciseLength();
		}
	}

	/** first color is chosen by the user or by default, others are as different as possible with the same brightness */
	public static TGColor getTrackColor(TGSong song, int index) {
		TGColor first = (song != null && song.countTracks() > 0 ? song.getTrack(0).getColor() : DEFAULT_TRACK_COLOR);
		if (index == 0) {
			return TGColor.newColor(first.getR(), first.getG(), first.getB());
		}
		float[] hsb = toHueSaturationBrightness(first);
		float hue = (hsb[0] + index * GOLDEN_RATIO) % 1f;
		// grey and black have no hue
		return fromHueSaturationBrightness(hue, Math.min(Math.max(hsb[1], 0.35f), 0.75f), Math.max(hsb[2], 0.7f));
	}

	private static float[] toHueSaturationBrightness(TGColor color) {
		float max = Math.max(color.getR(), Math.max(color.getG(), color.getB()));
		float range = max - Math.min(color.getR(), Math.min(color.getG(), color.getB()));
		float hue = 0f;
		if (range > 0) {
			if (max == color.getR()) {
				hue = (color.getG() - color.getB()) / range;
			} else if (max == color.getG()) {
				hue = 2f + (color.getB() - color.getR()) / range;
			} else {
				hue = 4f + (color.getR() - color.getG()) / range;
			}
		}
		return new float[] {((hue + 6f) % 6f) / 6f, (max == 0 ? 0f : range / max), max / 255f};
	}

	private static TGColor fromHueSaturationBrightness(float hue, float saturation, float brightness) {
		int[] values = new int[3];
		for (int i = 0; i < values.length; i++) {
			float position = (hue * 6f + new float[] {5f, 3f, 1f}[i]) % 6f;
			float distance = Math.max(0f, Math.min(1f, Math.min(position, 4f - position)));
			values[i] = Math.round(255f * brightness * (1f - saturation * distance));
		}
		return TGColor.newColor(values[0], values[1], values[2]);
	}

	/** strings and clef are the usual ones for this instrument. @param percussion program is ignored */
	public TGTrack addTrack(TGSong song, int program, boolean percussion, String name) {
		TGTrack track = addTrack(song);
		TGChannel channel = getChannel(song, track.getChannelId());
		if (percussion) {
			channel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
			channel.setProgram(TGChannel.DEFAULT_PERCUSSION_PROGRAM);
			track.setStrings(createPercussionStrings(track.stringCount()));
		} else {
			channel.setProgram((short) program);
			int[] tuning = getDefaultTuning(program);
			if (tuning != null) {
				track.setStrings(createStrings(tuning.length, new int[][] {tuning}));
			}
			if (program >= FIRST_BASS && program <= LAST_BASS || program == CELLO || program == CONTRABASS) {
				getTrackManager().changeClef(track, track.getMeasure(0), TGMeasure.CLEF_BASS, true);
			} else if (program == VIOLA) {
				getTrackManager().changeClef(track, track.getMeasure(0), TGMeasure.CLEF_ALTO, true);
			}
		}
		channel.setName(percussion ? createDefaultChannelName(song, channel) : createChannelNameFromProgram(song, channel));
		if (name != null && !name.trim().isEmpty()) {
			track.setName(name.trim());
			channel.setName(name.trim());
		}
		return track;
	}

	/** @return null for the default tuning */
	private static int[] getDefaultTuning(int program) {
		if (program >= FIRST_BASS && program <= LAST_BASS || program == CONTRABASS) return DEFAULT_TUNING_VALUES[0];
		if (program == VIOLIN) return new int[] {76, 69, 62, 55};
		if (program == VIOLA) return new int[] {69, 62, 55, 48};
		if (program == CELLO) return new int[] {57, 50, 43, 36};
		if (program == BANJO) return new int[] {62, 59, 55, 50, 67};
		return null;
	}

	/** changes the tuning of all instruments: frets are the same, but sound is higher or lower */
	public void changeTuning(TGSong song, int semitones) {
		for (int t = 0; t < song.countTracks(); t++) {
			TGTrack track = song.getTrack(t);
			if (!track.isPercussion()) {
				for (TGString string : track.getStrings()) {
					string.setValue(Math.min(Math.max(string.getValue() + semitones, TGMusicKeyUtils.MIN_MIDI_NOTE), TGMusicKeyUtils.MAX_MIDI_NOTE));
				}
			}
		}
	}

	public void moveOutOfBoundsBeatsToNewMeasure(TGSong song, long start){
		Iterator<TGTrack> it = song.getTracks();
		while( it.hasNext() ){
			TGTrack track = it.next();
			getTrackManager().moveOutOfBoundsBeatsToNewMeasure(track, start);
		}
	}

	public void changeTripletFeel(TGSong song, TGMeasureHeader header,int tripletFeel,boolean toEnd){
		//asigno el nuevo tripletFeel
		header.setTripletFeel(tripletFeel);

		if(toEnd){
			List<TGMeasureHeader> measures = getMeasureHeadersBeforeEnd(song ,header.getStart() + 1);
			Iterator<TGMeasureHeader> it = measures.iterator();
			while(it.hasNext()){
				TGMeasureHeader nextHeader = it.next();
				nextHeader.setTripletFeel(tripletFeel);
			}
		}
	}

	public void changeTempos(TGSong song, TGMeasureHeader header,TGTempo tempo,boolean toEnd){
		TGTempo oldTempo = header.getTempo().clone(getFactory());
		Iterator<TGMeasureHeader> it = getMeasureHeadersAfter(song, header.getNumber() - 1).iterator();
		while(it.hasNext()){
			TGMeasureHeader nextHeader = it.next();
			if(toEnd || nextHeader.getTempo().isEqual(oldTempo)){
				changeTempo(nextHeader,tempo);
			}else{
				break;
			}
		}
	}

	public void changeTempo(TGMeasureHeader header,TGTempo tempo){
		header.getTempo().copyFrom(tempo);
	}

	public void changeOpenRepeat(TGSong song, long start){
		TGMeasureHeader header = getMeasureHeaderAt(song, start);
		header.setRepeatOpen(!header.isRepeatOpen());
	}

	public void changeCloseRepeat(TGSong song, long start, int repeatClose){
		TGMeasureHeader header = getMeasureHeaderAt(song, start);
		header.setRepeatClose(repeatClose);
	}

	public void changeAlternativeRepeat(TGSong song, long start,int repeatAlternative){
		TGMeasureHeader header = getMeasureHeaderAt(song, start);
		header.setRepeatAlternative(repeatAlternative);
	}

	public TGMeasureHeader addNewMeasureBeforeEnd(TGSong song){
		TGMeasureHeader lastHeader = getLastMeasureHeader(song);
		TGMeasureHeader header = getFactory().newHeader();
		header.setNumber((lastHeader.getNumber() + 1));
		header.setStart((lastHeader.getStart() + lastHeader.getLength()));
		header.setRepeatOpen(false);
		header.setRepeatClose(0);
		header.setTripletFeel(lastHeader.getTripletFeel());
		header.getTimeSignature().copyFrom(lastHeader.getTimeSignature());
		header.getTempo().copyFrom(lastHeader.getTempo());
		song.addMeasureHeader(header);

		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getTrackManager().addNewMeasureBeforeEnd(track,header);
		}
		return header;
	}

	public void addNewMeasure(TGSong song, int number){
		//Obtengo un clon para el nuevo Header.
		TGMeasureHeader header = null;
		if(number == 1){
			header = getMeasureHeader(song, number).clone(getFactory());
		}else{
			header = getMeasureHeader(song, (number - 1)).clone(getFactory());
			header.setStart(header.getStart() + header.getLength());
			header.setNumber(header.getNumber() + 1);
			header.setLineBreak(false);
		}
		header.setWidthPercent(TGMeasureHeader.DEFAULT_WIDTH_PERCENT);
		header.getSyncPoints().clear();
		header.setMarker(null);
		header.setRepeatOpen(false);
		header.setRepeatAlternative(0);
		header.setRepeatClose(0);

		//Si hay Headers siguientes los muevo
		TGMeasureHeader nextHeader = getMeasureHeader(song, number);
		if(nextHeader != null){
			moveMeasureHeaders(song, getMeasureHeadersBeforeEnd(song, nextHeader.getStart()),header.getLength(),1,true);
		}

		//Agrego el header a la lista
		addMeasureHeader(song, (header.getNumber() - 1) ,header);

		//Agrego los compases en todas las pistas
		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getTrackManager().addNewMeasure(track,header);
		}
	}

	public void copyTrackFrom(TGSong song, TGTrack track, TGTrack from){
		while( song.countMeasureHeaders() < from.countMeasures() ){
			this.addNewMeasureBeforeEnd(song);
		}
		while( song.countMeasureHeaders() > from.countMeasures() ){
			this.removeLastMeasureHeader(song);
		}

		track.copyFrom(getFactory(), song, from);
	}

	public TGMeasureHeader getFirstMeasureHeader(TGSong song){
		TGMeasureHeader firstHeader = null;
		for(int i = 0;i < song.countMeasureHeaders();i++){
			TGMeasureHeader currHeader = song.getMeasureHeader(i);
			if(firstHeader == null || (currHeader.getStart() < firstHeader.getStart())){
				firstHeader = currHeader;
			}
		}
		return firstHeader;
	}

	public TGMeasureHeader getLastMeasureHeader(TGSong song){
		int lastIndex = song.countMeasureHeaders() - 1;
		return song.getMeasureHeader(lastIndex);
	}

	public TGMeasureHeader getPrevMeasureHeader(TGSong song, TGMeasureHeader header){
		int prevIndex = header.getNumber() - 1;
		if(prevIndex > 0){
			return song.getMeasureHeader(prevIndex - 1);
		}
		return null;
	}

	public TGMeasureHeader getNextMeasureHeader(TGSong song, TGMeasureHeader header){
		int nextIndex = header.getNumber();
		if(nextIndex < song.countMeasureHeaders()){
			return song.getMeasureHeader(nextIndex);
		}
		return null;
	}

	public TGMeasureHeader getMeasureHeaderAt(TGSong song, long start){
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			long measureStart = header.getStart();
			long measureLength = header.getLength();
			if(start >= measureStart && start < measureStart + measureLength){
				return header;
			}
		}
		return null;
	}

	public TGMeasureHeader getMeasureHeader(TGSong song, int number){
		for (int i = 0; i < song.countMeasureHeaders(); i++) {
			TGMeasureHeader header = song.getMeasureHeader(i);
			if(header.getNumber() == number){
				return header;
			}
		}
		return null;
	}

	public int getMeasureHeaderIndex(TGSong song, TGMeasureHeader mh){
		for (int i = 0; i < song.countMeasureHeaders(); i++) {
			TGMeasureHeader header = song.getMeasureHeader(i);
			if(header.getNumber() == mh.getNumber()){
				return i;
			}
		}
		return -1;
	}

	/**
	 * Retorna Todos los desde Start hasta el final del compas
	 */
	public List<TGMeasureHeader> getMeasureHeadersBeforeEnd(TGSong song, long fromStart) {
		List<TGMeasureHeader> headers = new ArrayList<TGMeasureHeader>();
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if (header.getStart() >= fromStart) {
				headers.add(header);
			}
		}
		return headers;
	}

	/**
	 * Retorna Todos los desde Start hasta el final del compas
	 */
	public List<TGMeasureHeader> getMeasureHeadersAfter(TGSong song, int number) {
		List<TGMeasureHeader> headers = new ArrayList<TGMeasureHeader>();
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if (header.getNumber() > number) {
				headers.add(header);
			}
		}
		return headers;
	}

	public void removeMeasure(TGSong song, int number){
		removeMeasureHeader(song, number);
	}

	/**
	 * Agrega un Compas
	 */
	public void addMeasureHeader(TGSong song, int index,TGMeasureHeader measure){
		song.addMeasureHeader(index, measure);
	}

	public void removeLastMeasureHeader(TGSong song){
		removeMeasureHeader(song, getLastMeasureHeader(song));
	}

	public void removeMeasureHeader(TGSong song, int number){
		removeMeasureHeader(song,getMeasureHeader(song, number));
	}

	public void removeMeasureHeader(TGSong song, TGMeasureHeader header){
		long start = header.getStart();
		long length = header.getLength();

		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getTrackManager().removeMeasure(track,start);
		}
		moveMeasureHeaders(song, getMeasureHeadersBeforeEnd(song, start + 1),-length,-1,true);
		song.removeMeasureHeader(header.getNumber() - 1);
	}

	public TGMeasureHeader replaceMeasureHeader(TGSong song, TGMeasureHeader newHeader){
		TGMeasureHeader header = getMeasureHeaderAt(song, newHeader.getStart());
		int number = header.getNumber();

		this.copyMeasureHeaderFrom(song, header, newHeader);

		header.setNumber(number);

		return header;
	}

	public void copyMeasureHeaderFrom(TGSong song, TGMeasureHeader header, TGMeasureHeader from){
		header.copyFrom(getFactory(), from);
	}

	public void moveMeasureHeaders(TGSong song, List<TGMeasureHeader> headers,long theMove,int numberMove,boolean moveComponents) {
		Iterator<TGMeasureHeader> it = headers.iterator();
		while (it.hasNext()) {
			TGMeasureHeader header = it.next();
			moveMeasureHeader(header,theMove,numberMove);
		}
		if(moveComponents){
			it = headers.iterator();
			while(it.hasNext()){
				TGMeasureHeader header = it.next();
				moveMeasureComponents(song, header,theMove);
			}
		}
	}

	/**
	 * Mueve el compas
	 */
	public void moveMeasureHeader(TGMeasureHeader header,long theMove,int numberMove){
		header.setNumber(header.getNumber() + numberMove);
		header.setStart(header.getStart() + theMove);
	}

	/**
	 * Mueve el compas
	 */
	public void moveMeasureComponents(TGSong song, TGMeasureHeader header,long theMove){
		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getTrackManager().moveMeasure(getTrackManager().getMeasure(track,header.getNumber()),theMove);
		}
	}

	public TGMarker updateMarker(TGSong song, int measure,String title,TGColor color){
		TGMeasureHeader header = getMeasureHeader(song, measure);
		if(header != null){
			if(!header.hasMarker()){
				header.setMarker(getFactory().newMarker());
			}
			header.getMarker().setMeasure(measure);
			header.getMarker().setTitle(title);
			header.getMarker().getColor().setR(color.getR());
			header.getMarker().getColor().setG(color.getG());
			header.getMarker().getColor().setB(color.getB());
			return header.getMarker();
		}
		return null;
	}

	public TGMarker updateMarker(TGSong song, TGMarker marker){
		return updateMarker(song, marker.getMeasure(),marker.getTitle(),marker.getColor());
	}

	public void removeMarker(TGSong song, TGMarker marker){
		if( marker != null ){
			removeMarker(song, marker.getMeasure());
		}
	}

	public void removeMarker(TGSong song, int number){
		TGMeasureHeader header = getMeasureHeader(song, number);
		if(header != null && header.hasMarker()){
			header.setMarker(null);
		}
	}

	public List<TGMarker> getMarkers(TGSong song){
		List<TGMarker> markers = new ArrayList<TGMarker>();
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if(header.hasMarker()){
				markers.add(header.getMarker());
			}
		}
		return markers;
	}

	public TGMarker getMarker(TGSong song, int number){
		TGMeasureHeader header = getMeasureHeader(song, number);
		if(header != null && header.hasMarker()){
			return header.getMarker();
		}
		return null;
	}

	public TGMarker getPreviousMarker(TGSong song, int from){
		TGMeasureHeader previous = null;
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if(header.hasMarker() && header.getNumber() < from){
				if(previous == null || previous.getNumber() < header.getNumber()){
					previous = header;
				}
			}
		}
		return (previous != null)?previous.getMarker():null;
	}

	public TGMarker getNextMarker(TGSong song, int from){
		TGMeasureHeader next = null;
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if(header.hasMarker() && header.getNumber() > from){
				if(next == null || next.getNumber() > header.getNumber()){
					next = header;
				}
			}
		}
		return (next != null)?next.getMarker():null;
	}

	public TGMarker getFirstMarker(TGSong song){
		TGMeasureHeader first = null;
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if(header.hasMarker()){
				if(first == null || header.getNumber() < first.getNumber()){
					first = header;
				}
			}
		}
		return (first != null)?first.getMarker():null;
	}

	public TGMarker getLastMarker(TGSong song){
		TGMeasureHeader next = null;
		Iterator<TGMeasureHeader> it = song.getMeasureHeaders();
		while(it.hasNext()){
			TGMeasureHeader header = it.next();
			if(header.hasMarker()){
				if(next == null || header.getNumber() > next.getNumber()){
					next = header;
				}
			}
		}
		return (next != null)?next.getMarker():null;
	}

	public void autoCompleteSilences(TGSong song){
		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getTrackManager().autoCompleteSilences(track);
		}
	}

	public void autoCompleteSilences(TGSong song, TGMeasureHeader header){
		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getMeasureManager().autoCompleteSilences(track.getMeasure(header.getNumber()-1));
		}
	}

	public void orderBeats(TGSong song){
		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			getTrackManager().orderBeats(track);
		}
	}

	public List<TGString> createDefaultInstrumentStrings() {
		return createDefaultInstrumentStrings(6);
	}

	public List<TGString> createDefaultInstrumentStrings(int stringCount) {
		return createStrings(stringCount, DEFAULT_TUNING_VALUES);
	}

	public List<TGString> createPercussionStrings(int stringCount) {
		return createStrings(stringCount, null);
	}

	public List<TGString> createStrings(int stringCount, int[][] defaultTunings) {
		List<TGString> strings = new ArrayList<TGString>();
		if( defaultTunings != null ) {
			for(int i = 0; i < defaultTunings.length ; i++) {
				if( stringCount == defaultTunings[i].length ) {
					for(int n = 0; n < defaultTunings[i].length ; n ++) {
						strings.add(newString(getFactory(),(n + 1), defaultTunings[i][n]));
					}
					break;
				}
			}
		}
		if( strings.isEmpty() ) {
			for(int i = 1;i <= stringCount; i++){
				strings.add(newString(getFactory(),i, 0));
			}
		}
		return strings;
	}

	public static TGString newString(TGFactory factory,int number,int value){
		TGString string = factory.newString();
		string.setNumber(number);
		string.setValue(value);
		return string;
	}

	public static long getDivisionLength(TGMeasureHeader header){
		long defaultLength = TGDuration.QUARTER_TIME;
		int denominator = header.getTimeSignature().getDenominator().getValue();
		switch(denominator){
			case TGDuration.EIGHTH:
				if(header.getTimeSignature().getNumerator() % 3 == 0){
					defaultLength += TGDuration.QUARTER_TIME / 2;
				}
				break;
		}
		return defaultLength;
	}

	public void updatePreciseStart(TGSong song) {
		Iterator<TGTrack> itTrack = song.getTracks();
		while (itTrack.hasNext()) {
			this.updatePreciseStart(itTrack.next());
		}
	}

	public void updatePreciseStart(TGSong song, long fromPreciseStart) {
		Iterator<TGMeasureHeader> headers =  song.getMeasureHeaders();
		long preciseStart = TGDuration.getPreciseStartingPoint();
		while (headers.hasNext()) {
			TGMeasureHeader header = headers.next();
			if (header.getPreciseStart() > fromPreciseStart) {
				header.setPreciseStart(preciseStart);
			}
			preciseStart += header.getPreciseLength();
		}
		Iterator<TGTrack> itTrack = song.getTracks();
		while (itTrack.hasNext()) {
			this.updatePreciseStart(itTrack.next(), fromPreciseStart);
		}
	}

	public void updatePreciseStart(TGTrack track) {
		Iterator<TGMeasure> itMeasures = track.getMeasures();
		while(itMeasures.hasNext()) {
			getMeasureManager().updateBeatsPreciseStart(itMeasures.next());
		}
	}

	public void updatePreciseStart(TGTrack track, long fromPreciseStart) {
		Iterator<TGMeasure> itMeasures = track.getMeasures();
		while(itMeasures.hasNext()) {
			getMeasureManager().updateBeatsPreciseStart(itMeasures.next());
		}
	}
}
