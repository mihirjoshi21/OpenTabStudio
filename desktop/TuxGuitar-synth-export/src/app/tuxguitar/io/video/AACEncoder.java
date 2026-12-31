package app.tuxguitar.io.video;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Simple AAC-LC encoder: 44100 Hz, stereo, 16 bits. The same quality is kept during the whole song */
class AACEncoder {

	static final int SAMPLE_RATE = 44100;
	/** samples of a frame */
	static final int FRAME = 1024;
	/** silence before the first sample when it is decoded. All encoders have this delay, and some players expect it */
	static final int DELAY = 2112;

	private static final int CHANNELS = 2;
	private static final int MAX_BITS = 6144 * CHANNELS;
	private static final int MAX_VALUE = 8191;
	private static final int MAX_SCALE_CHANGE = 60;
	private static final double MAX_FREQUENCY = 16000;
	private static final double LOWEST_NOISE = 4096;		// not audible with 16 bits
	private static final int SECTION_BITS = 9;
	private static final int NO_CODE = 1 << 20;

	private final double[] window = new double[2 * FRAME];
	private final int bands;

	AACEncoder() {
		for (int i = 0; i < this.window.length; i++) {
			this.window[i] = Math.sin(Math.PI * (i + 0.5) / this.window.length);
		}
		int count = 0;
		while (AACTables.BANDS[count + 1] * SAMPLE_RATE / (2.0 * FRAME) <= MAX_FREQUENCY) {
			count ++;
		}
		this.bands = count;
	}

	/** object type 2 (LC), 44100 Hz, 2 channels */
	static byte[] getConfiguration() {
		return new byte[] {0x12, 0x10};
	}

	/** @param samples left, right, left... */
	List<byte[]> encode(short[] samples) {
		List<byte[]> frames = new ArrayList<byte[]>();
		int length = samples.length / CHANNELS;
		for (int start = -DELAY; start < length; start += FRAME) {
			double[][] spectrum = new double[CHANNELS][];
			for (int c = 0; c < CHANNELS; c++) {
				double[] input = new double[2 * FRAME];
				for (int i = Math.max(0, -start); i < input.length && start + i < length; i++) {
					input[i] = samples[(start + i) * CHANNELS + c] * this.window[i];
				}
				spectrum[c] = transform(input);
			}
			frames.add(this.encodeFrame(spectrum));
		}
		return frames;
	}

	/** modified discrete cosine transform */
	static double[] transform(double[] input) {
		int size = input.length;
		double[] real = new double[size];
		double[] imaginary = new double[size];
		int shift = Integer.numberOfLeadingZeros(size) + 1;
		for (int i = 0; i < size; i++) {
			int target = Integer.reverse(i) >>> shift;
			real[target] = input[i] * Math.cos(Math.PI * i / size);
			imaginary[target] = -input[i] * Math.sin(Math.PI * i / size);
		}
		for (int half = 1; half < size; half *= 2) {
			for (int k = 0; k < half; k++) {
				double cos = Math.cos(Math.PI * k / half);
				double sin = -Math.sin(Math.PI * k / half);
				for (int i = k; i < size; i += 2 * half) {
					double a = real[i + half] * cos - imaginary[i + half] * sin;
					double b = real[i + half] * sin + imaginary[i + half] * cos;
					real[i + half] = real[i] - a;
					imaginary[i + half] = imaginary[i] - b;
					real[i] += a;
					imaginary[i] += b;
				}
			}
		}
		double[] output = new double[size / 2];
		double offset = 0.5 + size / 4.0;
		for (int k = 0; k < output.length; k++) {
			double angle = 2 * Math.PI * offset * (k + 0.5) / size;
			output[k] = 2 * (real[k] * Math.cos(angle) + imaginary[k] * Math.sin(angle));
		}
		return output;
	}

	private byte[] encodeFrame(double[][] spectrum) {
		for (int reduction = 0; ; reduction += 2) {
			BitWriter bits = new BitWriter();
			bits.write(1, 3);			// 2 channels
			bits.write(0, 4);
			bits.write(1, 1);			// with a common window
			bits.write(0, 1);
			bits.write(0, 2);
			bits.write(0, 1);
			bits.write(this.bands, 6);
			bits.write(0, 1);
			bits.write(0, 2);
			for (int c = 0; c < CHANNELS; c++) {
				this.writeChannel(bits, spectrum[c], reduction);
			}
			bits.write(7, 3);
			if (bits.getBits() <= MAX_BITS) {
				return bits.toBytes();
			}
		}
	}

	/** scale factors are chosen from the noise which can be hidden by the sound of each band */
	private int[] getScales(double[] spectrum, int reduction) {
		int[] scales = new int[this.bands];
		for (int b = 0; b < this.bands; b++) {
			double energy = 0;
			double highest = 0;
			for (int i = AACTables.BANDS[b]; i < AACTables.BANDS[b + 1]; i++) {
				energy += spectrum[i] * spectrum[i];
				highest = Math.max(highest, Math.abs(spectrum[i]));
			}
			energy /= AACTables.BANDS[b + 1] - AACTables.BANDS[b];
			double frequency = AACTables.BANDS[b] * SAMPLE_RATE / (2.0 * FRAME);
			double ratio = (frequency < 5000 ? 27 : frequency < 10000 ? 20 : 14);
			double noise = Math.max(LOWEST_NOISE, energy * Math.pow(10, -ratio / 10));
			double level = Math.max(1, Math.sqrt(Math.max(energy, noise)));
			double step = Math.pow(0.75 * Math.sqrt(12 * noise) / Math.pow(level, 0.25), 4.0 / 3);
			step = Math.max(step, highest / Math.pow(MAX_VALUE - 1, 4.0 / 3));
			scales[b] = Math.max(0, Math.min(255, (int) Math.floor(100 + 4 * Math.log(step) / Math.log(2)) + reduction));
		}
		for (int b = this.bands - 2; b >= 0; b--) {
			scales[b] = Math.min(scales[b], scales[b + 1] + MAX_SCALE_CHANGE);
		}
		for (int b = 1; b < this.bands; b++) {
			scales[b] = Math.min(scales[b], scales[b - 1] + MAX_SCALE_CHANGE);
		}
		return scales;
	}

	private void writeChannel(BitWriter bits, double[] spectrum, int reduction) {
		int[] scales = this.getScales(spectrum, reduction);
		int[] values = new int[FRAME];
		for (int b = 0; b < this.bands; b++) {
			double step = Math.pow(2, 0.25 * (scales[b] - 100));
			for (int i = AACTables.BANDS[b]; i < AACTables.BANDS[b + 1]; i++) {
				int value = Math.min(MAX_VALUE, (int) (Math.pow(Math.abs(spectrum[i]) / step, 0.75) + 0.4054));
				values[i] = (spectrum[i] < 0 ? -value : value);
			}
		}
		int[] books = this.getBooks(values);
		int gain = 100;
		for (int b = this.bands - 1; b >= 0; b--) {
			gain = (books[b] != 0 ? scales[b] : gain);
		}
		bits.write(gain, 8);
		for (int b = 0; b < this.bands; ) {
			int end = b;
			while (end < this.bands && books[end] == books[b]) {
				end ++;
			}
			bits.write(books[b], 4);
			int length = end - b;
			while (length >= 31) {
				bits.write(31, 5);
				length -= 31;
			}
			bits.write(length, 5);
			b = end;
		}
		int previous = gain;
		for (int b = 0; b < this.bands; b++) {
			if (books[b] != 0) {
				int index = scales[b] - previous + MAX_SCALE_CHANGE;
				bits.write(AACTables.SCALE_CODES[index], AACTables.SCALE_BITS[index]);
				previous = scales[b];
			}
		}
		bits.write(0, 3);			// no other tool
		for (int b = 0; b < this.bands; b++) {
			if (books[b] != 0) {
				writeBand(bits, values, b, books[b]);
			}
		}
	}

	/** the best codebook of each band, one section contains all following bands which have the same one */
	private int[] getBooks(int[] values) {
		int count = AACTables.CODES.length + 1;
		int[][] origins = new int[this.bands][count];
		int[] costs = new int[count];
		for (int b = 0; b < this.bands; b++) {
			int best = 0;
			for (int book = 1; book < count; book++) {
				best = (costs[book] < costs[best] ? book : best);
			}
			int[] next = new int[count];
			for (int book = 0; book < count; book++) {
				boolean change = (b == 0 || costs[book] > costs[best] + SECTION_BITS);
				origins[b][book] = (change ? best : book);
				next[book] = Math.min(NO_CODE, (change ? costs[best] + SECTION_BITS : costs[book]) + writeBand(null, values, b, book));
			}
			costs = next;
		}
		int book = 0;
		for (int i = 1; i < count; i++) {
			book = (costs[i] < costs[book] ? i : book);
		}
		int[] books = new int[this.bands];
		for (int b = this.bands - 1; b >= 0; b--) {
			books[b] = book;
			book = origins[b][book];
		}
		return books;
	}

	/** @param bits null to count them only. @return number of bits */
	private static int writeBand(BitWriter bits, int[] values, int band, int book) {
		int highest = 0;
		for (int i = AACTables.BANDS[band]; i < AACTables.BANDS[band + 1]; i++) {
			highest = Math.max(highest, Math.abs(values[i]));
		}
		if (book == 0) {
			return (highest == 0 ? 0 : NO_CODE);
		}
		int limit = AACTables.HIGHEST[book - 1];
		if (highest > limit && limit < 16) {
			return NO_CODE;
		}
		boolean signed = (book == 1 || book == 2 || book == 5 || book == 6);
		int size = (book <= 4 ? 4 : 2);
		int total = 0;
		for (int i = AACTables.BANDS[band]; i < AACTables.BANDS[band + 1]; i += size) {
			int index = 0;
			for (int j = i; j < i + size; j++) {
				index = index * (signed ? 2 * limit + 1 : limit + 1) + (signed ? values[j] + limit : Math.min(limit, Math.abs(values[j])));
			}
			total += AACTables.BITS[book - 1][index];
			if (bits != null) {
				bits.write(AACTables.CODES[book - 1][index], AACTables.BITS[book - 1][index]);
			}
			for (int j = i; j < i + size && !signed; j++) {
				if (values[j] != 0) {
					total ++;
					if (bits != null) {
						bits.write(values[j] < 0 ? 1 : 0, 1);
					}
				}
			}
			for (int j = i; j < i + size && limit == 16; j++) {
				int value = Math.abs(values[j]);
				if (value >= 16) {
					// 1110 and 7 bits: 128 to 255
					int length = 31 - Integer.numberOfLeadingZeros(value);
					total += length - 3 + length;
					if (bits != null) {
						bits.write((1 << (length - 3)) - 2, length - 3);
						bits.write(value - (1 << length), length);
					}
				}
			}
		}
		return total;
	}

	static short[] toSamples(byte[] audio, boolean bigEndian) {
		short[] samples = new short[audio.length / 2];
		for (int i = 0; i < samples.length; i++) {
			samples[i] = (short) (bigEndian ? (audio[2 * i] << 8) | (audio[2 * i + 1] & 0xFF) : (audio[2 * i + 1] << 8) | (audio[2 * i] & 0xFF));
		}
		return Arrays.copyOf(samples, samples.length - samples.length % CHANNELS);
	}
}
