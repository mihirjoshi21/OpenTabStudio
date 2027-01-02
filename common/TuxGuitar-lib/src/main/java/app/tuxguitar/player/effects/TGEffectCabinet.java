package app.tuxguitar.player.effects;

/** speaker in a box: some filters for usual sizes, or a recorded response */
class TGEffectCabinet {

	static final int FILE = 4;

	/** loudness of each type in decibels */
	static final double[] LOUDNESS = { -1.7, -2, -2.1, -0.3 };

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
			case 0:	// small, open at the back: few low frequencies, clear
				return new TGEffectFilter[] { filter(rate).highPass(95, 0.8), filter(rate).peak(170, 1, 2.5), filter(rate).peak(480, 0.9, -3), filter(rate).peak(2600, 1, 4.5),
					filter(rate).peak(4200, 2.5, -2), filter(rate).lowPass(5600, 0.9), filter(rate).lowPass(6500, 0.6) };
			case 1:	// medium
				return new TGEffectFilter[] { filter(rate).highPass(80, 0.9), filter(rate).peak(125, 1.1, 2.5), filter(rate).peak(420, 0.8, -3.5), filter(rate).peak(2300, 1, 4),
					filter(rate).peak(3600, 2, 1.5), filter(rate).lowPass(4900, 0.95), filter(rate).lowPass(5800, 0.6) };
			case 2:	// large, closed: deep, less high frequencies
				return new TGEffectFilter[] { filter(rate).highPass(68, 1.1), filter(rate).peak(110, 1.2, 3.5), filter(rate).peak(400, 0.8, -4), filter(rate).peak(1900, 0.9, 2.5),
					filter(rate).peak(3200, 1.8, 3), filter(rate).lowPass(4500, 1), filter(rate).lowPass(5400, 0.6) };
			default:	// for a bass guitar
				return new TGEffectFilter[] { filter(rate).highPass(38, 0.8), filter(rate).peak(75, 1, 2.5), filter(rate).peak(450, 0.8, -3), filter(rate).peak(1600, 1, 2.5),
					filter(rate).lowPass(3800, 0.8), filter(rate).lowPass(4800, 0.6) };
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
