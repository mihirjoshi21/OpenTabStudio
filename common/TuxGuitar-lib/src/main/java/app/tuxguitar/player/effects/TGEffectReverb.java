package app.tuxguitar.player.effects;

/** room: 8 delays which feed each other. Only makes the part which is added to the sound */
class TGEffectReverb {

	private static final double[] DELAYS = { 0.0297, 0.0371, 0.0411, 0.0437, 0.0533, 0.0617, 0.0683, 0.0797 };
	private static final double[] DIFFUSERS = { 0.0047, 0.0036, 0.0127, 0.0093 };
	private static final double FIRST_DELAY = 0.012;
	private static final double SMALL = 1e-15;

	private final double rate;
	private final double[][] lines = new double[8][];
	private final int[] positions = new int[8];
	private final double[] damped = new double[8];
	private final double[] feedback = new double[8];
	private final double[] values = new double[8];
	private final double[][] diffusers = new double[DIFFUSERS.length][];
	private final int[] diffuserPositions = new int[DIFFUSERS.length];
	private final double[] firstDelay;
	private int firstPosition;
	private final TGEffectFilter lowCut;
	private final TGEffectValue size = new TGEffectValue(TGEffectChain.SPEED);
	private double damping;

	TGEffectReverb(double rate) {
		this.rate = rate;
		for (int i = 0; i < 8; i++) {
			this.lines[i] = new double[(int) Math.round(DELAYS[i] * rate)];
		}
		for (int i = 0; i < DIFFUSERS.length; i++) {
			this.diffusers[i] = new double[(int) Math.round(DIFFUSERS[i] * rate)];
		}
		this.firstDelay = new double[(int) Math.round(FIRST_DELAY * rate)];
		this.lowCut = new TGEffectFilter(rate).highPass(140, 0.7);
	}

	/** seconds until the sound is 60 dB softer */
	static double getTime(double size) {
		return 0.4 * Math.pow(12, size);
	}

	void setSize(double size) {
		this.size.setTarget(size);
	}

	void jump() {
		this.size.jump();
		this.updateSize();
	}

	private void updateSize() {
		double time = getTime(this.size.get());
		for (int i = 0; i < 8; i++) {
			this.feedback[i] = Math.pow(10, -3 * DELAYS[i] / time) / Math.sqrt(8);
		}
		this.damping = 1 - Math.exp(-2 * Math.PI * 5200 / this.rate);
	}

	void reset() {
		for (double[] line : this.lines) {
			java.util.Arrays.fill(line, 0);
		}
		for (double[] line : this.diffusers) {
			java.util.Arrays.fill(line, 0);
		}
		java.util.Arrays.fill(this.firstDelay, 0);
		java.util.Arrays.fill(this.damped, 0);
		this.lowCut.reset();
	}

	/** @param in is changed */
	void process(double[] in, int length, double[] left, double[] right) {
		if (this.size.step()) {
			this.updateSize();
		}
		this.lowCut.process(in, length);
		double[] v = this.values;
		for (int i = 0; i < length; i++) {
			double x = this.firstDelay[this.firstPosition];
			this.firstDelay[this.firstPosition] = in[i];
			this.firstPosition = (this.firstPosition + 1 == this.firstDelay.length ? 0 : this.firstPosition + 1);
			for (int d = 0; d < this.diffusers.length; d++) {
				double[] line = this.diffusers[d];
				int position = this.diffuserPositions[d];
				double old = line[position];
				double stored = x + 0.6 * old;
				line[position] = (stored < SMALL && stored > -SMALL ? 0 : stored);
				x = old - 0.6 * stored;
				this.diffuserPositions[d] = (position + 1 == line.length ? 0 : position + 1);
			}
			for (int d = 0; d < 8; d++) {
				this.damped[d] += this.damping * (this.lines[d][this.positions[d]] - this.damped[d]);
				v[d] = this.damped[d];
			}
			left[i] = 0.5 * (v[0] - v[2] + v[4] - v[6]);
			right[i] = 0.5 * (v[1] - v[3] + v[5] - v[7]);
			// each delay goes to all of them (Hadamard matrix)
			for (int half = 1; half < 8; half *= 2) {
				for (int a = 0; a < 8; a++) {
					if ((a & half) == 0) {
						double sum = v[a] + v[a + half];
						v[a + half] = v[a] - v[a + half];
						v[a] = sum;
					}
				}
			}
			for (int d = 0; d < 8; d++) {
				double value = v[d] * this.feedback[d] + ((d & 2) == 0 ? x : -x) * 0.5;
				this.lines[d][this.positions[d]] = (value < SMALL && value > -SMALL ? 0 : value);
				this.positions[d] = (this.positions[d] + 1 == this.lines[d].length ? 0 : this.positions[d] + 1);
			}
		}
	}
}
