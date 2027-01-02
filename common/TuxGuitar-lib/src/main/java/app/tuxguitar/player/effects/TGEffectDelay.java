package app.tuxguitar.player.effects;

/** repetitions of the sound. Only makes the part which is added to the sound */
class TGEffectDelay {

	private static final double CHANGE_TIME = 0.06;	// seconds to go from a length to another one
	private static final double SMALL = 1e-15;

	private final double[] left;
	private final double[] right;
	private final TGEffectValue feedback = new TGEffectValue(TGEffectChain.SPEED);
	private final double damping;
	private final double lowCut;
	private final double changeStep;
	private final double[] damped = new double[2];
	private final double[] low = new double[2];
	private int position;
	private int length;
	private int nextLength;
	private double change;	// 0: length, 1: nextLength
	private int wanted;

	TGEffectDelay(double rate) {
		int size = (int) Math.ceil(TGEffectChain.MAXIMUM_DELAY * rate) + 2;
		this.left = new double[size];
		this.right = new double[size];
		this.damping = 1 - Math.exp(-2 * Math.PI * 4500 / rate);
		this.lowCut = 1 - Math.exp(-2 * Math.PI * 90 / rate);
		this.changeStep = 1 / (CHANGE_TIME * rate);
	}

	/** @param length in samples */
	void set(double length, double feedback) {
		this.wanted = Math.max(1, Math.min(this.left.length - 1, (int) Math.round(length)));
		this.feedback.setTarget(feedback);
	}

	void jump() {
		this.feedback.jump();
		this.length = this.wanted;
		this.nextLength = this.wanted;
		this.change = 0;
	}

	void reset() {
		java.util.Arrays.fill(this.left, 0);
		java.util.Arrays.fill(this.right, 0);
		java.util.Arrays.fill(this.damped, 0);
		java.util.Arrays.fill(this.low, 0);
	}

	void process(double[] inLeft, double[] inRight, int count, double[] outLeft, double[] outRight) {
		this.feedback.step();
		if (this.change == 0 && this.wanted != this.length) {
			this.nextLength = this.wanted;
			this.change = this.changeStep;
		}
		for (int i = 0; i < count; i++) {
			outLeft[i] = this.process(this.left, 0, inLeft[i]);
			outRight[i] = this.process(this.right, 1, inRight[i]);
			this.position = (this.position + 1 == this.left.length ? 0 : this.position + 1);
			if (this.change > 0) {
				this.change += this.changeStep;
				if (this.change >= 1) {
					this.length = this.nextLength;
					this.change = 0;
				}
			}
		}
	}

	private double process(double[] line, int channel, double in) {
		double out = line[this.position >= this.length ? this.position - this.length : this.position - this.length + line.length];
		if (this.change > 0) {
			double next = line[this.position >= this.nextLength ? this.position - this.nextLength : this.position - this.nextLength + line.length];
			out += (next - out) * this.change;
		}
		// each repetition is a little darker
		this.damped[channel] += this.damping * (out - this.damped[channel]);
		this.low[channel] += this.lowCut * (this.damped[channel] - this.low[channel]);
		double value = in + this.feedback.get() * (this.damped[channel] - this.low[channel]);
		line[this.position] = (value < SMALL && value > -SMALL ? 0 : value);
		return out;
	}
}
