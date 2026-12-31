package app.tuxguitar.io.notation;

import java.util.List;
import java.util.TreeMap;

import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;

/** Position in one voice, for formats where bar lines are not written: measures are created from time signatures */
class Timeline {

	final Part part;
	int voice;
	int measure;	// index
	long position;	// in measure
	TreeMap<Integer, int[]> times;	// time signatures of all parts, null if each part has its own ones

	Timeline(Part part, int voice, int measure, long position) {
		this.part = part;
		this.voice = voice;
		this.measure = measure;
		this.position = position;
	}

	Measure getMeasure() {
		while (this.part.measures.size() <= this.measure) {
			this.part.addMeasure();
		}
		return this.part.measures.get(this.measure);
	}

	long getCapacity(int index, long pickup) {
		if (index == 0 && pickup > 0) {
			return pickup;
		}
		if (this.times != null) {
			int[] time = (this.times.floorEntry(index) == null ? new int[] {4, 4} : this.times.floorEntry(index).getValue());
			return Score.WHOLE * time[0] / time[1];
		}
		long capacity = Score.WHOLE;
		for (int m = 0; m <= index && m < this.part.measures.size(); m++) {
			Measure each = this.part.measures.get(m);
			if (each.beats > 0) {
				capacity = Score.WHOLE * each.beats / each.beatType;
			}
		}
		return capacity;
	}

	/** event is split if it is longer than the measure */
	void add(Event event, long duration, long pickup) {
		long rest = duration;
		boolean first = true;
		do {
			List<Event> events = this.getMeasure().voice(this.voice);
			long gap = this.position - Score.getDuration(events);
			if (gap > 0) {
				Event hidden = new Event();
				hidden.hidden = true;
				Score.add(events, hidden, gap);
			}
			long length = Math.min(rest, this.getCapacity(this.measure, pickup) - this.position);
			Event part = (length == rest && first ? event : event.copy());
			rest -= length;
			boolean last = (rest <= 0);
			for (Score.Pitch pitch : part.pitches) {
				pitch.tieStart |= !last;
			}
			if (!first) {
				part.chord = null;
				part.lyric = null;
			}
			Score.add(events, part, length);
			first = false;
			this.position += length;
			if (this.position >= this.getCapacity(this.measure, pickup)) {
				this.measure ++;
				this.position = 0;
			}
		} while (rest > 0);
	}
}
