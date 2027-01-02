package app.tuxguitar.player.effects;

/** moves holes through the frequencies: the sound is added to itself after a chain of filters which only turn its phase */
class TGEffectPhaser {

	private static final int STAGES = 6;
	private static final double LOWEST = 180;
	private static final double HIGHEST = 2600;
	private static final double SMALL = 1e-15;

	private final double rate;
	private final double[][] memory = new double[2][STAGES];
	private final double[] last = new double[2];
	private double coefficient;
	private final TGEffectValue feedback = new TGEffectValue(TGEffectChain.SPEED);
	private double speed;
	private double phase;

	TGEffectPhaser(double rate) {
		this.rate = rate;
	}

	/** @param speed movements in a second @param feedback 0 to 1 */
	void set(double speed, double feedback) {
		this.speed = speed;
		this.feedback.setTarget(feedback);
	}

	void jump() {
		this.feedback.jump();
	}

	void reset() {
		java.util.Arrays.fill(this.memory[0], 0);
		java.util.Arrays.fill(this.memory[1], 0);
		java.util.Arrays.fill(this.last, 0);
	}

	private double getCoefficient(double phase) {
		double frequency = LOWEST * Math.pow(HIGHEST / LOWEST, 0.5 - 0.5 * Math.cos(phase));
		double t = Math.tan(Math.PI * Math.min(0.45, frequency / this.rate));
		return (t - 1) / (t + 1);
	}

	/** @param depth 0 to 1 */
	void process(double[] left, double[] right, int length, double depthBefore, double depth) {
		this.feedback.step();
		double before = (this.coefficient == 0 ? this.getCoefficient(this.phase) : this.coefficient);
		this.phase += 2 * Math.PI * this.speed * length / this.rate;
		this.phase = (this.phase > 2 * Math.PI ? this.phase - 2 * Math.PI : this.phase);
		this.coefficient = this.getCoefficient(this.phase);
		this.process(0, left, length, before, this.coefficient, depthBefore, depth);
		this.process(1, right, length, before, this.coefficient, depthBefore, depth);
	}

	private void process(int channel, double[] samples, int length, double a, double next, double depthBefore, double depth) {
		double[] z = this.memory[channel];
		double step = (next - a) / length;
		double depthStep = (depth - depthBefore) / length;
		double last = this.last[channel];
		double back = this.feedback.getPrevious();
		double backStep = (this.feedback.get() - back) / length;
		for (int i = 0; i < length; i++) {
			a += step;
			back += backStep;
			depthBefore += depthStep;
			double x = samples[i];
			double y = x + last * back;
			for (int s = 0; s < STAGES; s++) {
				double out = a * y + z[s];
				z[s] = y - a * out;
				y = out;
			}
			last = y;
			samples[i] = x + 0.5 * depthBefore * (y - x);
		}
		for (int s = 0; s < STAGES; s++) {
			z[s] = (Math.abs(z[s]) < SMALL ? 0 : z[s]);
		}
		this.last[channel] = (Math.abs(last) < SMALL ? 0 : last);
	}
}
