// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.ascii;

import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.Iterator;
import java.util.List;

import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTrack;

public class ASCIITabOutputStream {

	private static final String[] TONIC_NAMES = new String[]{"C","C#","D","D#","E","F","F#","G","G#","A","A#","B"};

	private static final int MAX_LINE_LENGTH = 80;

	private TGSongManager manager;
	private PrintStream stream;
	private ASCIIOutputStream out;

	public ASCIITabOutputStream(PrintStream stream){
		this.stream = stream;
	}

	public ASCIITabOutputStream(OutputStream stream){
		this(new PrintStream(stream));
	}

	public ASCIITabOutputStream(String fileName) throws FileNotFoundException{
		this(new FileOutputStream(fileName));
	}

	public void writeSong(TGSong song){
		this.manager = new TGSongManager();

		this.out = new ASCIIOutputStream(this.stream);
		this.drawSong(song);
		this.out.flush();
		this.out.close();
	}

	private void drawSong(TGSong song){
		//Propiedades de cancion
		this.out.drawStringLine("Title: " + song.getName());
		this.out.drawStringLine("Artist: " + song.getArtist());
		this.out.drawStringLine("Album: " + song.getAlbum());
		this.out.drawStringLine("Author: " + song.getAuthor());
		if (song.countMeasureHeaders() > 0) {
			this.out.drawStringLine("Tempo: " + song.getMeasureHeader(0).getTempo().getQuarterValue());
		}

		Iterator<TGTrack> it = song.getTracks();
		while(it.hasNext()){
			TGTrack track = it.next();
			this.out.nextLine();
			drawTrack(track);
			this.out.nextLine();
		}
	}

	private void drawTrack(TGTrack track){
		//Propiedades de pista
		this.out.nextLine();
		this.out.drawStringLine("Track " + track.getNumber() + ": " + track.getName());

		//Obtengo los nombres de la afinacion, y el ancho maximo que ocupa
		String[] tuning = new String[track.getStrings().size()];
		int maxTuningLength = 1;
		for(int i = 0; i < track.getStrings().size();i++){
			TGString string = track.getStrings().get(i);
			tuning[i] = TONIC_NAMES[(string.getValue() % TONIC_NAMES.length)];
			maxTuningLength = Math.max(maxTuningLength,tuning[i].length());
		}

		int nextMeasure = 0;
		boolean eof = false;
		while(!eof){
			this.out.nextLine();
			int index = nextMeasure;
			int measureCount = track.countMeasures();

			// draw chord names
			this.out.drawTuneSegment("",maxTuningLength);
			for(int j = index; j < measureCount; j++){
				TGMeasure measure = track.getMeasure(j);

				// drawMeasure
				this.out.drawSpace(); // one space for bar segment
				this.out.drawSpace(); // one space for one string segment
				TGBeat beat = this.manager.getMeasureManager().getFirstBeat( measure.getBeats() );
				while(beat != null){
					TGBeat nextBeat = this.manager.getMeasureManager().getNextBeat( measure.getBeats() , beat);
					int outLength = this.out.drawChord(beat.getChord());

					int beatWidth = this.getBeatWidth(measure, beat, nextBeat, track.getStrings().size());
					this.out.drawSpace(beatWidth - outLength);
					beat = nextBeat;
				}

				//Si se supero el ancho maximo, bajo de linea
				if(this.out.getPosX() > MAX_LINE_LENGTH){
					break;
				}
			}
			this.out.nextLine();
			this.drawRhythm(track, index, maxTuningLength);

			// draw strings
			for(int currentString = 0; currentString < track.getStrings().size();currentString++){
				//Dibujo la afinacion de la cuerda
				this.out.drawTuneSegment(tuning[currentString],maxTuningLength);

				for(int j = index; j < measureCount; j++){
					TGMeasure measure = track.getMeasure(j);
					drawMeasure(measure,currentString, track.getStrings().size());
					nextMeasure = (j + 1);

					//Calculo si era el ultimo compas
					eof = (this.manager.getTrackManager().isLastMeasure(measure));

					//Si se supero el ancho maximo, bajo de linea
					if(this.out.getPosX() > MAX_LINE_LENGTH){
						break;
					}
				}
				//Cierro los compases
				this.out.drawBarSegment();
				this.out.nextLine();
			}
			this.out.nextLine();
		}
		this.out.nextLine();
	}

	/** one letter above each beat: w h q e s t x, from whole to 64th. A dot, or the number of a tuplet, can follow */
	private void drawRhythm(TGTrack track, int firstMeasure, int tuningLength) {
		this.out.drawTuneSegment("", tuningLength);
		for (int j = firstMeasure; j < track.countMeasures(); j++) {
			TGMeasure measure = track.getMeasure(j);
			this.out.drawSpace(2);
			TGBeat beat = this.manager.getMeasureManager().getFirstBeat(measure.getBeats());
			while (beat != null) {
				TGBeat nextBeat = this.manager.getMeasureManager().getNextBeat(measure.getBeats(), beat);
				String rhythm = this.getRhythm(measure, beat, nextBeat);
				this.out.drawText(rhythm);
				this.out.drawSpace(this.getBeatWidth(measure, beat, nextBeat, track.stringCount()) - rhythm.length());
				beat = nextBeat;
			}
			if (this.out.getPosX() > MAX_LINE_LENGTH) {
				break;
			}
		}
		this.out.nextLine();
	}

	/** time until the next beat: notes of another voice can be longer */
	private String getRhythm(TGMeasure measure, TGBeat beat, TGBeat nextBeat) {
		TGDuration rhythm = null;
		long time = TGDuration.toPreciseTime((nextBeat != null ? nextBeat.getStart() : measure.getStart() + measure.getLength()) - beat.getStart());
		for (int v = 0; v < beat.countVoices(); v++) {
			TGDuration duration = beat.getVoice(v).getDuration();
			if (!beat.getVoice(v).isEmpty() && (rhythm == null || Math.abs(duration.getPreciseTime() - time) < Math.abs(rhythm.getPreciseTime() - time))) {
				rhythm = duration;
			}
		}
		if (rhythm == null || rhythm.getPreciseTime() - time > TGDuration.WHOLE_PRECISE_DURATION / 256) {
			List<TGDuration> durations = TGDuration.splitPreciseDuration(time, time, this.manager.getFactory(), null, null);
			rhythm = (durations != null && !durations.isEmpty() ? durations.get(0) : rhythm);
		}
		if (rhythm == null) {
			return "";
		}
		String text = String.valueOf("whqestx".charAt(rhythm.getIndex()));
		text += (rhythm.isDoubleDotted() ? ".." : rhythm.isDotted() ? "." : "");
		return text + (rhythm.getDivision().getEnters() > 1 ? rhythm.getDivision().getEnters() : "");
	}

	private int getBeatWidth(TGMeasure measure, TGBeat beat, TGBeat nextBeat, int stringCount) {
		long length = (nextBeat != null ? nextBeat.getStart() : measure.getStart() + measure.getLength()) - beat.getStart();
		return Math.max(this.getDurationScaping(length), Math.max(this.getMaxOutLength(beat, nextBeat, stringCount), this.getRhythm(measure, beat, nextBeat).length()) + 1);
	}

	private int getMaxOutLength(TGBeat beat, TGBeat nextBeat, int stringCount) {
		int maxOutLength=(beat.getChord() !=null ? beat.getChord().getName().length() : 0);
		for(int checkedString = 0; checkedString < stringCount;checkedString++){
			int checkedOutLength=this.out.drawNote(
					this.manager.getMeasureManager().getNote(beat, checkedString+1),
					(nextBeat != null ? this.manager.getMeasureManager().getNote(nextBeat, checkedString+1) : null),
					false);
			if (checkedOutLength>maxOutLength) {
				maxOutLength=checkedOutLength;
			}
		}
		return maxOutLength;
	}

	private void drawMeasure(TGMeasure measure, int currentString, int stringCount){
		//Abro el compas
		this.out.drawBarSegment();
		this.out.drawStringSegments(1);
		TGBeat beat = this.manager.getMeasureManager().getFirstBeat( measure.getBeats() );
		while(beat != null){
			int outLength = 0;

			TGBeat nextBeat = this.manager.getMeasureManager().getNextBeat( measure.getBeats() , beat);
			TGNote nextNote=(nextBeat != null ? this.manager.getMeasureManager().getNote(nextBeat, currentString+1) : null);

			TGNote note = this.manager.getMeasureManager().getNote(beat, currentString+1);
			outLength=this.out.drawNote(note, nextNote, true);

			//Agrego espacios correspondientes hasta el proximo pulso.
			int beatWidth = this.getBeatWidth(measure, beat, nextBeat, stringCount);
			this.out.drawStringSegments(beatWidth - outLength);

			beat = nextBeat;
		}
	}

	private int getDurationScaping(long length){
		int spacing = 6;
		if(length <= (TGDuration.QUARTER_TIME / 8)){
			spacing = 1;
		}
		else if(length <= (TGDuration.QUARTER_TIME / 4)){
			spacing = 2;
		}
		else if(length <= (TGDuration.QUARTER_TIME / 2)){
			spacing = 3;
		}
		else if(length <= TGDuration.QUARTER_TIME){
			spacing = 4;
		}
		else if(length <= (TGDuration.QUARTER_TIME * 2)){
			spacing = 5;
		}
		return spacing;
	}
}
