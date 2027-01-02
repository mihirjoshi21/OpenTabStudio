package app.tuxguitar.player.effects;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** recorded response of a speaker cabinet, from a WAV file with 1 or 2 channels and 8, 16, 24 or 32 bits */
public class TGImpulseResponse {

	/** the end of a longer file is not used */
	public static final double MAXIMUM_LENGTH = 0.2;
	private static final int MAXIMUM_BYTES = 64 * 1024 * 1024;

	private final double rate;
	private final double[][] channels;
	private double resultRate;
	private double[][] results;

	private TGImpulseResponse(double rate, double[][] channels) {
		this.rate = rate;
		this.channels = channels;
	}

	public static TGImpulseResponse read(InputStream stream) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int count;
		while ((count = stream.read(buffer)) > 0 && bytes.size() < MAXIMUM_BYTES) {
			bytes.write(buffer, 0, count);
		}
		return read(bytes.toByteArray());
	}

	private static long number(byte[] data, int offset, int length) {
		long value = 0;
		for (int i = length - 1; i >= 0; i--) {
			value = (value << 8) | (data[offset + i] & 0xff);
		}
		return value;
	}

	private static boolean isText(byte[] data, int offset, String text) {
		for (int i = 0; i < text.length(); i++) {
			if (data[offset + i] != text.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	/** @throws IOException with a message for the user */
	public static TGImpulseResponse read(byte[] data) throws IOException {
		if (data.length < 20 || !isText(data, 0, "RIFF") || !isText(data, 8, "WAVE")) {
			throw new IOException("This is not a WAV file");
		}
		int format = 0;
		int channelCount = 0;
		int bits = 0;
		long rate = 0;
		long position = 12;
		while (position + 8 <= data.length) {
			int offset = (int) position;
			long size = number(data, offset + 4, 4);
			int start = offset + 8;
			if (isText(data, offset, "fmt ") && size >= 16 && start + 16 <= data.length) {
				format = (int) number(data, start, 2);
				channelCount = (int) number(data, start + 2, 2);
				rate = number(data, start + 4, 4);
				bits = (int) number(data, start + 14, 2);
				if (format == 0xfffe && size >= 26 && start + 26 <= data.length) {
					format = (int) number(data, start + 24, 2);	// the real format of an "extensible" file
				}
			} else if (isText(data, offset, "data") && channelCount > 0) {
				return read(data, start, (int) Math.min(size, data.length - start), format, channelCount, rate, bits);
			}
			position = start + size + (size & 1);
		}
		throw new IOException("This WAV file is damaged");
	}

	private static TGImpulseResponse read(byte[] data, int start, int size, int format, int channelCount, long rate, int bits) throws IOException {
		boolean integer = (format == 1 && (bits == 8 || bits == 16 || bits == 24 || bits == 32));
		boolean real = (format == 3 && (bits == 32 || bits == 64));
		if ((!integer && !real) || rate < 8000 || rate > 400000 || channelCount > 64) {
			throw new IOException("This kind of WAV file is not supported");
		}
		int bytes = bits / 8;
		int length = Math.min(size / (bytes * channelCount), (int) Math.ceil((MAXIMUM_LENGTH + 0.05) * rate));
		double[][] channels = new double[Math.min(2, channelCount)][length];
		double loudest = 0;
		for (int i = 0; i < length; i++) {
			for (int c = 0; c < channels.length; c++) {
				int offset = start + (i * channelCount + c) * bytes;
				long value = number(data, offset, bytes);
				double sample;
				if (real) {
					sample = (bits == 32 ? Float.intBitsToFloat((int) value) : Double.longBitsToDouble(value));
				} else if (bits == 8) {
					sample = (value - 128) / 128d;
				} else {
					sample = (value << (64 - bits)) / 9223372036854775808d;
				}
				if (Double.isNaN(sample) || Double.isInfinite(sample)) {
					throw new IOException("This WAV file is damaged");
				}
				channels[c][i] = sample;
				loudest = Math.max(loudest, Math.abs(sample));
			}
		}
		if (loudest < 1e-6) {
			throw new IOException("This WAV file is silent");
		}
		return new TGImpulseResponse(rate, channels);
	}

	public boolean isStereo() {
		return (this.channels.length > 1);
	}

	/** seconds which are used */
	public double getLength() {
		return Math.min(MAXIMUM_LENGTH, this.channels[0].length / this.rate);
	}

	/** @return response for sounds with this sample rate, as loud as the usual cabinet */
	synchronized double[] getSamples(int channel, double rate) {
		if (this.results == null || this.resultRate != rate) {
			double[][] results = new double[this.channels.length][];
			double volume = 0;
			for (int c = 0; c < results.length; c++) {
				results[c] = this.resample(this.channels[c], rate);
				volume += TGEffectCabinet.getVolume(results[c], rate) / results.length;
			}
			for (double[] result : results) {
				for (int i = 0; i < result.length; i++) {
					result[i] *= volume;
				}
			}
			this.results = results;
			this.resultRate = rate;
		}
		return this.results[channel];
	}

	private double[] resample(double[] samples, double rate) {
		int length = Math.max(1, (int) Math.min(Math.round(samples.length * rate / this.rate), Math.round(MAXIMUM_LENGTH * rate)));
		double[] result = new double[length];
		double cut = Math.min(1, rate / this.rate) * (rate == this.rate ? 1 : 0.95);
		int reach = (int) Math.ceil(32 / cut);
		for (int i = 0; i < length; i++) {
			if (rate == this.rate) {
				result[i] = samples[i];
				continue;
			}
			// sum of the nearest samples (windowed sinc)
			double position = i * this.rate / rate;
			int middle = (int) Math.floor(position);
			double sum = 0;
			for (int j = Math.max(0, middle - reach); j <= Math.min(samples.length - 1, middle + reach); j++) {
				double x = position - j;
				double window = 0.5 + 0.5 * Math.cos(Math.PI * Math.max(-1, Math.min(1, x / (reach + 1))));
				sum += samples[j] * window * (Math.abs(x) < 1e-9 ? cut : Math.sin(Math.PI * x * cut) / (Math.PI * x));
			}
			result[i] = sum;
		}
		// no click where a long file is cut
		int fade = Math.min(length, (int) (0.01 * rate));
		if (samples.length / this.rate > MAXIMUM_LENGTH) {
			for (int i = 0; i < fade; i++) {
				result[length - 1 - i] *= i / (double) fade;
			}
		}
		return result;
	}
}
