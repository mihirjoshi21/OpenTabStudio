// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
/*
 * Created on 29-nov-2005
 *
 * TODO To change the template for this generated file go to
 * Window - Preferences - Java - Code Style - Code Templates
 */
package app.tuxguitar.song.models;

import java.math.BigDecimal;
import java.math.RoundingMode;

import app.tuxguitar.song.factory.TGFactory;

/**
 * @author julian
 *
 * TODO To change the template for this generated type comment go to
 * Window - Preferences - Java - Code Style - Code Templates
 */
public abstract class TGTempo {
	private static final int SECOND_IN_MILLIS = 1000;

	private double quarterValue;		// nb of quarters per minute
	private double rawValue;	// nb of base duration per minute
	private int base;
	private boolean dotted;

	public TGTempo(){
		this.quarterValue = 120;
		this.rawValue = this.quarterValue;
		this.base = TGDuration.QUARTER;
		this.dotted = false;
	}

	/** integer part of value, see getPreciseQuarterValue */
	public int getQuarterValue() {
		return Math.max(1, (int) this.quarterValue);
	}

	public double getPreciseQuarterValue() {
		return this.quarterValue;
	}

	public void setQuarterValue(double value) {
		this.setValueBase(value, TGDuration.QUARTER, false);
	}

	public void setValueBase(double rawValue, int base, boolean dotted) {
		this.quarterValue = rawValue * TGDuration.QUARTER / base;
		if (dotted) {
			this.quarterValue = this.quarterValue * 3 / 2;
		}
		this.rawValue = rawValue;
		this.base = base;
		this.dotted = dotted;
	}

	/** rounded value, see getPreciseRawValue */
	public int getRawValue() {
		return Math.max(1, (int) Math.round(this.rawValue));
	}

	public double getPreciseRawValue() {
		return this.rawValue;
	}

	/** value to display: decimals are only shown if there are some, e.g. "120" or "92.5" */
	public String getRawValueLabel() {
		return formatValue(this.rawValue);
	}

	public static String formatValue(double value) {
		return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}

	public int getBase() {
		return this.base;
	}

	public boolean isDotted() {
		return this.dotted;
	}

	public long getInMillis(){
		double millis = (60.00 / this.quarterValue * SECOND_IN_MILLIS);
		return (long)millis;
	}

	public long getTicksInMillis(long ticks) {
		return (long) (60.00 * 1000.00 * ticks / TGDuration.QUARTER_TIME / this.quarterValue);
	}

	public long getInUSQ(){
		double usq = ((60.00 / this.quarterValue * SECOND_IN_MILLIS) * 1000.00);
		return (long)usq;
	}

	public static TGTempo fromUSQ(TGFactory factory,int usq){
		double value = ((60.00 * SECOND_IN_MILLIS) / (usq / 1000.00));
		TGTempo tempo = factory.newTempo();
		tempo.setValueBase((int)value, TGDuration.QUARTER, false);
		return tempo;
	}

	public TGTempo clone(TGFactory factory){
		TGTempo tgTempo = factory.newTempo();
		tgTempo.copyFrom(this);
		return tgTempo;
	}

	public void copyFrom(TGTempo tempo){
		this.setValueBase(tempo.getPreciseRawValue(), tempo.getBase(), tempo.isDotted());
	}

	public boolean isEqual(TGTempo other) {
		return ( (other.rawValue == this.rawValue)
				&& (other.base == this.base)
				&& (other.dotted == this.dotted));
	}
}
