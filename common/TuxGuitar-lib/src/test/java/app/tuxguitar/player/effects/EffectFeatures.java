package app.tuxguitar.player.effects;

import java.util.Arrays;

/**
 * What can be heard of some effects, as numbers, and how far two of them are from each other.
 * Distance 1 is a clear difference: each feature is divided by a step which is easy to hear, and the largest result counts.
 */
public class EffectFeatures {

	public static final String[] NAMES = { "tone", "sustain", "punch", "moving", "width", "tail", "dirt" };
	/** tone: decibels, mean difference of 7 bands. Sustain: decibels which a note has lost after 1 s. Punch: loudest sample of the riff, in decibels over its loudness.
	 * Moving: decibels up and down of a held note, in the bands. Width: part of the sound which is different left and right. Tail: decibels, 0.35 s after the note.
	 * Dirt: decibels of new frequencies when 2 pure tones are played */
	private static final double[] STEPS = { 4, 5, 4, 2, 0.25, 15, 10 };

	private static final int RATE = 44100;
	private static final double[] EDGES = { 60, 120, 250, 500, 1000, 2000, 4000, 8000 };
	private static final double FLOOR = -35;	// softer parts of the sound do not count

	private final double[] bands;
	private final double[] values = new double[7];

	/** @param riff left and right @param note one which is held, then a silence @param noteEnd in seconds */
	public EffectFeatures(TGEffectSettings settings, double tempo, float[][] riff, float[][] note, double noteEnd) {
		float[][] sound = process(settings, tempo, riff, 0);
		float[][] held = process(settings, tempo, note, 1);
		this.bands = levels(sum(sound), 0, sound[0].length);
		double loudness = power(sound[0], 0, sound[0].length) + power(sound[1], 0, sound[0].length);
		double loudest = 1e-9;
		double side = 0;
		for (int i = 0; i < sound[0].length; i++) {
			loudest = Math.max(loudest, Math.max(Math.abs(sound[0][i]), Math.abs(sound[1][i])));
			side += Math.pow(sound[0][i] - sound[1][i], 2) / 2 / sound[0].length;
		}
		this.values[2] = decibels(loudest * loudest) - decibels(loudness / 2);
		this.values[4] = Math.sqrt(side / loudness);
		float[] middle = sum(held);
		double start = decibels(power(middle, at(0.1), at(0.25)));
		this.values[1] = decibels(power(middle, at(0.95), at(1.25))) - start;
		this.values[5] = Math.max(-50, decibels(power(held[0], at(noteEnd + 0.35), at(noteEnd + 0.6))) - decibels(power(held[0], at(noteEnd - 0.4), at(noteEnd - 0.1))));
		this.values[3] = moving(middle, noteEnd);
		this.values[6] = dirt(settings, tempo);
	}

	private static int at(double seconds) {
		return (int) (seconds * RATE);
	}

	private static float[][] process(TGEffectSettings settings, double tempo, float[][] in, double tail) {
		TGEffectChain chain = new TGEffectChain(RATE);
		chain.setTempo(tempo);
		chain.set(settings, null);
		int length = in[0].length + at(tail);
		float[][] out = { Arrays.copyOf(in[0], length), Arrays.copyOf(in[1], length) };
		chain.process(out[0], out[1], length);
		return out;
	}

	private static float[] sum(float[][] sound) {
		float[] result = new float[sound[0].length];
		for (int i = 0; i < result.length; i++) {
			result[i] = (sound[0][i] + sound[1][i]) / 2;
		}
		return result;
	}

	private static double decibels(double power) {
		return 10 * Math.log10(power + 1e-12);
	}

	private static double power(float[] samples, int from, int to) {
		double sum = 0;
		for (int i = from; i < to; i++) {
			sum += samples[i] * samples[i];
		}
		return sum / (to - from);
	}

	private static float[] band(float[] samples, int band) {
		double[] x = new double[samples.length];
		for (int i = 0; i < x.length; i++) {
			x[i] = samples[i];
		}
		for (double q : new double[] { 0.54, 1.31 }) {
			new TGEffectFilter(RATE).highPass(EDGES[band], q).process(x, x.length);
			new TGEffectFilter(RATE).lowPass(EDGES[band + 1], q).process(x, x.length);
		}
		float[] result = new float[x.length];
		for (int i = 0; i < x.length; i++) {
			result[i] = (float) x[i];
		}
		return result;
	}

	private static double dirt(TGEffectSettings settings, double tempo) {
		double[] tones = { 196, 294 };
		float[][] in = new float[2][RATE];
		for (int i = 0; i < RATE; i++) {
			in[0][i] = in[1][i] = (float) (0.1 * Math.sin(2 * Math.PI * tones[0] * i / RATE) + 0.1 * Math.sin(2 * Math.PI * tones[1] * i / RATE));
		}
		float[] out = sum(process(settings, tempo, in, 0));
		int start = RATE / 2;
		double all = 0;
		double old = 0;
		for (int i = start; i < RATE; i++) {
			all += Math.pow(out[i] * window(i - start), 2);
		}
		for (double tone : tones) {
			for (int d = -12; d <= 12; d++) {	// chorus and tremolo make it a little wider
				double re = 0;
				double im = 0;
				for (int i = start; i < RATE; i++) {
					double angle = 2 * Math.PI * (tone + 2 * d) * i / RATE;
					re += out[i] * window(i - start) * Math.cos(angle);
					im += out[i] * window(i - start) * Math.sin(angle);
				}
				old += 2 * (re * re + im * im) / (RATE - start);
			}
		}
		return Math.max(FLOOR, decibels(Math.max(0, all - old)) - decibels(all));
	}

	private static double window(int i) {
		return 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (RATE / 2));
	}

	/** of the bands, compared with their sum */
	private static double[] levels(float[] samples, int from, int to) {
		double[] result = new double[EDGES.length - 1];
		double sum = 0;
		for (int b = 0; b < result.length; b++) {
			result[b] = power(band(samples, b), from, to);
			sum += result[b];
		}
		for (int b = 0; b < result.length; b++) {
			result[b] = Math.max(FLOOR, decibels(result[b]) - decibels(sum));
		}
		return result;
	}

	/** the note fades in a straight line (in decibels): what moves around it */
	private static double moving(float[] note, double noteEnd) {
		int frame = at(0.04);
		int first = at(0.35) / frame;
		int count = at(noteEnd - 0.1) / frame - first;
		double result = 0;
		double weights = 0;
		for (int b = 0; b < EDGES.length - 1; b++) {
			float[] band = band(note, b);
			double weight = Math.max(0, decibels(power(band, first * frame, (first + count) * frame)) - decibels(power(note, first * frame, (first + count) * frame)) + 30);
			double[] level = new double[count];
			for (int i = 0; i < count; i++) {
				level[i] = decibels(power(band, (first + i) * frame, (first + i + 1) * frame));
			}
			double x = (count - 1) / 2d;
			double y = Arrays.stream(level).average().orElse(0);
			double xy = 0;
			double xx = 0;
			for (int i = 0; i < count; i++) {
				xy += (i - x) * (level[i] - y);
				xx += (i - x) * (i - x);
			}
			double square = 0;
			for (int i = 0; i < count; i++) {
				square += Math.pow(level[i] - y - xy / xx * (i - x), 2) / count;
			}
			result += weight * Math.sqrt(square);
			weights += weight;
		}
		return result / Math.max(1e-9, weights);
	}

	/** difference of one feature, 1 is clear */
	public double difference(EffectFeatures other, int feature) {
		if (feature > 0) {
			return Math.abs(this.values[feature] - other.values[feature]) / STEPS[feature];
		}
		double sum = 0;
		for (int b = 0; b < this.bands.length; b++) {
			sum += Math.pow(this.bands[b] - other.bands[b], 2);
		}
		return Math.sqrt(sum / this.bands.length) / STEPS[0];
	}

	/** @return feature which is the most different one */
	public int mainDifference(EffectFeatures other) {
		int best = 0;
		for (int i = 1; i < NAMES.length; i++) {
			best = (this.difference(other, i) > this.difference(other, best) ? i : best);
		}
		return best;
	}

	public double distance(EffectFeatures other) {
		return this.difference(other, this.mainDifference(other));
	}

	public String toString() {
		StringBuilder text = new StringBuilder();
		for (double band : this.bands) {
			text.append(String.format("%4.0f", band));
		}
		for (int i = 1; i < NAMES.length; i++) {
			text.append(String.format(i == 4 ? " | %s %.2f" : " | %s %.1f", NAMES[i], this.values[i]));
		}
		return text.toString();
	}
}
