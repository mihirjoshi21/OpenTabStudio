package app.tuxguitar.player.effects;

/** filter of the second order, for one channel. Formulas are the usual ones of the "Audio EQ Cookbook" */
class TGEffectFilter {

	private static final double SMALL = 1e-18;

	private final double rate;
	private double b0 = 1;
	private double b1;
	private double b2;
	private double a1;
	private double a2;
	private double z1;
	private double z2;

	TGEffectFilter(double rate) {
		this.rate = rate;
	}

	private double angle(double frequency) {
		return 2 * Math.PI * Math.min(frequency, this.rate * 0.47) / this.rate;
	}

	private TGEffectFilter set(double b0, double b1, double b2, double a0, double a1, double a2) {
		this.b0 = b0 / a0;
		this.b1 = b1 / a0;
		this.b2 = b2 / a0;
		this.a1 = a1 / a0;
		this.a2 = a2 / a0;
		return this;
	}

	TGEffectFilter lowPass(double frequency, double q) {
		double w = this.angle(frequency);
		double cos = Math.cos(w);
		double alpha = Math.sin(w) / (2 * q);
		return this.set((1 - cos) / 2, 1 - cos, (1 - cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
	}

	TGEffectFilter highPass(double frequency, double q) {
		double w = this.angle(frequency);
		double cos = Math.cos(w);
		double alpha = Math.sin(w) / (2 * q);
		return this.set((1 + cos) / 2, -1 - cos, (1 + cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
	}

	TGEffectFilter peak(double frequency, double q, double decibels) {
		double w = this.angle(frequency);
		double cos = Math.cos(w);
		double alpha = Math.sin(w) / (2 * q);
		double a = Math.pow(10, decibels / 40);
		return this.set(1 + alpha * a, -2 * cos, 1 - alpha * a, 1 + alpha / a, -2 * cos, 1 - alpha / a);
	}

	TGEffectFilter lowShelf(double frequency, double decibels) {
		double w = this.angle(frequency);
		double cos = Math.cos(w);
		double a = Math.pow(10, decibels / 40);
		double beta = 2 * Math.sqrt(a) * Math.sin(w) / 2 * Math.sqrt(2);
		return this.set(a * (a + 1 - (a - 1) * cos + beta), 2 * a * (a - 1 - (a + 1) * cos), a * (a + 1 - (a - 1) * cos - beta),
			a + 1 + (a - 1) * cos + beta, -2 * (a - 1 + (a + 1) * cos), a + 1 + (a - 1) * cos - beta);
	}

	TGEffectFilter highShelf(double frequency, double decibels) {
		double w = this.angle(frequency);
		double cos = Math.cos(w);
		double a = Math.pow(10, decibels / 40);
		double beta = 2 * Math.sqrt(a) * Math.sin(w) / 2 * Math.sqrt(2);
		return this.set(a * (a + 1 + (a - 1) * cos + beta), -2 * a * (a - 1 + (a + 1) * cos), a * (a + 1 + (a - 1) * cos - beta),
			a + 1 - (a - 1) * cos + beta, 2 * (a - 1 - (a + 1) * cos), a + 1 - (a - 1) * cos - beta);
	}

	void process(double[] samples, int length) {
		double z1 = this.z1;
		double z2 = this.z2;
		for (int i = 0; i < length; i++) {
			double x = samples[i];
			double y = this.b0 * x + z1;
			z1 = this.b1 * x - this.a1 * y + z2;
			z2 = this.b2 * x - this.a2 * y;
			samples[i] = y;
		}
		// very small numbers make some processors slow
		this.z1 = (Math.abs(z1) < SMALL ? 0 : z1);
		this.z2 = (Math.abs(z2) < SMALL ? 0 : z2);
	}

	void reset() {
		this.z1 = 0;
		this.z2 = 0;
	}

	/** loudness of this frequency, 1 if it is not changed */
	double getGain(double frequency) {
		double w = 2 * Math.PI * frequency / this.rate;
		double re = this.b0 + this.b1 * Math.cos(w) + this.b2 * Math.cos(2 * w);
		double im = this.b1 * Math.sin(w) + this.b2 * Math.sin(2 * w);
		double reA = 1 + this.a1 * Math.cos(w) + this.a2 * Math.cos(2 * w);
		double imA = this.a1 * Math.sin(w) + this.a2 * Math.sin(2 * w);
		return Math.sqrt((re * re + im * im) / (reA * reA + imA * imA));
	}
}
