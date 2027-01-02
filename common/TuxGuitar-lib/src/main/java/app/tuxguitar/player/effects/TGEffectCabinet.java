package app.tuxguitar.player.effects;

/** speaker in a box: some filters for usual sizes, or a recorded response */
class TGEffectCabinet {

	static final int FILE = 5;

	/** loudness of each type in decibels */
	static final double[] LOUDNESS = { -0.1, -2.5, -3.0, 0.9, 3.2 };

	private final double rate;
	private TGEffectFilter[] filters;
	private TGEffectConvolution convolution;
	private double volume;

	TGEffectCabinet(double rate) {
		this.rate = rate;
		this.set(0, null);
	}

	/** makes a click: has to be called during a silence. @param response null if the type is not a file, or if the file is not there */
	void set(int type, double[] response) {
		this.convolution = (type == FILE && response != null ? new TGEffectConvolution(response) : null);
		int filters = (type == FILE ? 1 : type);	// without its file, the medium one
		this.filters = createFilters(this.rate, filters);
		this.volume = (this.convolution != null ? 1 : Math.pow(10, LOUDNESS[filters] / 20));
	}

	private static TGEffectFilter filter(double rate) {
		return new TGEffectFilter(rate);
	}

	private static TGEffectFilter[] createFilters(double rate, int type) {
		switch (type) {
			case 0:	// small, open at the back: thin and clear
				return new TGEffectFilter[] { filter(rate).highPass(120, 0.8), filter(rate).peak(430, 0.9, -4), filter(rate).peak(3000, 0.9, 5), filter(rate).lowPass(7200, 0.9), filter(rate).lowPass(8500, 0.6) };
			case 1:	// medium: many middle frequencies
				return new TGEffectFilter[] { filter(rate).highPass(85, 0.8), filter(rate).peak(170, 1.1, 1.5), filter(rate).peak(900, 0.7, 2.5), filter(rate).peak(2300, 1, 4),
					filter(rate).lowPass(4700, 0.95), filter(rate).lowPass(5600, 0.6) };
			case 2:	// large, closed: deep, hollow in the middle
				return new TGEffectFilter[] { filter(rate).highPass(60, 1.2), filter(rate).peak(115, 1, 7), filter(rate).peak(480, 0.7, -8), filter(rate).peak(2900, 1.4, 5),
					filter(rate).lowPass(4400, 1), filter(rate).lowPass(5000, 0.6) };
			case 3:	// for a bass guitar: dark
				return new TGEffectFilter[] { filter(rate).highPass(36, 0.8), filter(rate).peak(85, 1, 4), filter(rate).peak(500, 0.8, -3), filter(rate).lowPass(2100, 0.8), filter(rate).lowPass(2800, 0.6) };
			default:	// very small, as in a radio: only the middle
				return new TGEffectFilter[] { filter(rate).highPass(420, 0.8), filter(rate).highPass(330, 0.7), filter(rate).peak(1400, 1.3, 6), filter(rate).lowPass(2900, 0.9), filter(rate).lowPass(3000, 0.7) };
		}
	}

	void reset() {
		for (TGEffectFilter filter : this.filters) {
			filter.reset();
		}
		if (this.convolution != null) {
			this.convolution.reset();
		}
	}

	void process(double[] samples, int length) {
		if (this.convolution != null) {
			this.convolution.process(samples, length);
			return;
		}
		for (TGEffectFilter filter : this.filters) {
			filter.process(samples, length);
		}
		for (int i = 0; i < length; i++) {
			samples[i] *= this.volume;
		}
	}

	/** @return correction which gives a recorded response the loudness of the medium cabinet, for a sound with the frequencies of a guitar */
	static double getVolume(double[] response, double rate) {
		double own = 0;
		double wanted = 0;
		TGEffectFilter[] filters = createFilters(rate, 1);
		for (double frequency = 80; frequency < 6000; frequency *= 1.0595) {
			double re = 0;
			double im = 0;
			double stepRe = Math.cos(2 * Math.PI * frequency / rate);
			double stepIm = -Math.sin(2 * Math.PI * frequency / rate);
			double wRe = 1;
			double wIm = 0;
			for (double value : response) {
				re += value * wRe;
				im += value * wIm;
				double next = wRe * stepRe - wIm * stepIm;
				wIm = wRe * stepIm + wIm * stepRe;
				wRe = next;
			}
			double gain = 1;
			for (TGEffectFilter filter : filters) {
				gain *= filter.getGain(frequency);
			}
			double weight = (frequency < 1000 ? 1 : 1000 / frequency);	// high frequencies of a guitar are softer
			own += (re * re + im * im) * weight;
			wanted += gain * gain * weight;
		}
		return (own > 0 ? Math.sqrt(wanted / own) * Math.pow(10, LOUDNESS[1] / 20) : 0);
	}
}
