// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.midi;

import app.tuxguitar.player.base.MidiSequenceParser;
import app.tuxguitar.song.models.TGDuration;

public class MidiSettings {

	public static final int DEFAULT_MAX_DURATION = TGDuration.SIXTEENTH;
	public static final int DEFAULT_MAX_DIVISION = 1;
	public static final boolean DEFAULT_QUANTIZATION = true;

	private int transpose;
	private int flags;
	private boolean quantization;
	private int maxDurationValue;	// min duration
	private int maxDivision;
	private boolean splitArticulations;
	private boolean splitDrums;

	public MidiSettings(){
		this.transpose = 0;
		this.flags = MidiSequenceParser.DEFAULT_EXPORT_FLAGS;
		this.quantization = DEFAULT_QUANTIZATION;
		this.maxDurationValue = DEFAULT_MAX_DURATION;
		this.maxDivision = DEFAULT_MAX_DIVISION;
	}

	public int getTranspose() {
		return this.transpose;
	}

	public void setTranspose(int transpose) {
		this.transpose = transpose;
	}

	public int getFlags() {
		return this.flags;
	}

	public void setFlags(int flags) {
		this.flags = flags;
	}

	public boolean getQuantization() {
		return this.quantization;
	}

	public void setQuantization(boolean quantization) {
		this.quantization = quantization;
	}

	public int getMaxDurationValue() {
		return this.maxDurationValue;
	}

	public void setMaxDurationValue(int value) {
		this.maxDurationValue = value;
	}

	public int getMaxDivision() {
		return this.maxDivision;
	}

	public void setMaxDivision(int maxDivision) {
		this.maxDivision = maxDivision;
	}

	/** export one track for each articulation (palm mute, vibrato...) */
	public boolean isSplitArticulations() {
		return this.splitArticulations;
	}

	public void setSplitArticulations(boolean splitArticulations) {
		this.splitArticulations = splitArticulations;
	}

	/** export one track for each part of the drum kit */
	public boolean isSplitDrums() {
		return this.splitDrums;
	}

	public void setSplitDrums(boolean splitDrums) {
		this.splitDrums = splitDrums;
	}

	public static MidiSettings getDefaults(){
		return new MidiSettings();
	}
}
