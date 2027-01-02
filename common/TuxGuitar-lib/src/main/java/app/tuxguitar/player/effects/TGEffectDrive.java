package app.tuxguitar.player.effects;

/**
 * Overdrive and distortion. The sound is bent by 1 to 3 stages, like the ones of an amplifier. This creates frequencies which
 * are too high for the sample rate: they are avoided with 8 times more samples, and with the mean of the curve between 2 samples.
 */
class TGEffectDrive {

	static final int SOFT = 0;
	static final int CRUNCH = 1;
	static final int HIGH = 2;
	static final int FUZZ = 3;
	static final int FILE = 4;	// an amp capture: another class plays it

	private static final int TIMES = 8;

	/** for each type: low frequencies which are removed first, gain in decibels without and with full drive, for each stage, and asymmetry */
	private static final double[] LOW_CUT = { 90, 130, 190, 45 };
	private static final double[][] GAIN = { { 2, 32 }, { 4, 28 }, { 14, 36 }, { 24, 50 } };
	private static final double[][] SECOND_GAIN = { null, { 4, 16 }, { 16, 22 }, { 18, 24 } };
	private static final double[][] THIRD_GAIN = { null, null, { 8, 14 }, null };
	private static final double[] BIAS = { 0.25, 0.3, 0.2, 0.7 };
	/** limits of frequencies between stages */
	private static final double LOW_BETWEEN = 90;
	private static final double[] HIGH_BETWEEN = { 7500, 7500, 7500, 13000 };
	/** correction of the loudness in decibels, for 0, 25, 50, 75 and 100% of drive */
	static final double[][] LOUDNESS = { { 1.1, -3.8, -6.6, -8.0, -8.7 }, { -0.6, -5.2, -7.5, -8.5, -8.9 }, { -8.3, -8.6, -8.9, -9.0, -9.1 }, { -5.1, -5.2, -5.2, -5.3, -5.3 } };

	private final double rate;
	private final TGEffectValue gain = new TGEffectValue(TGEffectChain.SPEED);
	private final TGEffectValue tone = new TGEffectValue(TGEffectChain.SPEED);
	private final TGEffectHalfBand[] up = { new TGEffectHalfBand(11), new TGEffectHalfBand(5), new TGEffectHalfBand(4) };
	private final TGEffectHalfBand[] down = { new TGEffectHalfBand(11), new TGEffectHalfBand(5), new TGEffectHalfBand(4) };
	private final double[] twice = new double[2 * TGEffectChain.STEP];
	private final double[] fourTimes = new double[4 * TGEffectChain.STEP];
	private final double[] eightTimes = new double[TIMES * TGEffectChain.STEP];
	private final TGEffectFilter lowCut;
	private final TGEffectFilter toneFilter;
	private final TGEffectFilter constantCut;
	private final TGEffectFilter scoop;	// a fuzz has few middle frequencies
	private final double lowBetween;
	private double highBetween;
	private final double[] last = new double[3];	// last value before each stage
	private final double[] low = new double[3];
	private final double[] high = new double[3];
	private int type;

	TGEffectDrive(double rate) {
		this.rate = rate;
		this.lowCut = new TGEffectFilter(rate);
		this.toneFilter = new TGEffectFilter(rate);
		this.constantCut = new TGEffectFilter(rate).highPass(25, 0.7);
		this.lowBetween = 1 - Math.exp(-2 * Math.PI * LOW_BETWEEN / (rate * TIMES));
		this.scoop = new TGEffectFilter(rate).peak(850, 0.6, -11);
		this.setType(SOFT);
	}

	/** makes a click: has to be called during a silence */
	void setType(int type) {
		this.type = type;
		this.highBetween = 1 - Math.exp(-2 * Math.PI * HIGH_BETWEEN[type] / (this.rate * TIMES));
		this.lowCut.highPass(LOW_CUT[type], 0.6);
		this.reset();
	}

	/** @param gain 0 to 1 @param tone 0 to 1 */
	void set(double gain, double tone) {
		this.gain.setTarget(gain);
		this.tone.setTarget(tone);
	}

	void jump() {
		this.gain.jump();
		this.tone.jump();
		this.updateTone();
	}

	private void updateTone() {
		this.toneFilter.lowPass(1800 * Math.pow(2, this.tone.get() * 2.8), 0.6);
	}

	void reset() {
		for (int i = 0; i < 3; i++) {
			this.up[i].reset();
			this.down[i].reset();
			this.last[i] = this.getBias(i);	// a silence stays a silence
			this.low[i] = 0;
			this.high[i] = 0;
		}
		this.lowCut.reset();
		this.toneFilter.reset();
		this.constantCut.reset();
		this.scoop.reset();
	}

	private double getBias(int stage) {
		return (stage == 1 ? -BIAS[this.type] : BIAS[this.type]);
	}

	private static double between(double[] limits, double part) {
		return Math.pow(10, (limits[0] + (limits[1] - limits[0]) * part) / 20);
	}

	private static double getLoudness(int type, double gain) {
		int index = Math.min(3, (int) (gain * 4));
		double part = gain * 4 - index;
		return Math.pow(10, (LOUDNESS[type][index] * (1 - part) + LOUDNESS[type][index + 1] * part) / 20);
	}

	void process(double[] samples, int length) {
		double gainBefore = this.gain.get();
		this.gain.step();
		if (this.tone.step()) {
			this.updateTone();
		}
		this.lowCut.process(samples, length);
		this.up[0].up(samples, length, this.twice);
		this.up[1].up(this.twice, 2 * length, this.fourTimes);
		this.up[2].up(this.fourTimes, 4 * length, this.eightTimes);
		int count = TIMES * length;
		this.bend(0, count, between(GAIN[this.type], gainBefore), between(GAIN[this.type], this.gain.get()));
		if (SECOND_GAIN[this.type] != null) {
			this.bend(1, count, between(SECOND_GAIN[this.type], gainBefore), between(SECOND_GAIN[this.type], this.gain.get()));
		}
		if (THIRD_GAIN[this.type] != null) {
			this.bend(2, count, between(THIRD_GAIN[this.type], gainBefore), between(THIRD_GAIN[this.type], this.gain.get()));
		}
		this.down[2].down(this.eightTimes, 4 * length, this.fourTimes);
		this.down[1].down(this.fourTimes, 2 * length, this.twice);
		this.down[0].down(this.twice, length, samples);
		this.constantCut.process(samples, length);
		this.toneFilter.process(samples, length);
		if (this.type == FUZZ) {
			this.scoop.process(samples, length);
		}
		double volume = getLoudness(this.type, gainBefore);
		double change = (getLoudness(this.type, this.gain.get()) - volume) / length;
		for (int i = 0; i < length; i++) {
			volume += change;
			samples[i] *= volume;
		}
	}

	/** the curve is x / sqrt(1 + x x). Its mean between a and b is (a + b) / (sqrt(1 + a a) + sqrt(1 + b b)) */
	private void bend(int stage, int count, double gain, double lastGain) {
		double[] samples = this.eightTimes;
		double change = (lastGain - gain) / count;
		double bias = this.getBias(stage);
		double constant = bias / Math.sqrt(1 + bias * bias);
		double low = this.low[stage];
		double high = this.high[stage];
		double before = this.last[stage];
		double rootBefore = Math.sqrt(1 + before * before);
		for (int i = 0; i < count; i++) {
			gain += change;
			double x = samples[i];
			if (stage > 0) {
				low += this.lowBetween * (x - low);
				x -= low;
			}
			x = x * gain + bias;
			double root = Math.sqrt(1 + x * x);
			double y = (x + before) / (root + rootBefore) - constant;
			before = x;
			rootBefore = root;
			high += this.highBetween * (y - high);
			samples[i] = high;
		}
		this.low[stage] = low;
		this.high[stage] = high;
		this.last[stage] = before;
	}
}
