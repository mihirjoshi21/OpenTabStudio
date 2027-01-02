package app.tuxguitar.player.effects;

/** doubles the number of samples, or divides it by 2, without frequencies which were not there */
class TGEffectHalfBand {

	private static final double WINDOW = 8.5;	// Kaiser window: other frequencies are about 85 dB softer

	private final int size;
	private final double[] taps;	// one of 2 taps, the other ones are zero except the middle one
	private final double[] filtered;	// each sample is written twice, so that the last ones are always in order
	private final double[] delayed;
	private int position;

	/** @param size the filter has 4 x size - 1 taps */
	TGEffectHalfBand(int size) {
		this.size = size;
		this.taps = new double[2 * size];
		this.filtered = new double[4 * size];
		this.delayed = new double[4 * size];
		int middle = 2 * size - 1;
		double sum = 0;
		for (int j = 0; j < this.taps.length; j++) {
			double x = 2 * j - middle;
			double position = x / (middle + 1);
			this.taps[j] = Math.sin(Math.PI * x / 2) / (Math.PI * x) * bessel(WINDOW * Math.sqrt(1 - position * position)) / bessel(WINDOW);
			sum += this.taps[j];
		}
		for (int j = 0; j < this.taps.length; j++) {
			this.taps[j] *= 0.5 / sum;
		}
	}

	private static double bessel(double x) {
		double sum = 1;
		double term = 1;
		for (int i = 1; i < 40; i++) {
			term *= (x / 2 / i) * (x / 2 / i);
			sum += term;
		}
		return sum;
	}

	void reset() {
		for (int i = 0; i < this.filtered.length; i++) {
			this.filtered[i] = 0;
			this.delayed[i] = 0;
		}
	}

	private double filter(double[] samples, int start) {
		double sum = 0;
		int last = this.taps.length - 1;
		for (int j = 0; j < this.size; j++) {
			sum += this.taps[j] * (samples[start + j] + samples[start + last - j]);	// both sides are the same
		}
		return sum;
	}

	void up(double[] in, int length, double[] out) {
		int count = this.taps.length;
		for (int i = 0; i < length; i++) {
			this.position = (this.position == 0 ? count - 1 : this.position - 1);
			this.filtered[this.position] = in[i];
			this.filtered[this.position + count] = in[i];
			out[2 * i] = 2 * this.filter(this.filtered, this.position);
			out[2 * i + 1] = this.filtered[this.position + this.size - 1];
		}
	}

	/** @param length of the result */
	void down(double[] in, int length, double[] out) {
		int count = this.taps.length;
		for (int i = 0; i < length; i++) {
			this.position = (this.position == 0 ? count - 1 : this.position - 1);
			this.delayed[this.position] = in[2 * i];
			this.delayed[this.position + count] = in[2 * i];
			this.filtered[this.position] = in[2 * i + 1];
			this.filtered[this.position + count] = in[2 * i + 1];
			out[i] = this.filter(this.filtered, this.position) + 0.5 * this.delayed[this.position + this.size - 1];
		}
	}
}
