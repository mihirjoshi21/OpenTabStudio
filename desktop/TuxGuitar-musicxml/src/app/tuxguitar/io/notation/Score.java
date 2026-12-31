package app.tuxguitar.io.notation;

import java.util.ArrayList;
import java.util.List;

/** What all notation formats have in common. Readers create it, writers use it */
public class Score {

	/** duration of a quarter: a multiple of all usual tuplets */
	public static final long QUARTER = 64L * 9 * 5 * 7 * 11 * 13;
	public static final long WHOLE = 4 * QUARTER;
	private static final int SHORTEST = 64;

	public String title = "";
	public String composer = "";
	public final List<Part> parts = new ArrayList<Part>();

	public static class Part {
		public String name = "";
		public int program = 25;	// MIDI, from 0
		public boolean percussion;
		public final List<Measure> measures = new ArrayList<Measure>();

		public Part() {
			super();
		}

		public Part(String name) {
			this.name = name;
		}

		public Measure addMeasure() {
			Measure measure = new Measure();
			this.measures.add(measure);
			return measure;
		}
	}

	public static class Measure {
		public Integer key;			// number of sharps, or -number of flats. null if it is not modified
		public boolean minor;
		public int beats;			// 0 if time signature is not modified
		public int beatType;
		public String clef;			// sign and line, for example G2. null if it is not modified
		public int clefOctave;
		public double tempo;		// quarters per minute, 0 if it is not modified
		public boolean pickup;		// shorter first measure
		public boolean repeatStart;
		public int repeatEnd;		// total number of times, 0 if there is no repeat
		public int ending;			// bits, on all measures of the ending
		public final List<List<Event>> voices = new ArrayList<List<Event>>();

		public List<Event> voice(int index) {
			while (this.voices.size() <= index) {
				this.voices.add(new ArrayList<Event>());
			}
			return this.voices.get(index);
		}

		public long getDuration() {
			long duration = 0;
			for (List<Event> voice : this.voices) {
				duration = Math.max(duration, Score.getDuration(voice));
			}
			return duration;
		}
	}

	/** rest if there is no pitch */
	public static class Event {
		public final List<Pitch> pitches = new ArrayList<Pitch>();
		public int type = 4;		// 1: whole, 2: half, 4: quarter...
		public int dots;
		public int actual = 1;		// tuplet: 3 in the time of 2
		public int normal = 1;
		public boolean grace;
		public boolean hidden;		// rest which is not displayed
		public String chord;		// name
		public String lyric;		// syllable
		public boolean lyricContinues;	// word is not finished

		public long getDuration() {
			if (this.grace) {
				return 0;
			}
			long duration = WHOLE / this.type;
			return (2 * duration - (duration >> this.dots)) * this.normal / this.actual;
		}

		public boolean isRest() {
			return this.pitches.isEmpty();
		}

		public Event copy() {
			Event event = new Event();
			for (Pitch pitch : this.pitches) {
				event.pitches.add(pitch.copy());
			}
			event.type = this.type;
			event.dots = this.dots;
			event.actual = this.actual;
			event.normal = this.normal;
			event.grace = this.grace;
			event.hidden = this.hidden;
			event.chord = this.chord;
			event.lyric = this.lyric;
			event.lyricContinues = this.lyricContinues;
			return event;
		}

		/** @return false if there is no symbol for this duration */
		public boolean setDuration(long duration) {
			for (int type = 1; type <= SHORTEST; type *= 2) {
				for (int dots = 0; dots <= 2; dots++) {
					long base = WHOLE / type;
					if (2 * base - (base >> dots) == duration) {
						this.type = type;
						this.dots = dots;
						return true;
					}
				}
			}
			return false;
		}
	}

	public static class Pitch {
		public char step;		// C to B
		public int alter;
		public int octave;		// 4: middle C
		public boolean tieStart;
		public boolean tieStop;

		public Pitch(char step, int alter, int octave) {
			this.step = step;
			this.alter = alter;
			this.octave = octave;
		}

		public Pitch copy() {
			Pitch pitch = new Pitch(this.step, this.alter, this.octave);
			pitch.tieStart = this.tieStart;
			pitch.tieStop = this.tieStop;
			return pitch;
		}

		public int getMidi() {
			return 12 * (this.octave + 1) + SEMITONES[STEPS.indexOf(this.step)] + this.alter;
		}

		/** number of steps from C0 */
		public int getPosition() {
			return 7 * this.octave + STEPS.indexOf(this.step);
		}
	}

	public static final String STEPS = "CDEFGAB";
	private static final int[] SEMITONES = {0, 2, 4, 5, 7, 9, 11};
	private static final String SHARPS = "FCGDAEB";

	/** alteration of this step with a key signature */
	public static int getKeyAlter(int key, char step) {
		int index = SHARPS.indexOf(step);
		return (key > index ? 1 : 7 + key <= index ? -1 : 0);
	}

	public static Pitch getPitch(int midi, int key) {
		for (int alter : (key < 0 ? new int[] {0, -1} : new int[] {0, 1})) {
			for (char step : STEPS.toCharArray()) {
				if (Math.floorMod(SEMITONES[STEPS.indexOf(step)] + alter - midi, 12) == 0) {
					return new Pitch(step, alter, Math.floorDiv(midi - alter, 12) - 1);
				}
			}
		}
		throw new IllegalArgumentException();
	}

	/** @param name for example Bb, or F#. @return number of sharps, or -number of flats */
	public static int getMajorKey(char step, int alter) {
		return SHARPS.indexOf(Character.toUpperCase(step)) - 1 + 7 * alter;
	}

	/** name of the major key with this signature, for example Bb */
	public static String getMajorKeyName(int key) {
		int index = key + 1;
		return SHARPS.charAt(Math.floorMod(index, 7)) + (index < 0 ? "b" : index >= 7 ? "#" : "");
	}

	public static long getDuration(List<Event> events) {
		long duration = 0;
		for (Event event : events) {
			duration += event.getDuration();
		}
		return duration;
	}

	/** adds an event with any duration: several tied ones if needed. Type and dots of the event are not used */
	public static void add(List<Event> voice, Event event, long duration) {
		// duration without tuplet
		long rest = duration * event.actual / event.normal;
		if (event.grace || event.setDuration(rest)) {
			voice.add(event);
			return;
		}
		boolean first = true;
		while (rest >= WHOLE / SHORTEST) {
			Event part = event.copy();
			long length = WHOLE;
			while (length > rest) {
				length /= 2;
			}
			if (length + length / 2 <= rest) {
				length += length / 2;
			}
			part.setDuration(length);
			rest -= length;
			boolean last = (rest < WHOLE / SHORTEST);
			for (Pitch pitch : part.pitches) {
				pitch.tieStart = (last ? pitch.tieStart : true);
				pitch.tieStop = (first ? pitch.tieStop : true);
			}
			if (!first) {
				part.chord = null;
				part.lyric = null;
			}
			voice.add(part);
			first = false;
		}
	}

	/** a tie begins on a note: the next note with the same pitch is its end. Ties without end are removed */
	public void completeTies() {
		for (Part part : this.parts) {
			for (int v = 0; v < 8; v++) {
				Event previous = null;
				for (Measure measure : part.measures) {
					for (Event event : (v < measure.voices.size() ? measure.voices.get(v) : new ArrayList<Event>())) {
						if (event.grace) {
							continue;
						}
						for (Pitch pitch : event.pitches) {
							pitch.tieStop = false;
						}
						if (previous != null) {
							for (Pitch from : previous.pitches) {
								if (from.tieStart) {
									from.tieStart = false;
									for (Pitch to : event.pitches) {
										if (to.getMidi() == from.getMidi()) {
											from.tieStart = true;
											to.tieStop = true;
										}
									}
								}
							}
						}
						previous = event;
					}
				}
				if (previous != null) {
					previous.pitches.forEach(pitch -> pitch.tieStart = false);
				}
			}
		}
	}

	/** when only the number of notes of a tuplet is known: 3 in the time of 2, 5 in the time of 4... */
	public static int getNormal(int actual) {
		return (actual == 2 || actual == 4 ? 3 : actual == 8 ? 6 : Integer.highestOneBit(Math.max(1, actual - 1)));
	}

	/** @return number of events of the tuplet which begins with this event */
	public static int getTupletSize(List<Event> events, int from) {
		Event first = events.get(from);
		long total = 0;
		int count = 0;
		for (int i = from; i < events.size() && events.get(i).actual == first.actual && events.get(i).normal == first.normal && !events.get(i).grace; i++) {
			total += events.get(i).getDuration() * first.actual / first.normal;
			count ++;
			if (total % first.actual == 0 && total / first.actual <= WHOLE && WHOLE % (total / first.actual) == 0 && Long.bitCount(WHOLE / (total / first.actual)) == 1) {
				return count;
			}
		}
		return Math.max(1, count);
	}

	/** parts which can be written with notes */
	public List<Part> getPitchedParts() {
		List<Part> pitched = new ArrayList<Part>();
		for (Part part : this.parts) {
			if (!part.percussion) {
				pitched.add(part);
			}
		}
		return pitched;
	}
}
