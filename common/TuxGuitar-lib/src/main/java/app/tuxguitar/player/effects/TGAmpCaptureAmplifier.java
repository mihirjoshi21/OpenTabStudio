package app.tuxguitar.player.effects;

import java.io.IOException;
import java.util.Arrays;

/** plays a {@link TGAmpCapture} at any sample rate, with a gain before it and about the same loudness after it */
public class TGAmpCaptureAmplifier implements TGEffectAmplifier {

	/** usual level of an electric guitar which was recorded directly, for which captures are made */
	private static final double INPUT = 0.35;
	private static final double GAIN = 20;	// decibels up and down
	private static final int GAINS = 5;	// for which the loudness is measured
	private static final double LOUDNESS = -3;	// decibels: distorted sounds seem to be louder
	private static final double SILENCE = 1e-7;

	private final TGAmpCapture.Network network;
	private final Resampler up;
	private final Resampler down;
	private final double rate;
	private final double[] volumes = new double[GAINS];
	private final float[] in = new float[TGAmpCapture.BLOCK];
	private final float[] out = new float[TGAmpCapture.BLOCK];
	private final double constantPart;
	private double constant;
	private double lastGain = -1;
	private int silent;
	private double open = 1;

	public TGAmpCaptureAmplifier(TGAmpCapture capture, double rate) throws IOException {
		this.rate = rate;
		this.network = capture.createNetwork();
		this.constantPart = 1 - Math.exp(-2 * Math.PI * 12 / capture.getRate());
		boolean same = (Math.abs(rate - capture.getRate()) < 0.5);
		this.up = (same ? null : new Resampler(rate, capture.getRate(), 0));
		// a few samples wait: the number of samples which come back is not always the same
		this.down = (same ? null : new Resampler(capture.getRate(), rate, 3));
		this.measure(capture.getRate());
		this.reset();
	}

	/** the loudness after the network, with notes of a guitar */
	private void measure(double rate) {
		int length = (int) (rate * 0.25);
		double[] notes = new double[length];
		double sum = 0;
		for (int n = 0; n < 3; n++) {
			for (int h = 1; h <= 8; h++) {
				double frequency = 110 * Math.pow(2, n * 7 / 12d) * h;
				for (int i = 0; i < length; i++) {
					notes[i] += Math.sin(2 * Math.PI * frequency * i / rate + h * n) * Math.exp(-i / rate * (4 + h)) / (3 * h);
				}
			}
		}
		for (double note : notes) {
			sum += note * note;
		}
		for (int g = 0; g < GAINS; g++) {
			this.network.reset();
			this.constant = 0;
			double gain = getGain(g / (GAINS - 1d));
			double result = 0;
			for (int start = 0; start + this.in.length <= length; start += this.in.length) {
				for (int i = 0; i < this.in.length; i++) {
					this.in[i] = (float) (notes[start + i] * gain);
				}
				this.network.process(this.in, this.out, this.in.length);
				for (float value : this.out) {
					double y = this.removeConstant(value);
					result += y * y;
				}
			}
			this.volumes[g] = Math.min(1000, Math.sqrt(sum / Math.max(1e-12, result))) * Math.pow(10, LOUDNESS / 20);
		}
	}

	private static double getGain(double gain) {
		return INPUT * Math.pow(10, (gain * 2 - 1) * GAIN / 20);
	}

	private double getVolume(double gain) {
		int index = Math.min(GAINS - 2, (int) (gain * (GAINS - 1)));
		double part = gain * (GAINS - 1) - index;
		return this.volumes[index] * Math.pow(this.volumes[index + 1] / this.volumes[index], part);
	}

	private double removeConstant(double value) {
		double x = value - this.network.getRest();
		this.constant += this.constantPart * (x - this.constant);
		return x - this.constant;
	}

	public void process(double[] samples, int length, double gain) {
		double before = (this.lastGain < 0 ? gain : this.lastGain);
		this.lastGain = gain;
		double in = getGain(before);
		double inChange = (getGain(gain) - in) / length;
		double volume = this.getVolume(before);
		double volumeChange = (this.getVolume(gain) - volume) / length;
		for (int i = 0; i < length; i++) {
			in += inChange;
			this.silent = (Math.abs(samples[i]) < SILENCE ? Math.min(this.silent + 1, 1 << 30) : 0);
			samples[i] *= in;
		}
		if (this.up == null) {
			this.run(samples, length);
		} else {
			this.up.add(samples, length);
			double[] block = this.up.result;
			for (int count = this.up.take(block, TGAmpCapture.BLOCK); count > 0; count = this.up.take(block, TGAmpCapture.BLOCK)) {
				this.run(block, count);
				this.down.add(block, count);
			}
			int count = this.down.take(samples, length);
			Arrays.fill(samples, count, length, 0);
		}
		// some networks make a soft noise without any sound
		boolean close = (this.silent > this.rate / 4);
		for (int i = 0; i < length; i++) {
			volume += volumeChange;
			this.open = (close ? this.open * 0.999 : 1);
			samples[i] *= volume * this.open;
		}
		this.open = (this.open < 1e-9 ? 0 : this.open);
	}

	private void run(double[] samples, int length) {
		for (int i = 0; i < length; i++) {
			this.in[i] = (float) samples[i];
		}
		this.network.process(this.in, this.out, length);
		for (int i = 0; i < length; i++) {
			samples[i] = this.removeConstant(this.out[i]);
		}
		this.constant = (Math.abs(this.constant) < 1e-15 ? 0 : this.constant);
	}

	public void reset() {
		this.network.reset();
		this.constant = 0;
		this.lastGain = -1;
		this.silent = 0;
		this.open = 1;
		if (this.up != null) {
			this.up.reset();
			this.down.reset();
		}
	}

	/** changes the sample rate while the sound is played */
	static class Resampler {

		static final int HALF = 16;	// samples on each side
		private static final int PHASES = 512;
		private static final int SIZE = 1024;

		private final double step;
		private final int missing;
		private final double[][] table = new double[PHASES + 1][2 * HALF];
		private final double[] memory = new double[SIZE];
		private final double[] result = new double[TGAmpCapture.BLOCK];
		private double position;
		private int end;

		/** @param missing silent samples at the start, in the new rate */
		Resampler(double from, double to, int missing) {
			this.step = from / to;
			this.missing = missing;
			double cut = Math.min(1, to / from) * 0.93;
			for (int p = 0; p <= PHASES; p++) {
				double sum = 0;
				for (int k = 0; k < 2 * HALF; k++) {
					double t = k - HALF + 1 - (double) p / PHASES;
					double x = Math.PI * t * cut;
					double w = t / HALF;
					this.table[p][k] = (Math.abs(x) < 1e-9 ? 1 : Math.sin(x) / x) * bessel(8 * Math.sqrt(Math.max(0, 1 - w * w)));
					sum += this.table[p][k];
				}
				for (int k = 0; k < 2 * HALF; k++) {
					this.table[p][k] /= sum;
				}
			}
			this.reset();
		}

		private static double bessel(double x) {
			double sum = 1;
			double part = 1;
			for (int i = 1; i < 40; i++) {
				part *= x * x / (4 * i * i);
				sum += part;
			}
			return sum;
		}

		void reset() {
			Arrays.fill(this.memory, 0);
			this.end = 2 * HALF + (int) Math.ceil(this.missing * this.step);
			this.position = this.end - HALF - this.missing * this.step;
		}

		void add(double[] samples, int length) {
			if (this.end + length > SIZE) {
				int start = (int) this.position - HALF;
				System.arraycopy(this.memory, start, this.memory, 0, this.end - start);
				this.position -= start;
				this.end -= start;
			}
			System.arraycopy(samples, 0, this.memory, this.end, length);
			this.end += length;
		}

		/** @return number of samples which were ready */
		int take(double[] out, int length) {
			int count = 0;
			while (count < length && (int) this.position + HALF < this.end) {
				int index = (int) this.position;
				double phase = (this.position - index) * PHASES;
				int p = (int) phase;
				double part = phase - p;
				double[] first = this.table[p];
				double[] second = this.table[p + 1];
				double sum = 0;
				for (int k = 0; k < 2 * HALF; k++) {
					sum += this.memory[index - HALF + 1 + k] * (first[k] + (second[k] - first[k]) * part);
				}
				out[count++] = sum;
				this.position += this.step;
			}
			return count;
		}
	}
}
