package app.tuxguitar.song.helpers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationList;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;

/**
 * Writes a song with notes which are 2 times longer, or 2 times shorter.
 * Time signature does not change: each measure becomes 2 measures, or 2 measures become one.
 */
public class TGTimeScaleHelper {

	private static final int MAX_DENOMINATOR = 32;

	private final TGSongManager manager;

	public TGTimeScaleHelper(TGSongManager manager) {
		this.manager = manager;
	}

	/** @param keepSpeed if true tempo is also multiplied by 2, so that the song sounds the same */
	public void doubleDurations(TGSong song, boolean keepSpeed) {
		List<TGMeasureHeader> headers = new ArrayList<TGMeasureHeader>();
		for (int i = 0; i < song.countMeasureHeaders(); i++) {
			TGMeasureHeader source = song.getMeasureHeader(i);
			TGMeasureHeader first = source.clone(this.manager.getFactory());
			TGMeasureHeader second = source.clone(this.manager.getFactory());
			long length = source.getLength();
			first.setRepeatClose(0);
			second.setRepeatOpen(false);
			second.setRepeatAlternative(0);
			second.setMarker(null);
			first.setLineBreak(source.isLineBreak());
			second.setLineBreak(false);
			for (TGDirection direction : source.getDirections()) {
				(direction.isSign() ? second : first).setDirection(direction, false);
			}
			double endTempo = this.scaleAutomations(source.getAutomations(), first.getAutomations(), second.getAutomations(), length, source.getTempo().getPreciseQuarterValue(), (keepSpeed ? 2 : 1));
			this.scaleTempo(first.getTempo(), (keepSpeed ? 2 : 1));
			if (endTempo == source.getTempo().getPreciseQuarterValue()) {
				this.scaleTempo(second.getTempo(), (keepSpeed ? 2 : 1));
			} else {
				second.getTempo().setQuarterValue(endTempo * (keepSpeed ? 2 : 1));
			}
			first.getSyncPoints().clear();
			second.getSyncPoints().clear();
			for (TGSyncPoint point : source.getSyncPoints()) {
				double position = 2 * point.getPosition();
				(position < 1 ? first : second).getSyncPoints().add(new TGSyncPoint(point.getOccurrence(), (position < 1 ? position : position - 1), point.getTime()));
			}
			int feel = (source.getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_SIXTEENTH ? TGMeasureHeader.TRIPLET_FEEL_EIGHTH : TGMeasureHeader.TRIPLET_FEEL_NONE);
			first.setTripletFeel(feel);
			second.setTripletFeel(feel);
			headers.add(first);
			headers.add(second);
		}
		this.locate(headers);

		List<List<TGMeasure>> tracks = new ArrayList<List<TGMeasure>>();
		for (int t = 0; t < song.countTracks(); t++) {
			List<TGMeasure> measures = new ArrayList<TGMeasure>();
			for (int i = 0; i < song.countMeasureHeaders(); i++) {
				TGMeasure source = song.getTrack(t).getMeasure(i);
				TGMeasure first = this.createMeasure(headers.get(2 * i), source);
				TGMeasure second = this.createMeasure(headers.get(2 * i + 1), source);
				this.scaleAutomations(source.getAutomations(), first.getAutomations(), second.getAutomations(), source.getLength(), 0, 1);
				this.doubleBeats(source, first, second);
				measures.add(first);
				measures.add(second);
			}
			tracks.add(measures);
		}
		this.replace(song, headers, tracks);
	}

	/** @throws IllegalArgumentException if some notes are too short */
	public void halveDurations(TGSong song, boolean keepSpeed) {
		this.checkHalf(song);
		List<TGMeasureHeader> headers = new ArrayList<TGMeasureHeader>();
		List<Integer> sources = new ArrayList<Integer>();	// first measure
		int index = 0;
		while (index < song.countMeasureHeaders()) {
			TGMeasureHeader source = song.getMeasureHeader(index);
			boolean merged = this.canMerge(song, index);
			TGMeasureHeader header = source.clone(this.manager.getFactory());
			double factor = (keepSpeed ? 0.5 : 1);
			this.scaleTempo(header.getTempo(), factor);
			header.getAutomations().copyFrom(new TGAutomationList());
			header.getSyncPoints().clear();
			this.addHalf(source.getAutomations(), header.getAutomations(), 0, factor);
			for (TGSyncPoint point : source.getSyncPoints()) {
				header.getSyncPoints().add(new TGSyncPoint(point.getOccurrence(), (merged ? point.getPosition() / 2 : point.getPosition()), point.getTime()));
			}
			if (merged) {
				TGMeasureHeader next = song.getMeasureHeader(index + 1);
				long middle = source.getLength() / 2;
				if (next.getTempo().getPreciseQuarterValue() != source.getEndTempoValue() && next.getAutomations().get(TGAutomationType.TEMPO, 0) == null) {
					header.getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, middle, next.getTempo().getPreciseQuarterValue() * factor, false));
				}
				this.addHalf(next.getAutomations(), header.getAutomations(), middle, factor);
				TGAutomation atMiddle = next.getAutomations().get(TGAutomationType.TEMPO, 0);
				if (atMiddle != null) {
					// value is defined by the header at the beginning of a measure
					header.getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, middle, next.getTempo().getPreciseQuarterValue() * factor, atMiddle.isGradual()));
				}
				header.setRepeatClose(next.getRepeatClose());
				for (TGDirection direction : next.getDirections()) {
					header.setDirection(direction, true);
				}
				for (TGSyncPoint point : next.getSyncPoints()) {
					header.getSyncPoints().add(new TGSyncPoint(point.getOccurrence(), (1 + point.getPosition()) / 2, point.getTime()));
				}
			} else {
				this.halve(header.getTimeSignature());
			}
			header.setTripletFeel(source.getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_EIGHTH ? TGMeasureHeader.TRIPLET_FEEL_SIXTEENTH : TGMeasureHeader.TRIPLET_FEEL_NONE);
			headers.add(header);
			sources.add(index);
			index += (merged ? 2 : 1);
		}
		this.locate(headers);

		List<List<TGMeasure>> tracks = new ArrayList<List<TGMeasure>>();
		for (int t = 0; t < song.countTracks(); t++) {
			List<TGMeasure> measures = new ArrayList<TGMeasure>();
			for (int i = 0; i < headers.size(); i++) {
				int first = sources.get(i);
				int last = (i + 1 < sources.size() ? sources.get(i + 1) : song.countMeasureHeaders()) - 1;
				TGMeasure measure = this.createMeasure(headers.get(i), song.getTrack(t).getMeasure(first));
				for (int m = first; m <= last; m++) {
					TGMeasure source = song.getTrack(t).getMeasure(m);
					long offset = (m - first) * source.getPreciseLength() / 2;
					this.addHalf(source.getAutomations(), measure.getAutomations(), TGDuration.toTime(offset), 1);
					for (TGBeat beat : new ArrayList<TGBeat>(source.getBeats())) {
						for (int v = 0; v < beat.countVoices(); v++) {
							TGDuration duration = beat.getVoice(v).getDuration();
							duration.setValue(Math.min(duration.getValue() * 2, TGDuration.SHORTEST));
						}
						beat.setPreciseStart(measure.getPreciseStart() + offset + (beat.getPreciseStart() - source.getPreciseStart()) / 2);
						measure.addBeat(beat);
					}
				}
				measures.add(measure);
			}
			tracks.add(measures);
		}
		this.replace(song, headers, tracks);
	}

	private void checkHalf(TGSong song) {
		for (int t = 0; t < song.countTracks(); t++) {
			for (int m = 0; m < song.countMeasureHeaders(); m++) {
				for (TGBeat beat : song.getTrack(t).getMeasure(m).getBeats()) {
					for (int v = 0; v < beat.countVoices(); v++) {
						if (!beat.getVoice(v).isEmpty() && beat.getVoice(v).getDuration().getValue() >= TGDuration.SHORTEST) {
							throw new IllegalArgumentException("note too short, measure " + (m + 1));
						}
					}
				}
			}
		}
		int index = 0;
		while (index < song.countMeasureHeaders()) {
			boolean merged = this.canMerge(song, index);
			if (!merged) {
				this.halve(song.getMeasureHeader(index).getTimeSignature().clone(this.manager.getFactory()));
			}
			index += (merged ? 2 : 1);
		}
	}

	private void halve(TGTimeSignature timeSignature) {
		if (timeSignature.getNumerator() % 2 == 0) {
			timeSignature.setNumerator(timeSignature.getNumerator() / 2);
		} else if (timeSignature.getDenominator().getValue() < MAX_DENOMINATOR) {
			timeSignature.getDenominator().setValue(timeSignature.getDenominator().getValue() * 2);
		} else {
			throw new IllegalArgumentException("time signature can't be divided");
		}
	}

	/** can this measure and the next one become a single measure */
	private boolean canMerge(TGSong song, int index) {
		if (index + 1 >= song.countMeasureHeaders()) {
			return false;
		}
		TGMeasureHeader header = song.getMeasureHeader(index);
		TGMeasureHeader next = song.getMeasureHeader(index + 1);
		if (!header.getTimeSignature().isEqual(next.getTimeSignature()) || header.getTripletFeel() != next.getTripletFeel()
				|| header.getRepeatClose() > 0 || next.isRepeatOpen() || next.getRepeatAlternative() > 0 || next.hasMarker() || next.isLineBreak()) {
			return false;
		}
		for (TGDirection direction : header.getDirections()) {
			if (!direction.isSign()) return false;
		}
		for (TGDirection direction : next.getDirections()) {
			if (direction.isSign()) return false;
		}
		for (int t = 0; t < song.countTracks(); t++) {
			TGMeasure measure = song.getTrack(t).getMeasure(index);
			TGMeasure nextMeasure = song.getTrack(t).getMeasure(index + 1);
			if (measure.getClef() != nextMeasure.getClef() || measure.getClefShift() != nextMeasure.getClefShift() || measure.getKeySignature() != nextMeasure.getKeySignature()) {
				return false;
			}
		}
		return true;
	}

	private void scaleTempo(TGTempo tempo, double factor) {
		tempo.setValueBase(tempo.getPreciseRawValue() * factor, tempo.getBase(), tempo.isDotted());
	}

	/** @return value of tempo in the middle of the source, before it is multiplied */
	private double scaleAutomations(TGAutomationList source, TGAutomationList first, TGAutomationList second, long length, double tempo, double factor) {
		List<TGAutomation> items = new ArrayList<TGAutomation>(source.getItems());
		first.copyFrom(new TGAutomationList());
		second.copyFrom(new TGAutomationList());
		double middleTempo = tempo;
		for (TGAutomation item : items) {
			double value = (item.getType() == TGAutomationType.TEMPO ? item.getValue() * factor : item.getValue());
			long position = 2 * item.getPosition();
			if (position < length) {
				first.add(new TGAutomation(item.getType(), position, value, item.isGradual()));
			} else {
				second.add(new TGAutomation(item.getType(), position - length, value, item.isGradual()));
			}
			if (item.getType() == TGAutomationType.TEMPO && item.getPosition() > 0 && position <= length) {
				middleTempo = item.getValue();
			}
		}
		return middleTempo;
	}

	private void addHalf(TGAutomationList source, TGAutomationList target, long offset, double factor) {
		for (TGAutomation item : source.getItems()) {
			double value = (item.getType() == TGAutomationType.TEMPO ? item.getValue() * factor : item.getValue());
			target.add(new TGAutomation(item.getType(), offset + item.getPosition() / 2, value, item.isGradual()));
		}
	}

	private void locate(List<TGMeasureHeader> headers) {
		long start = TGDuration.getPreciseStartingPoint();
		for (int i = 0; i < headers.size(); i++) {
			headers.get(i).setNumber(i + 1);
			headers.get(i).setPreciseStart(start);
			start += headers.get(i).getPreciseLength();
		}
	}

	private TGMeasure createMeasure(TGMeasureHeader header, TGMeasure source) {
		TGMeasure measure = this.manager.getFactory().newMeasure(header);
		measure.setClef(source.getClef());
		measure.setClefShift(source.getClefShift());
		measure.setKeySignature(source.getKeySignature());
		return measure;
	}

	private void doubleBeats(TGMeasure source, TGMeasure first, TGMeasure second) {
		List<TGVoice> voices = new ArrayList<TGVoice>();
		List<List<TGDuration>> durations = new ArrayList<List<TGDuration>>();
		for (TGBeat beat : new ArrayList<TGBeat>(source.getBeats())) {
			long start = first.getPreciseStart() + 2 * (beat.getPreciseStart() - source.getPreciseStart());
			TGMeasure target = (start < second.getPreciseStart() ? first : second);
			beat.setPreciseStart(start);
			target.addBeat(beat);
			for (int v = 0; v < beat.countVoices(); v++) {
				TGVoice voice = beat.getVoice(v);
				if (!voice.isEmpty()) {
					voices.add(voice);
					durations.add(this.getDoubleDurations(voice.getDuration(), start, second.getPreciseStart()));
				}
			}
		}
		// long notes are written with several tied notes
		for (int i = 0; i < voices.size(); i++) {
			TGVoice voice = voices.get(i);
			long start = voice.getBeat().getPreciseStart();
			for (int d = 0; d < durations.get(i).size(); d++) {
				TGDuration duration = durations.get(i).get(d);
				if (d > 0) {
					this.addTiedNotes((start < second.getPreciseStart() ? first : second), start, voice, duration);
				}
				start += duration.getPreciseTime();
			}
			voice.getDuration().copyFrom(durations.get(i).get(0));
		}
		this.manager.getMeasureManager().orderBeats(first);
		this.manager.getMeasureManager().orderBeats(second);
	}

	private List<TGDuration> getDoubleDurations(TGDuration source, long start, long barline) {
		List<TGDuration> notes = new ArrayList<TGDuration>();
		TGDuration duration = source.clone(this.manager.getFactory());
		if (source.getValue() > TGDuration.WHOLE) {
			duration.setValue(source.getValue() / 2);
		} else {
			notes.add(source.clone(this.manager.getFactory()));
		}
		notes.add(duration);
		List<TGDuration> list = new ArrayList<TGDuration>();
		for (TGDuration note : notes) {
			long end = start + note.getPreciseTime();
			if (start < barline && end > barline) {
				list.addAll(this.split(barline - start));
				list.addAll(this.split(end - barline));
			} else {
				list.add(note);
			}
			start = end;
		}
		return list;
	}

	private List<TGDuration> split(long time) {
		TGDuration single = this.manager.getMeasureManager().findDuration(time, this.manager.getFactory().newDuration());
		if (single != null) {
			return Collections.singletonList(single);
		}
		List<TGDuration> list = TGDuration.splitPreciseDuration(time, TGDuration.WHOLE_PRECISE_DURATION, this.manager.getFactory());
		if (list == null || list.isEmpty()) {
			throw new IllegalArgumentException("duration can't be divided");
		}
		return list;
	}

	private void addTiedNotes(TGMeasure measure, long start, TGVoice source, TGDuration duration) {
		TGBeat beat = this.manager.getMeasureManager().getBeatPrecise(measure, start);
		if (beat == null) {
			beat = this.manager.getFactory().newBeat();
			beat.setPreciseStart(start);
			for (TGSpan span : source.getBeat().getSpans()) {
				beat.addSpan(span, false);
			}
			measure.addBeat(beat);
		}
		TGVoice voice = beat.getVoice(source.getIndex());
		voice.setEmpty(false);
		voice.setDirection(source.getDirection());
		voice.getDuration().copyFrom(duration);
		for (TGNote note : source.getNotes()) {
			TGNote tied = this.manager.getFactory().newNote();
			TGNoteEffect effect = note.getEffect();
			tied.setValue(note.getValue());
			tied.setString(note.getString());
			tied.setVelocity(note.getVelocity());
			tied.setColor(note.getColor());
			tied.setTiedNote(true);
			tied.getEffect().setVibrato(effect.isVibrato());
			tied.getEffect().setLetRing(effect.isLetRing());
			voice.addNote(tied);
		}
	}

	private void replace(TGSong song, List<TGMeasureHeader> headers, List<List<TGMeasure>> tracks) {
		while (song.countMeasureHeaders() > 0) {
			song.removeMeasureHeader(song.countMeasureHeaders() - 1);
		}
		for (TGMeasureHeader header : headers) {
			song.addMeasureHeader(header);
		}
		for (int t = 0; t < song.countTracks(); t++) {
			TGTrack track = song.getTrack(t);
			while (track.countMeasures() > 0) {
				track.removeMeasure(track.countMeasures() - 1);
			}
			for (TGMeasure measure : tracks.get(t)) {
				track.addMeasure(measure);
				this.manager.getMeasureManager().autoCompleteSilences(measure);
			}
		}
	}
}
