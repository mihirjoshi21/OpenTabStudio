// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.musicxml;

import java.io.OutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Result;
import javax.xml.transform.Source;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import app.tuxguitar.gm.GMChannelRoute;
import app.tuxguitar.gm.GMChannelRouter;
import app.tuxguitar.gm.GMChannelRouterConfigurator;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.musicxml.MusicXMLLyricWriter.MusicXMLMeasureLyric;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.managers.TGTrackManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMarker;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGPickStroke;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGText;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectBend.BendPoint;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.util.TGMusicKeyUtils;
import app.tuxguitar.app.ui.TGApplication;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

// Note: The order of elements is important
// see https://www.w3.org/2021/06/musicxml40/musicxml-reference/elements/

public class MusicXMLWriter{

	private static final String[] DURATION_NAMES = new String[]{ "whole", "half", "quarter", "eighth", "16th", "32nd", "64th", };
	private Map<Integer, String> durations;	// duration name per TGDuration value

	private static final int DURATION_DIVISIONS = (int)TGDuration.QUARTER_TIME;

	private static final int[] DURATION_VALUES = new int[]{
		DURATION_DIVISIONS * 4, // WHOLE
		DURATION_DIVISIONS * 2, // HALF
		DURATION_DIVISIONS * 1, // QUARTER
		DURATION_DIVISIONS / 2, // EIGHTH
		DURATION_DIVISIONS / 4, // SIXTEENTH
		DURATION_DIVISIONS / 8, // THIRTY_SECOND
		DURATION_DIVISIONS / 16, // SIXTY_FOURTH
	};

	private TGSongManager manager;

	private OutputStream stream;

	private Document document;

	private int lastVelocity;
	private int position;	// in current measure

	public MusicXMLWriter(OutputStream stream){
		this.stream = stream;
		this.durations = new HashMap<Integer, String>();
		this.durations.put(TGDuration.WHOLE, DURATION_NAMES[0]);
		this.durations.put(TGDuration.HALF, DURATION_NAMES[1]);
		this.durations.put(TGDuration.QUARTER, DURATION_NAMES[2]);
		this.durations.put(TGDuration.EIGHTH, DURATION_NAMES[3]);
		this.durations.put(TGDuration.SIXTEENTH, DURATION_NAMES[4]);
	}

	public void writeSong(TGSong song) throws TGFileFormatException{
		try{
			this.manager = new TGSongManager();
			this.document = newDocument();

			Node node = this.addNode(this.document, "score-partwise");
			this.addAttribute(node, "version", "4.0");
			this.writeHeaders(song, node);
			this.writeSong(song, node);
			this.saveDocument();

			this.stream.flush();
			this.stream.close();
		}catch(Throwable throwable){
			throw new TGFileFormatException("Could not write song!.",throwable);
		}
	}

	private void writeHeaders(TGSong song, Node parent){
		this.writeWork(song, parent);
		this.writeIdentification(song, parent);
	}

	private void writeWork(TGSong song, Node parent){
		this.addNode(this.addNode(parent, "work"), "work-title", song.getName());
	}

	private void writeIdentification(TGSong song, Node parent){
		Node identification = this.addNode(parent, "identification");
		if (!song.getAuthor().equals("")){
			this.addAttribute(this.addNode(identification, "creator", song.getAuthor()), "type", "composer");
		}
		if (!song.getCopyright().equals("")){
			this.addNode(identification, "rights", song.getCopyright());
		}

		Node encoding = this.addNode(identification, "encoding");
		this.addNode(encoding, "encoding-date", LocalDate.now().toString());
		this.addNode(encoding, "software", TGApplication.RELEASE_NAME);
	}

	private void writeSong(TGSong song, Node parent){
		this.writePartList(song, parent);
		this.writeParts(song, parent);
	}

	private void writePartList(TGSong song, Node parent){
		Node partList = this.addNode(parent, "part-list");

		GMChannelRouter gmChannelRouter = new GMChannelRouter();
		GMChannelRouterConfigurator gmChannelRouterConfigurator = new GMChannelRouterConfigurator(gmChannelRouter);
		gmChannelRouterConfigurator.configureRouter(song.getChannels());

		Iterator<TGTrack> tracks = song.getTracks();
		while(tracks.hasNext()){
			TGTrack track = tracks.next();
			TGChannel channel = this.manager.getChannel(song, track.getChannelId());

			Node scoreParts = this.addNode(partList, "score-part");
			this.addAttribute(scoreParts, "id", "P" + track.getNumber());

			this.addNode(scoreParts, "part-name", track.getName());

			if( channel != null ){
				GMChannelRoute gmChannelRoute = gmChannelRouter.getRoute(channel.getChannelId());

				Node scoreInstrument = this.addAttribute(this.addNode(scoreParts, "score-instrument"), "id", "P" + track.getNumber() + "-I1");
				this.addNode(scoreInstrument, "instrument-name",channel.getName());

				Node midiInstrument = this.addAttribute(this.addNode(scoreParts, "midi-instrument"), "id", "P" + track.getNumber() + "-I1");
				this.addNode(midiInstrument, "midi-channel",Integer.toString(gmChannelRoute != null ? gmChannelRoute.getChannel1() + 1 : 16));
				this.addNode(midiInstrument, "midi-program",Integer.toString(channel.getProgram() + 1));
			}
		}
	}

	private void writeParts(TGSong song, Node parent){
		Iterator<TGTrack> tracks = song.getTracks();
		while(tracks.hasNext()){
			TGTrack track = tracks.next();
			this.writeTrack(track, parent);
		}
	}

	private void writeTrack(TGTrack track, Node parent){
		Node part = this.addAttribute(this.addNode(parent, "part"), "id", "P" + track.getNumber());

		TGMeasure previousMeasure = null;

		MusicXMLLyricWriter lyricWriter = new MusicXMLLyricWriter(track);

		Iterator<TGMeasure> measures = track.getMeasures();
		this.lastVelocity = -1;
		TGMeasure nextMeasure = null;
		while(measures.hasNext() || nextMeasure != null){
			TGMeasure currentMeasure = nextMeasure != null ? nextMeasure : measures.next();
			nextMeasure = measures.hasNext() ? measures.next() : null;

			Node measureNode = this.addAttribute(this.addNode(part, "measure"), "number",Integer.toString(currentMeasure.getNumber()));

			if (currentMeasure.getHeader().isLineBreak() && previousMeasure != null) {
				this.addAttribute(this.addNode(measureNode, "print"), "new-system", "yes");
			}

			this.writeMeasureAttributes(measureNode, currentMeasure, previousMeasure, track.isPercussion());

			this.writeDirection(measureNode, currentMeasure, previousMeasure);

			this.writeBarline(measureNode, currentMeasure, previousMeasure, nextMeasure);

			this.position = 0;
			MusicXMLMeasureLyric[] measureLyrics = lyricWriter.generateLyricList(currentMeasure);

			// score
			boolean currentMeasureIsEmpty = true;
			for (int nVoice=0; nVoice<TGBeat.MAX_VOICES; nVoice++){
				// assuming lyrics are attached to voice 0
				this.writeBeats(measureNode, currentMeasure, nVoice, currentMeasureIsEmpty, false, nVoice==0 ? measureLyrics : null);
				currentMeasureIsEmpty = false;
			}
			// tab
			if (!track.isPercussion()){
				currentMeasureIsEmpty = true;
				backToMeasureStart(measureNode);
				for (int nVoice=0; nVoice<TGBeat.MAX_VOICES; nVoice++){
					this.writeBeats(measureNode, currentMeasure, nVoice, currentMeasureIsEmpty, true, null);
					currentMeasureIsEmpty = false;
				}
			}

			this.writeJumps(measureNode, currentMeasure);

			previousMeasure = currentMeasure;
		}
	}

	/** goes back by what has really been written: a measure can be incomplete, or too long */
	private void backToMeasureStart(Node parent){
		if (this.position > 0){
			this.addNode(this.addNode(parent, "backup"), "duration", String.valueOf(this.position));
			this.position = 0;
		}
	}

	private void writeBarline(Node parent, TGMeasure currentMeasure, TGMeasure previousMeasure, TGMeasure nextMeasure){
		// TODO:
		// add, when available in tuxguitar; bar-style, coda, wavy-line etc..
		// https://www.w3.org/2021/06/musicxml40/musicxml-reference/elements/barline/

		Node startBarLine = null;
		Node endBarLine = null;

		String previousMeasureAlternateEndings = generateAlternateEndingString(previousMeasure);
		String currentMeasureAlternateEndings = generateAlternateEndingString(currentMeasure);
		String nextMeasureAlternateEndings = generateAlternateEndingString(nextMeasure);

		if (!currentMeasureAlternateEndings.equals("")){
			if (!currentMeasureAlternateEndings.equals(previousMeasureAlternateEndings)){
				Node barLine = this.addNode(parent, "barline");
				startBarLine = barLine;

				Node ending = this.addNode(barLine, "ending", currentMeasureAlternateEndings);
				this.addAttribute(ending, "number", currentMeasureAlternateEndings);
				this.addAttribute(ending, "type", "start");
			}

			if (!currentMeasureAlternateEndings.equals(nextMeasureAlternateEndings)){
					Node barLine = this.addNode(parent, "barline");
					endBarLine = barLine;

					Node ending = this.addNode(barLine, "ending", currentMeasureAlternateEndings);
					this.addAttribute(ending, "number", currentMeasureAlternateEndings);
					this.addAttribute(ending, "type", "stop");
			}
		}

		if (currentMeasure.isRepeatOpen()){
			Node barLine = startBarLine != null ? startBarLine : this.addNode(parent, "barline");
			startBarLine = barLine;
			Node repeat = this.addNode(barLine, "repeat");
			this.addAttribute(repeat, "direction", "forward");
		}

		// In the case where we start a repeat and end a repeat on the same measure, we want to have two separate barline elements.
		// MusicXML only allows 1 repeat per barline, but allows multiple barlines in a single measure.
		if (currentMeasure.getRepeatClose() > 0){
			Node barLine = endBarLine != null ? endBarLine : this.addNode(parent, "barline");
			endBarLine = barLine;
			Node repeat = this.addNode(barLine, "repeat");
			this.addAttribute(repeat, "direction", "backward");
			// TuxGuitar treats this as zero-indexed, but MusicXML is one-indexed, so we need to add 1.
			this.addAttribute(repeat, "times", Integer.toString(currentMeasure.getRepeatClose() + 1));
		}
	}

	// Takes in a measure, outputs a string for what alternate endings are used.
	// If 1 and 3 are used, result is "1,3"
	private String generateAlternateEndingString(TGMeasure measure){
		StringBuilder alternateEndingNumbers = new StringBuilder();

		if (measure != null && measure.getHeader().getRepeatAlternative() != 0){
			byte repeatAlternativeByte = (byte)measure.getHeader().getRepeatAlternative();
			BitSet repeatAlternateBitset = BitSet.valueOf(new byte[]{ repeatAlternativeByte });

			for (int i = repeatAlternateBitset.nextSetBit(0); i >= 0; i = repeatAlternateBitset.nextSetBit(i+1)){
				// +1 to account for zero-based indexing internally, while musicxml is one-based indexed.
				alternateEndingNumbers.append(Integer.toString(i + 1) + ",");
			}
			if (alternateEndingNumbers.length() > 0){
				// Delete extra comma at end.
				alternateEndingNumbers.deleteCharAt(alternateEndingNumbers.length() - 1);
			}
		}

		return alternateEndingNumbers.toString();
	}

	private void writeMeasureAttributes(Node parent, TGMeasure measure, TGMeasure previous, boolean isPercussion){
		boolean divisionChanges = (previous == null);
		boolean keyChanges = (previous == null || measure.getKeySignature() != previous.getKeySignature());
		boolean clefChanges = (previous == null || measure.getClef() != previous.getClef() || measure.getClefShift() != previous.getClefShift());
		boolean timeSignatureChanges = (previous == null || !measure.getTimeSignature().isEqual(previous.getTimeSignature()));

		if (divisionChanges || keyChanges || clefChanges || timeSignatureChanges){
			Node measureAttributes = this.addNode(parent, "attributes");
			if(divisionChanges){
				this.addNode(measureAttributes, "divisions",Integer.toString(DURATION_DIVISIONS));
			}
			if(keyChanges){
				this.writeKeySignature(measureAttributes, measure.getKeySignature());
			}
			if(timeSignatureChanges){
				this.writeTimeSignature(measureAttributes,measure.getTimeSignature());
			}

			this.addNode(measureAttributes, "staves", "2");
			this.addNode(measureAttributes, "part-symbol", "none");

			if(clefChanges){
				this.writeClef(measureAttributes,measure.getClef(), measure.getClefShift(), previous == null, isPercussion);
			}

			if (!isPercussion && (previous==null || measure.getNumber() == 1)){
				this.writeTuning(measureAttributes, measure.getTrack(), measure.getKeySignature());
			}
		}
	}

	private void writeTuning(Node parent, TGTrack track, int keySignature){
		Node staffDetailsNode = this.addNode(parent, "staff-details");
		this.addNode(staffDetailsNode, "staff-type", "alternate");
		this.addAttribute(staffDetailsNode, "number", "2");
		this.addNode(staffDetailsNode, "staff-lines", Integer.toString( track.stringCount() ));
		for( int i = track.stringCount() ; i > 0 ; i --){
			TGString string = track.getString( i );
			Node stringNode = this.addNode(staffDetailsNode, "staff-tuning");
			this.addAttribute(stringNode, "line", Integer.toString( (track.stringCount() - string.getNumber()) + 1 ) );
			this.writeNote(stringNode, "tuning-", string.getValue(), keySignature);
		}
		// MusicXML 4.0 defines capos as offsets that are non-negative.
		int trackOffset = track.getPlayedOffset();
		if (trackOffset > 0){
			this.addNode(staffDetailsNode, "capo", Integer.toString( trackOffset ));
		}
	}

	private void writeNote(Node parent, String prefix, int value, int keySignature){
		this.addNode(parent,prefix+"step", TGMusicKeyUtils.noteShortName(value,keySignature));
		int alteration = TGMusicKeyUtils.noteAlteration(value, keySignature);
		if(alteration != TGMusicKeyUtils.NATURAL){
			this.addNode(parent,prefix+"alter", ( alteration == TGMusicKeyUtils.SHARP ? "1" : "-1" ) );
		}
		this.addNode(parent,prefix+"octave", String.valueOf(TGMusicKeyUtils.noteOctave(value, keySignature)));
	}

	private void writeTimeSignature(Node parent, TGTimeSignature ts){
		Node node = this.addNode(parent, "time");
		this.addNode(node, "beats",Integer.toString(ts.getNumerator()));
		this.addNode(node, "beat-type",Integer.toString(ts.getDenominator().getValue()));
	}

	private void writeKeySignature(Node parent, int ks){
		int value = ks;
		if(value != 0){
			value = ( (((ks - 1) % 7) + 1) * ( ks > 7?-1:1));
		}
		Node key = this.addNode(parent, "key");
		this.addNode(key, "fifths",Integer.toString( value ));
	}

	private void writeClef(Node parent, int clef, int clefShift, boolean isStart, boolean isPercussion){
		// first clef: score
		Node node = this.addNode(parent, "clef");

		if (!isStart){
			this.addAttribute(node, "after-barline", "yes");
		}

		if (!isPercussion){
			this.addAttribute(node, "number", "1");
		}

		if (isPercussion){
			this.addNode(node, "sign", "percussion");
		}
		else {
			if(clef == TGMeasure.CLEF_TREBLE){
				this.addNode(node, "sign", "G");
				this.addNode(node, "line", String.valueOf(2 + clefShift / 2));
			}
			else if(clef == TGMeasure.CLEF_BASS){
				this.addNode(node, "sign", "F");
				this.addNode(node, "line", String.valueOf(4 + clefShift / 2));
			}
			else if(clef == TGMeasure.CLEF_TENOR){
				this.addNode(node, "sign", "C");
				this.addNode(node, "line", String.valueOf(4 + clefShift / 2));
			}
			else if(clef == TGMeasure.CLEF_ALTO){
				this.addNode(node, "sign", "C");
				this.addNode(node, "line", String.valueOf(3 + clefShift / 2));
			}
			// this is incorrect, but leave it for now for correct import
			this.addNode(node, "clef-octave-change", String.valueOf(-1));
		}

		// second clef: tablature
		if (isStart && !isPercussion){
			node = this.addNode(parent, "clef");
			this.addAttribute(node, "number", "2");
			this.addNode(node, "sign", "TAB");
		}
	}

	private String getDynamicNameFromVelocity(TGNote note){
		int noteVelocity = note.getVelocity();

		switch(noteVelocity){
			case TGVelocities.PIANO_PIANISSIMO:
				return "ppp";
			case TGVelocities.PIANISSIMO:
				return "pp";
			case TGVelocities.PIANO:
				return "p";
			case TGVelocities.MEZZO_PIANO:
				return "mp";
			case TGVelocities.MEZZO_FORTE:
				return "mf";
			case TGVelocities.FORTE:
				return "f";
			case TGVelocities.FORTISSIMO:
				return "ff";
			case TGVelocities.FORTE_FORTISSIMO:
				return "fff";
			default:
				return "";
		}
	}

	private void writeDynamics(Node parent, TGNote note){
		Node direction = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");
		Node directionType = this.addNode(direction, "direction-type");
		Node dynamics = this.addNode(directionType, "dynamics");

		String dynamicType = getDynamicNameFromVelocity(note);

		if (!dynamicType.equals("")){
			this.addNode(dynamics, dynamicType);
		}
	}

	private void writeDirection(Node parent, TGMeasure measure, TGMeasure previous){
		boolean needsDirectionNode = false;
		Node direction = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");

		boolean tempoChanges = (previous == null ||
				measure.getTempo().getPreciseRawValue() != previous.getTempo().getPreciseRawValue() ||
				measure.getTempo().getBase() != previous.getTempo().getBase());

		// TODO: Add coda, and segno support once added elsewhere.
		// https://www.w3.org/2021/06/musicxml40/musicxml-reference/elements/direction-type/

		if(tempoChanges){
			Node directionType = this.addNode(direction, "direction-type");
			Node metronome = this.addNode(directionType, "metronome");
			TGTempo tempo = measure.getTempo();
			this.addNode(metronome, "beat-unit", this.durations.get(tempo.getBase()));
			if (tempo.isDotted()) {
				this.addNode(metronome, "beat-unit-dot");
			}
			this.addNode(metronome, "per-minute", measure.getTempo().getRawValueLabel());
			needsDirectionNode = true;
		}

		TGMarker measureMarker = measure.getHeader().getMarker();
		if (measureMarker != null){
			Node directionType = this.addNode(direction, "direction-type");
			this.addNode(directionType, "rehearsal", measureMarker.getTitle());
			needsDirectionNode = true;
		}

		if (!needsDirectionNode){
			this.removeNode(direction);
		}

		for (TGDirection sign : measure.getHeader().getDirections()){
			if (sign.isSign()){
				boolean segno = (sign == TGDirection.SEGNO || sign == TGDirection.SEGNO_SEGNO);
				Node signNode = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");
				this.addNode(this.addNode(signNode, "direction-type"), segno ? "segno" : "coda");
				this.addAttribute(this.addNode(signNode, "sound"), segno ? "segno" : "coda", sign.getCode());
			}
		}

		// changes inside the measure
		for (TGAutomation change : measure.getHeader().getAutomations().getItems()){
			if (change.getType() == TGAutomationType.TEMPO && change.getPosition() > 0 && change.getPosition() < measure.getLength()){
				Node changeNode = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");
				Node metronome = this.addNode(this.addNode(changeNode, "direction-type"), "metronome");
				this.addNode(metronome, "beat-unit", this.durations.get(TGDuration.QUARTER));
				this.addNode(metronome, "per-minute", TGTempo.formatValue(change.getValue()));
				this.addNode(changeNode, "offset", Long.toString(change.getPosition() * DURATION_DIVISIONS / TGDuration.QUARTER_TIME));
			}
		}
	}

	private void writeJumps(Node parent, TGMeasure measure){
		for (TGDirection jump : measure.getHeader().getDirections()){
			if (!jump.isSign()){
				Node direction = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");
				this.addNode(this.addNode(direction, "direction-type"), "words", getWords(jump));
				Node sound = this.addNode(direction, "sound");
				if (jump == TGDirection.FINE){
					this.addAttribute(sound, "fine", "yes");
				} else if (!jump.isJump()){
					this.addAttribute(sound, "tocoda", (jump == TGDirection.TO_CODA ? TGDirection.CODA : TGDirection.DOUBLE_CODA).getCode());
				} else if (jump.getTarget() == null){
					this.addAttribute(sound, "dacapo", "yes");
				} else {
					this.addAttribute(sound, "dalsegno", jump.getTarget().getCode());
				}
			}
		}
	}

	private static String getWords(TGDirection jump){
		if (jump == TGDirection.FINE) return "Fine";
		if (jump == TGDirection.TO_CODA) return "To Coda";
		if (jump == TGDirection.TO_DOUBLE_CODA) return "To Double Coda";
		String words = (jump.getTarget() == null ? "D.C." : jump.getTarget() == TGDirection.SEGNO ? "D.S." : "D.S.S.");
		if (jump.isAlFine()) return words + " al Fine";
		return words + (jump.getCoda() == null ? "" : jump.getCoda() == TGDirection.CODA ? " al Coda" : " al Double Coda");
	}

	private static TGBeat getNextBeat(TGBeat beat, int offset){
		TGMeasure measure = beat.getMeasure();
		int index = measure.getBeats().indexOf(beat) + offset;
		while (measure != null && (index < 0 || index >= measure.countBeats())){
			measure = measure.getTrack().getMeasure(measure.getNumber() - 1 + offset);
			index = (measure == null || offset > 0 ? 0 : measure.countBeats() - 1);
		}
		return (measure == null ? null : measure.getBeat(index));
	}

	private static boolean isSpanEnd(TGBeat beat, TGSpan span){
		TGBeat next = getNextBeat(beat, 1);
		return (next == null || !next.isInSpan(span) || next.isSpanStart(span));
	}

	private static boolean isSpanStart(TGBeat beat, TGSpan span){
		TGBeat previous = getNextBeat(beat, -1);
		return (beat.isInSpan(span) && (beat.isSpanStart(span) || previous == null || !previous.isInSpan(span)));
	}

	private void writeSpans(Node parent, TGBeat beat, boolean isTablature, int nVoice, boolean start){
		if (isTablature || nVoice != 0){
			return;
		}
		for (TGSpan span : beat.getSpans()){
			if (span == TGSpan.SLUR || (start ? !isSpanStart(beat, span) : !isSpanEnd(beat, span))){
				continue;	// slurs are attached to notes
			}
			Node direction = this.addAttribute(this.addNode(parent, "direction"), "placement", span == TGSpan.SUSTAIN_PEDAL ? "below" : "above");
			Node type = this.addNode(direction, "direction-type");
			if (span == TGSpan.CRESCENDO || span == TGSpan.DECRESCENDO){
				this.addAttribute(this.addNode(type, "wedge"), "type", !start ? "stop" : span == TGSpan.CRESCENDO ? "crescendo" : "diminuendo");
			} else if (span == TGSpan.SUSTAIN_PEDAL){
				this.addAttribute(this.addNode(type, "pedal"), "type", start ? "start" : "stop");
			} else {
				Node shift = this.addNode(type, "octave-shift");
				this.addAttribute(shift, "type", !start ? "stop" : span.getOctaves() > 0 ? "down" : "up");
				this.addAttribute(shift, "size", Math.abs(span.getOctaves()) == 2 ? "15" : "8");
			}
		}
	}

	private void writeChord(Node parent, TGBeat beat, boolean isTablature, int nVoice){
		String name = (beat.isChordBeat() && !isTablature && nVoice == 0 ? beat.getChord().getName() : null);
		if (name == null || !name.matches("(?s)[A-G].*")){
			return;
		}
		Node harmony = this.addNode(parent, "harmony");
		Node root = this.addNode(harmony, "root");
		this.addNode(root, "root-step", name.substring(0, 1));
		boolean altered = (name.length() > 1 && (name.charAt(1) == '#' || name.charAt(1) == 'b'));
		if (altered){
			this.addNode(root, "root-alter", name.charAt(1) == '#' ? "1" : "-1");
		}
		// name is not analyzed any further, text is what has to be displayed
		String suffix = name.substring(altered ? 2 : 1);
		this.addAttribute(this.addNode(harmony, "kind", suffix.isEmpty() ? "major" : "other"), "text", suffix);
		TGChord chord = beat.getChord();
		if (chord.countNotes() > 0){
			Node frame = this.addNode(harmony, "frame");
			int highest = 0;
			for (int fret : chord.getStrings()) highest = Math.max(highest, fret);
			int first = Math.max(1, chord.getFirstFret());
			this.addNode(frame, "frame-strings", Integer.toString(chord.countStrings()));
			this.addNode(frame, "frame-frets", Integer.toString(Math.max(4, highest - first + 1)));
			this.addNode(frame, "first-fret", Integer.toString(first));
			for (int s = chord.countStrings() - 1; s >= 0; s--){
				if (chord.getFretValue(s) >= 0){
					Node note = this.addNode(frame, "frame-note");
					this.addNode(note, "string", Integer.toString(s + 1));
					this.addNode(note, "fret", Integer.toString(chord.getFretValue(s)));
				}
			}
		}
	}

	private void writeGrace(Node parent, TGVoice voice, int nVoice, int keySignature, boolean isTablature){
		boolean first = true;
		for (TGNote note : voice.getNotes()){
			TGEffectGrace grace = note.getEffect().getGrace();
			if (grace != null){
				Node noteNode = this.addNode(parent, "note");
				Node graceNode = this.addNode(noteNode, "grace");
				if (grace.isOnBeat()){
					this.addAttribute(graceNode, "steal-time-following", "50");
				} else {
					this.addAttribute(graceNode, "slash", "yes");
				}
				if (!first){
					this.addNode(noteNode, "chord");
				}
				TGTrack track = voice.getBeat().getMeasure().getTrack();
				this.writeNote(this.addNode(noteNode, "pitch"), "", track.getString(note.getString()).getValue() + grace.getFret(), keySignature);
				this.addNode(noteNode, "voice", String.valueOf(nVoice + 1));
				this.addNode(noteNode, "type", DURATION_NAMES[grace.getDuration() == TGEffectGrace.DURATION_SIXTEENTH ? 4 : grace.getDuration() == TGEffectGrace.DURATION_THIRTY_SECOND ? 5 : 6]);
				if (grace.isDead()){
					this.addNode(noteNode, "notehead", "x");
				}
				this.addNode(noteNode, "staff", isTablature ? "2" : "1");
				Node notations = this.addNode(noteNode, "notations");
				if (isTablature){
					Node technical = this.addNode(notations, "technical");
					this.addNode(technical, "fret", Integer.toString(grace.getFret()));
					this.addNode(technical, "string", Integer.toString(note.getString()));
				}
				if (grace.getTransition() == TGEffectGrace.TRANSITION_SLIDE){
					this.addAttribute(this.addAttribute(this.addNode(notations, "slide"), "type", "start"), "number", "2");
				} else if (grace.getTransition() == TGEffectGrace.TRANSITION_HAMMER){
					this.addAttribute(this.addAttribute(this.addNode(notations, "slur"), "type", "start"), "number", "2");
				}
				this.removeNodeIfNoChildren(notations);
				first = false;
			}
		}
	}

	private void writeSlurs(Node notations, TGNote note){
		TGBeat beat = note.getVoice().getBeat();
		if (beat.isInSpan(TGSpan.SLUR)){
			boolean start = isSpanStart(beat, TGSpan.SLUR);
			boolean end = isSpanEnd(beat, TGSpan.SLUR);
			if (start != end){
				this.addAttribute(this.addAttribute(this.addNode(notations, "slur"), "type", start ? "start" : "stop"), "number", "1");
			}
		}
		TGEffectGrace grace = note.getEffect().getGrace();
		if (grace != null && grace.getTransition() == TGEffectGrace.TRANSITION_SLIDE){
			this.addAttribute(this.addAttribute(this.addNode(notations, "slide"), "type", "stop"), "number", "2");
		} else if (grace != null && grace.getTransition() == TGEffectGrace.TRANSITION_HAMMER){
			this.addAttribute(this.addAttribute(this.addNode(notations, "slur"), "type", "stop"), "number", "2");
		}
	}

	private void writeFermata(Node notations, TGBeat beat){
		String shape = (beat.hasMark(TGBeatMark.FERMATA_SHORT) ? "angled" : beat.hasMark(TGBeatMark.FERMATA) ? "normal" : beat.hasMark(TGBeatMark.FERMATA_LONG) ? "square" : null);
		if (shape != null){
			this.addNode(notations, "fermata", shape);
		}
	}

	private void writeBeatText(Node parent, TGBeat beat, boolean isTablature, int nVoice){
		if (isTablature || nVoice != 0 || !beat.isTextBeat()){
			return;
		}
		TGText text = beat.getText();
		if (text == null || text.isEmpty()){
			return;
		}
		Node direction = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");
		Node directionType = this.addNode(direction, "direction-type");
		this.addNode(directionType, "words", text.getValue());
	}

	private void writeBeats(Node parent, TGMeasure measure, int nVoice, boolean measureIsEmpty, boolean isTablature, MusicXMLMeasureLyric[] lyrics){
		Node previousNode = parent.getLastChild();
		TGTrackManager trackMgr = new TGSongManager().getTrackManager();
		int ks = measure.getKeySignature();
		int beatCount = measure.countBeats();
		int lyricIndex = 0;
		// store first rest beats of voice in list, before finding possibly a non-empty beat
		List<TGBeat> firstBeats = new ArrayList<TGBeat>();
		boolean wroteSomething = false;
		long lastWrittenNoteEnd = 0;	// tick of last (non-empty) beat corresponding to voice

		Map<Integer, TGNote> previousNotesOnAllStrings = new HashMap<Integer, TGNote>();

		for(int b = 0; b < beatCount; b ++){
			TGBeat beat = measure.getBeat( b );
			TGVoice voice = beat.getVoice(nVoice);

			if (voice.isRestVoice() && !wroteSomething){
				firstBeats.add(beat);
				continue;
			}
			// here, something has been found to be written
			// need to rewind to measure start?
			if (!measureIsEmpty && !wroteSomething){
				backToMeasureStart(parent);
			}
			// need to insert rests before?
			if (!firstBeats.isEmpty()){
				for (TGBeat restBeat : firstBeats){
					writeBeatText(parent, restBeat, isTablature, nVoice);
					insertRest(parent, restBeat.getVoice(nVoice).getDuration(), nVoice, isTablature);
				}
				firstBeats.clear();
			}
			if(voice.isRestVoice()){
				if (beat.getStart() >= lastWrittenNoteEnd){
					writeBeatText(parent, beat, isTablature, nVoice);
					writeSpans(parent, beat, isTablature, nVoice, true);
					insertRest(parent, voice.getDuration(), nVoice, isTablature);
					writeSpans(parent, beat, isTablature, nVoice, false);
				}
			} else{
				writeBeatText(parent, beat, isTablature, nVoice);
				writeChord(parent, beat, isTablature, nVoice);
				writeSpans(parent, beat, isTablature, nVoice, true);
				int noteCount = voice.countNotes();
				if (!isTablature && nVoice == 0 && noteCount > 0 && voice.getNote(0).getVelocity() != this.lastVelocity){
					this.lastVelocity = voice.getNote(0).getVelocity();
					if (!getDynamicNameFromVelocity(voice.getNote(0)).isEmpty()){
						writeDynamics(parent, voice.getNote(0));
					}
				}
				writeGrace(parent, voice, nVoice, ks, isTablature);

				for(int n = 0; n < noteCount; n ++){
					TGNote note = voice.getNote( n );
					TGNote previousNoteOnString = previousNotesOnAllStrings.get(note.getString());

					// write palm mute symbol as text
					if (!isTablature && note.getEffect().isPalmMute()) {
						Node direction = this.addAttribute(this.addNode(parent, "direction"), "placement", "above");
						this.addAttribute(direction, "placement", "below");
						Node directionType = this.addNode(direction, "direction-type");
						Node words = this.addNode(directionType, "words", "P.M.");	
					}

					Node noteNode = this.addNode(parent, "note");
					float noteVelocity = (float) note.getVelocity() / TGVelocities.DEFAULT * 100;
					this.addAttribute(noteNode, "dynamics", Float.toString(noteVelocity));

					int stringValue = beat.getMeasure().getTrack().getString(note.getString()).getValue();
					int noteValue = note.getValue();
					int harmonicValue = 0;

					// Tablature remains unchanged, staff needs to be modified to adjust pitch.
					if (!isTablature){
						TGEffectHarmonic harmonicEffect = note.getEffect().getHarmonic();
						if (harmonicEffect != null && harmonicEffect.isNatural()){
							harmonicValue = TGEffectHarmonic.NATURAL_FREQUENCIES[harmonicEffect.getData()][1];
							harmonicValue -= noteValue;
						}
					}

					int harmonicAdjustedValue = stringValue + noteValue + harmonicValue;

					if (n > 0){
						this.addNode(noteNode, "chord");
					}

					Node pitchNode = this.addNode(noteNode, "pitch");
					this.writeNote(pitchNode, "", harmonicAdjustedValue, ks);

					this.writeDurationAndVoice(noteNode, voice.getDuration(), nVoice, trackMgr.isAnyTiedTo(note), note.isTiedNote());
					if (n == 0){
						this.position += getDivisions(voice.getDuration());
					}

					if (isTablature){
						this.addNode(noteNode, "stem", "none");
					}

					if (note.getEffect().isGhostNote()){
						Node noteheadNode = this.addNode(noteNode, "notehead", "normal");
						this.addAttribute(noteheadNode, "parentheses", "yes");
					}
					else if (!isTablature && note.getEffect().isDeadNote()){
						Node noteheadNode = this.addNode(noteNode, "notehead", "x");
					}
					else if (!isTablature && voice.getBeat().hasMark(TGBeatMark.SLASH)){
						this.addNode(noteNode, "notehead", "slash");
					}

					this.addNode(noteNode, "staff", isTablature ? "2" : "1");

					Node notationsNode = this.addNode(noteNode, "notations");
					if (!isTablature && (trackMgr.isAnyTiedTo(note) || note.isTiedNote())){
						writeTiedNotations(notationsNode, trackMgr.isAnyTiedTo(note), note.isTiedNote());
					}
					writeArticulationNotations(notationsNode, note);
					writeTechnicalNotations(notationsNode, note, previousNoteOnString, isTablature, n > 0);
					writeOrnamentsNotations(notationsNode, note);
					if (!isTablature && n == 0){
						writeSlurs(notationsNode, note);
						writeFermata(notationsNode, beat);
					}

					// Slapping / Popping would be applied here... But the MusicXML 4.0 spec does not have defined elements for that.
					// GP has it as a processing instruction, but until it is officially supported, we will leave it out.
					// Uncomment and update when the MusicXML spec changes to support slapping / popping.
					// if (note.getEffect().isSlapping()){
					// 	Node slapNode = this.addNode(notationsNode, "bass-attack");
					// 	this.addAttribute(slapNode, "type", "slap");
					// }
					// if (note.getEffect().isPopping()){
					// 	Node slapNode = this.addNode(notationsNode, "bass-attack");
					// 	this.addAttribute(slapNode, "type", "pop");
					// }

					// We are blindly trusting the input data is correct, ex: A slide from a fret to the same fret.
					// This is handled on our end, but may not be handled in other softwares.
					boolean isNoteSlide = note.getEffect().isSlide();
					boolean isPreviousNoteSlide = previousNoteOnString != null ? previousNoteOnString.getEffect().isSlide() : false;
					if (isPreviousNoteSlide){
						Node slideNode = this.addNode(notationsNode, "slide");
						this.addAttribute(slideNode, "type", "stop");
					}
					if (isNoteSlide){
						Node slideNode = this.addNode(notationsNode, "slide");
						this.addAttribute(slideNode, "type", "start");
					}

					if (note.getEffect().isLetRing()){
						Node tiedNode = this.addNode(notationsNode, "tied");
						this.addAttribute(tiedNode, "type", "let-ring");
					}

					this.removeNodeIfNoChildren(notationsNode);

					if(!isTablature && n==0){
						// Attach lyric to the first note
						try{
							MusicXMLMeasureLyric measureLyric = lyrics[lyricIndex++];
							writeLyric(noteNode, measureLyric);
						} catch (Exception e){
							// ignore
							// can be out of bound? when there are more lyrics than text
							// can be null if there is an offset
						}
					}

					writePlay(noteNode, note);

					lastWrittenNoteEnd = beat.getStart() + voice.getDuration().getTime();
					previousNotesOnAllStrings.put(note.getString(), note);
				}
				writeSpans(parent, beat, isTablature, nVoice, false);
				wroteSomething = true;
			}
		}
		// empty measure? If so, fill with rests
		if (!wroteSomething && measureIsEmpty && !firstBeats.isEmpty()){
			for (TGBeat restBeat : firstBeats){
				writeBeatText(parent, restBeat, isTablature, nVoice);
				insertRest(parent, restBeat.getVoice(nVoice).getDuration(), nVoice, isTablature);
			}
		}
		writeTuplets(previousNode == null ? parent.getFirstChild() : previousNode.getNextSibling());
	}

	/** marks first and last notes of tuplets, some applications need them */
	private void writeTuplets(Node firstNode){
		Element first = null;
		Element last = null;
		String ratio = null;
		int actual = 1;
		int total = 0;	// written durations, without tuplet
		for (Node node = firstNode; node != null; node = node.getNextSibling()){
			if (!node.getNodeName().equals("note") || MusicXMLDocument.child(node, "chord") != null || MusicXMLDocument.child(node, "grace") != null){
				continue;
			}
			Element modification = MusicXMLDocument.child(node, "time-modification");
			String nextRatio = (modification == null ? null : modification.getTextContent());
			if (first != null && !first.equals(last) && !ratio.equals(nextRatio)){
				// incomplete
				addTuplet(first, "start");
				addTuplet(last, "stop");
			}
			if (first == null || !ratio.equals(nextRatio)){
				first = null;
				total = 0;
			}
			if (modification == null){
				continue;
			}
			ratio = nextRatio;
			actual = MusicXMLDocument.integer(modification, 1, "actual-notes");
			first = (first == null ? (Element)node : first);
			last = (Element)node;
			int duration = DURATION_VALUES[Arrays.asList(DURATION_NAMES).indexOf(MusicXMLDocument.text(node, "type"))];
			int dots = MusicXMLDocument.children(node, "dot").size();
			total += 2 * duration - (duration >> dots);
			int unit = total / actual;
			if (total % actual == 0 && DURATION_VALUES[0] % unit == 0 && Integer.bitCount(DURATION_VALUES[0] / unit) == 1){
				if (!first.equals(last)){
					addTuplet(first, "start");
					addTuplet(last, "stop");
				}
				first = null;
			}
		}
		if (first != null && !first.equals(last)){
			addTuplet(first, "start");
			addTuplet(last, "stop");
		}
	}

	private void addTuplet(Element note, String type){
		Node notations = MusicXMLDocument.child(note, "notations");
		if (notations == null){
			notations = this.document.createElement("notations");
			Node next = MusicXMLDocument.child(note, "lyric");
			note.insertBefore(notations, next != null ? next : MusicXMLDocument.child(note, "play"));
		}
		this.addAttribute(this.addNode(notations, "tuplet"), "type", type);
	}

	private void writeTiedNotations(Node parent, boolean tieStart, boolean tieStop){
		if (tieStop) {
			this.addAttribute(this.addAttribute(this.addNode(parent, "tied"), "orientation", "over"), "type", "stop");
		}
		if (tieStart) {
			this.addAttribute(this.addAttribute(this.addNode(parent, "tied"), "orientation", "over"), "type", "start");
		}
	}

	private void writeArticulationNotations(Node parent, TGNote note){
		Node articulationsNode = this.addNode(parent, "articulations");

		if (note.getEffect().isAccentuatedNote()){
			this.addNode(articulationsNode, "accent");
		}
		if (note.getEffect().isHeavyAccentuatedNote()){
			this.addNode(articulationsNode, "strong-accent");
		}
		if (note.getEffect().isStaccato()){
			this.addNode(articulationsNode, "staccato");
		}
		for (TGArticulation articulation : note.getEffect().getArticulations()){
			switch (articulation){
				case TENUTO: this.addNode(articulationsNode, "tenuto"); break;
				case SLIDE_IN_BELOW: this.addNode(articulationsNode, "scoop"); break;
				case SLIDE_IN_ABOVE: this.addNode(articulationsNode, "plop"); break;
				case SLIDE_OUT_UP: this.addNode(articulationsNode, "doit"); break;
				case SLIDE_OUT_DOWN: this.addNode(articulationsNode, "falloff"); break;
				default: break;
			}
		}

		this.removeNodeIfNoChildren(articulationsNode);
	}

	private void writeTechnicalNotations(Node parent, TGNote note, TGNote previousNoteOnString, boolean isTablature, boolean isChordNote){
		Node technicalNode = this.addNode(parent, "technical");

		if (isTablature){
			this.addNode(technicalNode, "fret", Integer.toString( note.getValue() ));
			this.addNode(technicalNode, "string", Integer.toString( note.getString() ));
		}

		// TODO: Add logic for using <hammer-on> or <pull-off>.
		// https://www.w3.org/2021/06/musicxml40/musicxml-reference/elements/pull-off/
		// Need to know PREV note on same string to determine if last note was HO or PO, for stop tag.
		// Need to know NEXT note on same string to determine if this note is a HO or a PO, for start tag.
		if (previousNoteOnString != null && previousNoteOnString.getEffect().isHammer()){
			Node hammerNode = this.addNode(technicalNode, "hammer-on");
			this.addAttribute(hammerNode, "type", "stop");
		}

		if (note.getEffect().isHammer()){
			Node hammerNode = this.addNode(technicalNode, "hammer-on", "H");
			this.addAttribute(hammerNode, "type", "start");
		}

		if (note.getEffect().isTapping()){
			this.addNode(technicalNode, "tap");
		}
		if (note.getEffect().hasArticulation(TGArticulation.LEFT_HAND_TAPPING)){
			this.addAttribute(this.addNode(technicalNode, "tap"), "hand", "left");
		}
		if (!isTablature && note.getFinger(true) != null){
			this.addNode(technicalNode, "fingering", "T1234".substring(note.getFinger(true).ordinal() - TGFingering.LEFT_THUMB.ordinal()).substring(0, 1));
		}
		if (!isTablature && note.getFinger(false) != null){
			this.addNode(technicalNode, "pluck", "pimac".substring(note.getFinger(false).ordinal() - TGFingering.RIGHT_THUMB.ordinal()).substring(0, 1));
		}
		if (!isTablature && !isChordNote && (note.getVoice().getBeat().hasMark(TGBeatMark.GOLPE_FINGER) || note.getVoice().getBeat().hasMark(TGBeatMark.GOLPE_THUMB))){
			this.addNode(technicalNode, "golpe");
		}

		if (!isChordNote){
			TGBeat beat = note.getVoice().getBeat();
			if (beat.getPickStroke().getDirection() == TGPickStroke.PICK_STROKE_UP){
				this.addNode(technicalNode, "up-bow");
			}
			else if (beat.getPickStroke().getDirection() == TGPickStroke.PICK_STROKE_DOWN){
				this.addNode(technicalNode, "down-bow");
			}
		}

		TGEffectBend bendEffect = note.getEffect().getBend();
		if (bendEffect != null){
			boolean isFirstBend = true;
			Integer previousBendValue = 0;

			for (BendPoint currentBendPoint : bendEffect.getPoints()){
				if (previousBendValue == currentBendPoint.getValue()){
					isFirstBend = false;
					continue;
				}

				boolean isPreBend = false;
				boolean isRelease = false;

				if (isFirstBend && currentBendPoint.getValue() != 0){
					isPreBend = true;
				}

				else if (currentBendPoint.getValue() == 0){
					isRelease = true;
				}

				Node bendNode = this.addNode(technicalNode, "bend");
				this.addAttribute(bendNode, "shape", "curved");

				// Pitch is stored in 1/4s of semitones. MusicXML wants 1/2s of semitones, so divide by 2.
				float pitchAlter = currentBendPoint.getValue() / 2.0f;
				this.addNode(bendNode, "bend-alter", Float.toString(pitchAlter));

				if (isPreBend){
					this.addNode(bendNode, "pre-bend");
				}
				else if (isRelease){
					this.addNode(bendNode, "release");
				}

				// TODO: Add trembar support, with with-bar element
				// https://www.w3.org/2021/06/musicxml40/musicxml-reference/elements/with-bar/

				previousBendValue = currentBendPoint.getValue();
				isFirstBend = false;
			}
		}

		TGEffectHarmonic harmonicEffect = note.getEffect().getHarmonic();
		if (harmonicEffect != null){
			Node harmonicNode = this.addNode(technicalNode, "harmonic");

			if (harmonicEffect.isNatural()){
				this.addNode(harmonicNode, "natural");
			}
			else if (harmonicEffect.isArtificial() || harmonicEffect.isPinch()){
				this.addNode(harmonicNode, "artificial");
			}

			// TODO: Can add base-pitch, touching-pitch, sounding-pitch.
			// https://www.w3.org/2021/06/musicxml40/musicxml-reference/elements/harmonic/
		}

		this.removeNodeIfNoChildren(technicalNode);
	}

	private void writeOrnamentsNotations(Node parent, TGNote note){
		Node ornamentsNode = this.addNode(parent, "ornaments");

		for (TGArticulation articulation : note.getEffect().getArticulations()){
			switch (articulation){
				case UPPER_MORDENT: this.addNode(ornamentsNode, "inverted-mordent"); break;
				case LOWER_MORDENT: this.addNode(ornamentsNode, "mordent"); break;
				case TURN: this.addNode(ornamentsNode, "turn"); break;
				case INVERTED_TURN: this.addNode(ornamentsNode, "inverted-turn"); break;
				default: break;
			}
		}
		if (note.getEffect().isVibrato() || note.getEffect().hasArticulation(TGArticulation.WIDE_VIBRATO)){
			this.addAttribute(this.addNode(ornamentsNode, "wavy-line"), "type", "start");
			this.addAttribute(this.addNode(ornamentsNode, "wavy-line"), "type", "stop");
		}

		if (note.getEffect().isTremoloPicking()){
			int tremoloDuration = note.getEffect().getTremoloPicking().getDuration().getValue();
			int tremoloMarkings = 0;

			int loopDuration = TGDuration.QUARTER;
			while (loopDuration < tremoloDuration){
				loopDuration *= 2;
				tremoloMarkings++;
			}

			this.addNode(ornamentsNode, "tremolo", Integer.toString(tremoloMarkings));
		}

		if (note.getEffect().isTrill()){
			Node trillNode = this.addNode(ornamentsNode, "trill-mark");

			TGDuration noteDuration = note.getVoice().getDuration();
			int trillBeats = note.getEffect().getTrill().getDuration().getValue() / noteDuration.getValue();
			if (noteDuration.isDotted()){
				trillBeats = trillBeats * 3 / 2;
			}
			if (noteDuration.isDoubleDotted()){
				trillBeats = trillBeats * 7 / 4;
			}
			if (trillBeats > 1){
				this.addAttribute(trillNode, "beats", Integer.toString(trillBeats));
			}

			// Default case of unison. As MusicXML only supports the following.
			// half, unison, whole
			// https://www.w3.org/2021/06/musicxml40/musicxml-reference/data-types/trill-step/
			String trillStep = "unison";
			int trillFret = note.getEffect().getTrill().getFret();
			int trillFretDifference = trillFret - note.getValue();
			if (trillFretDifference == 2){
				trillStep = "whole";
			}
			else if (trillFretDifference == 1){
				trillStep = "half";
			}

			this.addAttribute(trillNode, "trill-step", trillStep);
		}

		this.removeNodeIfNoChildren(ornamentsNode);
	}

	private void writePlay(Node parent, TGNote note){
		Node playNode = this.addNode(parent, "play");

		if (note.getEffect().isDeadNote()){
			this.addNode(playNode, "mute", "straight");
		}
		else if (note.getEffect().isPalmMute()){
			this.addNode(playNode, "mute", "palm");
		}

		this.removeNodeIfNoChildren(playNode);
	}

	private void insertRest(Node parent, TGDuration duration, int nVoice, boolean isTablature){
		Node noteRestNode = this.addNode(parent, "note");
		this.addNode(noteRestNode, "rest");
		this.writeDurationAndVoice(noteRestNode, duration, nVoice, false, false);
		this.position += getDivisions(duration);
		this.addNode(noteRestNode, "staff", isTablature ? "2" : "1");
	}

	private void writeLyric(Node parent, MusicXMLMeasureLyric measureLyric){
		if (measureLyric.text.length() > 0){
			Node lyricNode = this.addNode(parent, "lyric");

			this.addNode(lyricNode, "syllabic", measureLyric.syllabic.toString());
			this.addNode(lyricNode, "text", measureLyric.text);
		}
	}

	private static int getDivisions(TGDuration duration){
		int value = (DURATION_VALUES[ duration.getIndex() ] * duration.getDivision().getTimes() / duration.getDivision().getEnters());
		if (duration.isNested()) {
			value = value * duration.getNestedDivision().getTimes() / duration.getNestedDivision().getEnters();
		}
		return value + (duration.isDotted() ? value / 2 : duration.isDoubleDotted() ? (value / 4) * 3 : 0);
	}

	private void writeDurationAndVoice(Node parent, TGDuration duration, int nVoice, boolean tieStart, boolean tieStop){
		int index = duration.getIndex();
		if( index >=0 && index <= 6 ){
			this.addNode(parent, "duration",Integer.toString(getDivisions(duration)));
			if(tieStop){
				this.addAttribute(this.addNode(parent, "tie"), "type", "stop");
			}
			if(tieStart){
				this.addAttribute(this.addNode(parent, "tie"), "type", "start");
			}
			this.addNode(parent, "voice", String.valueOf(nVoice+1));

			this.addNode(parent, "type",DURATION_NAMES[ index ]);

			if(duration.isDotted()){
				this.addNode(parent, "dot");
			}
			else if(duration.isDoubleDotted()){
				this.addNode(parent, "dot");
				this.addNode(parent, "dot");
			}

			if(!duration.getDivision().isEqual(TGDivisionType.NORMAL)){
				Node divisionType = this.addNode(parent, "time-modification");
				this.addNode(divisionType, "actual-notes",Integer.toString(duration.getDivision().getEnters() * (duration.isNested() ? duration.getNestedDivision().getEnters() : 1)));
				this.addNode(divisionType, "normal-notes",Integer.toString(duration.getDivision().getTimes() * (duration.isNested() ? duration.getNestedDivision().getTimes() : 1)));
			}
		}
	}

	private Node addAttribute(Node node, String name, String value){
		Attr attribute = this.document.createAttribute(name);
		attribute.setNodeValue(value);
		node.getAttributes().setNamedItem(attribute);
		return node;
	}

	private Node addNode(Node parent, String name){
		Node node = this.document.createElement(name);
		parent.appendChild(node);
		return node;
	}

	private Node addNode(Node parent, String name, String content){
		Node node = this.addNode(parent, name);
		node.setTextContent(content);
		return node;
	}

	private void removeNode(Node nodeToRemove){
		nodeToRemove.getParentNode().removeChild(nodeToRemove);
	}

	private void removeNodeIfNoChildren(Node nodeToRemove){
		if (nodeToRemove.getChildNodes().getLength() != 0){
			return;
		}

		this.removeNode(nodeToRemove);
	}

	private Document newDocument(){
		try{
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			DocumentBuilder builder = factory.newDocumentBuilder();
			Document document = builder.newDocument();
			return document;
		}catch(Throwable throwable){
			throwable.printStackTrace();
		}
		return null;
	}

	private void saveDocument(){
		try{
			TransformerFactory xformFactory = TransformerFactory.newInstance();
			Transformer idTransform = xformFactory.newTransformer();
			Source input = new DOMSource(this.document);
			Result output = new StreamResult(this.stream);
			idTransform.setOutputProperty(OutputKeys.INDENT, "yes");
			DOMImplementation domImpl = this.document.getImplementation();
			DocumentType docType = domImpl.createDocumentType("doctype",
					"-//Recordare//DTD MusicXML 4.0 Partwise//EN",
					"http://www.musicxml.org/dtds/partwise.dtd");
			idTransform.setOutputProperty(OutputKeys.DOCTYPE_PUBLIC, docType.getPublicId());
			idTransform.setOutputProperty(OutputKeys.DOCTYPE_SYSTEM, docType.getSystemId());
			idTransform.transform(input, output);
		}catch(Throwable throwable){
			throwable.printStackTrace();
		}
	}


}
