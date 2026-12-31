package app.tuxguitar.song.models;

/**
 * Change of a value (tempo, volume, pan) at a given position in a measure. Instances can not be modified.
 */
public class TGAutomation {

	private final TGAutomationType type;
	private final long position;
	private final double value;
	private final boolean gradual;

	/**
	 * @param position in ticks, relative to start of measure
	 * @param gradual if true, value is progressively modified until next change is reached
	 */
	public TGAutomation(TGAutomationType type, long position, double value, boolean gradual) {
		this.type = type;
		this.position = Math.max(0, position);
		this.value = Math.min(Math.max(value, type.getMinimum()), type.getMaximum());
		this.gradual = gradual;
	}

	public TGAutomationType getType() {
		return this.type;
	}

	public long getPosition() {
		return this.position;
	}

	public double getValue() {
		return this.value;
	}

	public boolean isGradual() {
		return this.gradual;
	}
}
