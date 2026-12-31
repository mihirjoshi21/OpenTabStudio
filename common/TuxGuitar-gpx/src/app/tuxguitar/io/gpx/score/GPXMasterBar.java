// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.gpx.score;

public class GPXMasterBar {
	private java.util.List<String> directions;
	private java.util.List<String[]> fermatas;


	private int[] barIds;
	private int[] time;

	private int repeatCount;
	private boolean repeatStart;
	private int accidentalCount;
	private String mode;
	private String tripletFeel;
	private int[] alternateEndings;
	private String markerText;

	public GPXMasterBar(){
		this.accidentalCount = 0;
		this.mode = null;
		this.alternateEndings = null;
	}

	public int[] getBarIds() {
		return this.barIds;
	}

	public void setBarIds(int[] barIds) {
		this.barIds = barIds;
	}

	public int[] getTime() {
		return time;
	}

	public void setTime(int[] time) {
		this.time = time;
	}

	public int getRepeatCount() {
		return repeatCount;
	}

	public void setRepeatCount(int repeatCount) {
		this.repeatCount = repeatCount;
	}

	public boolean isRepeatStart() {
		return repeatStart;
	}

	public void setRepeatStart(boolean repeatStart) {
		this.repeatStart = repeatStart;
	}

	public int getAccidentalCount() {
		return accidentalCount;
	}

	public void setAccidentalCount(int accidentalCount) {
		this.accidentalCount = accidentalCount;
	}

	public String getMode() {
		return mode;
	}

	public void setMode(String mode) {
		this.mode = mode;
	}

	public String getTripletFeel() {
		return this.tripletFeel;
	}

	public void setTripletFeel(String tripletFeel) {
		this.tripletFeel = tripletFeel;
	}

	public int[] getAlternateEndings() {
		return alternateEndings;
	}

	public void setAlternateEndings(int alternateEndings[]) {
		this.alternateEndings = alternateEndings;
	}

	public String getMarkerText() {
		return this.markerText;
	}

	public void setMarkerText(String text) {
		this.markerText = text;
	}

	public java.util.List<String> getDirections() {
		return this.directions;
	}

	public void setDirections(java.util.List<String> directions) {
		this.directions = directions;
	}

	public java.util.List<String[]> getFermatas() {
		return this.fermatas;
	}

	public void setFermatas(java.util.List<String[]> fermatas) {
		this.fermatas = fermatas;
	}
}
