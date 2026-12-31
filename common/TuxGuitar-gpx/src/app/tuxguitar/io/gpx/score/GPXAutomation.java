// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.gpx.score;

public class GPXAutomation {
	private double decimalValue;
	private double decimalPosition;
	private Integer barOccurrence;	// synchronization points only
	private double frameOffset;


	private String type;
	private int barId;
	private int position;
	private boolean linear;
	private boolean visible;
	private int[] value;

	public GPXAutomation(){
		super();
	}

	public Integer getBarOccurrence() {
		return this.barOccurrence;
	}

	public double getFrameOffset() {
		return this.frameOffset;
	}

	public void setSyncPoint(int barOccurrence, double frameOffset) {
		this.barOccurrence = barOccurrence;
		this.frameOffset = frameOffset;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public int getBarId() {
		return barId;
	}

	public void setBarId(int barId) {
		this.barId = barId;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

	public boolean isLinear() {
		return linear;
	}

	public void setLinear(boolean linear) {
		this.linear = linear;
	}

	public boolean isVisible() {
		return visible;
	}

	public void setVisible(boolean visible) {
		this.visible = visible;
	}

	public int[] getValue() {
		return value;
	}

	public void setValue(int[] value) {
		this.value = value;
	}

	public double getDecimalValue() {
		return this.decimalValue;
	}

	public void setDecimalValue(double decimalValue) {
		this.decimalValue = decimalValue;
	}

	public double getDecimalPosition() {
		return this.decimalPosition;
	}

	public void setDecimalPosition(double decimalPosition) {
		this.decimalPosition = decimalPosition;
	}
}
