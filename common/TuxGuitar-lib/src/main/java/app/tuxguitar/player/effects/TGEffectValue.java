package app.tuxguitar.player.effects;

/** a value which moves to its target in some hundredths of a second: nothing is heard when a control is moved */
class TGEffectValue {

	private final double speed;
	private double value;
	private double target;
	private double previous;

	/** @param speed part of the way which is done at each step */
	TGEffectValue(double speed) {
		this.speed = speed;
	}

	void setTarget(double target) {
		this.target = target;
	}

	/** without moving */
	void jump() {
		this.value = this.target;
		this.previous = this.target;
	}

	/** @return true if the value has changed */
	boolean step() {
		this.previous = this.value;
		double distance = this.target - this.value;
		this.value = (Math.abs(distance) <= 1e-4 * Math.max(1e-3, Math.abs(this.target)) ? this.target : this.value + distance * this.speed);
		return (this.value != this.previous);
	}

	double get() {
		return this.value;
	}

	double getTarget() {
		return this.target;
	}

	/** value before the last step: sounds are interpolated between both */
	double getPrevious() {
		return this.previous;
	}

	boolean isZero() {
		return (this.value == 0 && this.target == 0 && this.previous == 0);
	}
}
