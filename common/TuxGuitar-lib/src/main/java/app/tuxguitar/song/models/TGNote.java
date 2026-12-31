// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
/*
 * Created on 23-nov-2005
 *
 * TODO To change the template for this generated file go to
 * Window - Preferences - Java - Code Style - Code Templates
 */
package app.tuxguitar.song.models;

import app.tuxguitar.song.factory.TGFactory;

/**
 * @author julian
 *
 * TODO To change the template for this generated type comment go to Window - Preferences - Java - Code Style - Code Templates
 */
public abstract class TGNote implements Comparable<TGNote>{
	private int value;		// fret number
	private int velocity;
	private int string;
	private boolean tiedNote;
	private TGNoteEffect effect;
	private TGVoice voice;
	private TGFingering leftFinger;		// null if not defined
	private TGFingering rightFinger;	// null if not defined
	private TGColor color;	// null: default color
	private boolean cautionaryAccidental;	// always display accidental, in parentheses if it is redundant
	private boolean altEnharmonic;	// set this to true to change enharmonic representation (e.g. to change A# into Bb)

	public TGNote(TGFactory factory) {
		this.value = 0;
		this.velocity = TGVelocities.DEFAULT;
		this.string = 1;
		this.tiedNote = false;
		this.effect = factory.newEffect();
		this.altEnharmonic = false;
	}

	public int getValue() {
		return this.value;
	}

	public void setValue(int value) {
		this.value = value;
	}

	public int getVelocity() {
		return this.velocity;
	}

	public void setVelocity(int velocity) {
		this.velocity = velocity;
	}

	public int getString() {
		return this.string;
	}

	public void setString(int string) {
		this.string = string;
	}

	public boolean isTiedNote() {
		return this.tiedNote;
	}

	public void setTiedNote(boolean tiedNote) {
		this.tiedNote = tiedNote;
	}

	public TGNoteEffect getEffect() {
		return this.effect;
	}

	public void setEffect(TGNoteEffect effect) {
		this.effect = effect;
	}

	public TGVoice getVoice() {
		return this.voice;
	}

	public void setVoice(TGVoice voice) {
		this.voice = voice;
	}

	public boolean isAltEnharmonic() {
		return this.altEnharmonic;
	}

	public void toggleAltEnharmonic() {
		this.altEnharmonic = !this.altEnharmonic;
	}

	public void resetAltEnharmonic() {
		this.altEnharmonic = false;
	}

	public TGFingering getFinger(boolean leftHand) {
		return (leftHand ? this.leftFinger : this.rightFinger);
	}

	public void setFinger(boolean leftHand, TGFingering finger) {
		if (finger != null && finger.isLeftHand() != leftHand) {
			throw new IllegalArgumentException(finger.getCode());
		}
		if (leftHand) {
			this.leftFinger = finger;
		} else {
			this.rightFinger = finger;
		}
	}

	/** @return null if note has default color */
	public TGColor getColor() {
		return this.color;
	}

	public void setColor(TGColor color) {
		this.color = color;
	}

	public boolean isCautionaryAccidental() {
		return this.cautionaryAccidental;
	}

	public void setCautionaryAccidental(boolean cautionaryAccidental) {
		this.cautionaryAccidental = cautionaryAccidental;
	}

	public TGNote clone(TGFactory factory){
		TGNote note = factory.newNote();
		note.setValue(getValue());
		note.setVelocity(getVelocity());
		note.setString(getString());
		note.setTiedNote(isTiedNote());
		note.setEffect(getEffect().clone(factory));
		note.altEnharmonic = isAltEnharmonic();
		note.color = (this.color == null ? null : this.color.clone(factory));
		note.leftFinger = this.leftFinger;
		note.rightFinger = this.rightFinger;
		note.cautionaryAccidental = this.cautionaryAccidental;
		return note;
	}

	// sort by "value": sort by fret number, useful to sort notes on the same string only
	public int compareTo(TGNote note) {
		return Integer.valueOf(this.value).compareTo(Integer.valueOf(note.getValue()));
	}
}