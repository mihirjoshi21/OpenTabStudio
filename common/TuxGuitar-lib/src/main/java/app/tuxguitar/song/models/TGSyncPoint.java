package app.tuxguitar.song.models;

/** Links a position of a measure with a time of the audio track */
public class TGSyncPoint {

	private final int occurrence;
	private final double position;
	private final double time;

	/**
	 * @param occurrence 0 when the measure is played for the first time, 1 when it is repeated...
	 * @param position in the measure, from 0 (included) to 1 (excluded)
	 * @param time in milliseconds. It can be negative if the audio track starts later
	 */
	public TGSyncPoint(int occurrence, double position, double time) {
		this.occurrence = Math.max(0, occurrence);
		this.position = (position >= 0 && position < 1 ? position : 0);
		this.time = time;
	}

	public int getOccurrence() {
		return this.occurrence;
	}

	public double getPosition() {
		return this.position;
	}

	public double getTime() {
		return this.time;
	}
}
