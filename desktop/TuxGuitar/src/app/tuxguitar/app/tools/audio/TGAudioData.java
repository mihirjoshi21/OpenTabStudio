package app.tuxguitar.app.tools.audio;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Decoded audio file */
public class TGAudioData {

	private final short[] samples;
	private final int channels;
	private final float frameRate;

	/** @param samples one after the other for each channel */
	public TGAudioData(short[] samples, int channels, float frameRate) {
		this.samples = samples;
		this.channels = channels;
		this.frameRate = frameRate;
	}

	/** wav, aiff, mp3, ogg */
	public static TGAudioData decode(byte[] file) throws IOException, UnsupportedAudioFileException {
		AudioInputStream encoded = AudioSystem.getAudioInputStream(new ByteArrayInputStream(file));
		AudioFormat format = encoded.getFormat();
		if (format.getChannels() < 1 || format.getSampleRate() <= 0) {
			throw new UnsupportedAudioFileException();
		}
		AudioFormat target = new AudioFormat(format.getSampleRate(), 16, format.getChannels(), true, false);
		try (AudioInputStream decoded = AudioSystem.getAudioInputStream(target, encoded)) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[4096 * target.getFrameSize()];
			for (int read = decoded.read(buffer); read != -1; read = decoded.read(buffer)) {
				out.write(buffer, 0, read);
			}
			byte[] bytes = out.toByteArray();
			short[] samples = new short[bytes.length / target.getFrameSize() * format.getChannels()];
			for (int i = 0; i < samples.length; i++) {
				samples[i] = (short) ((bytes[2 * i] & 0xff) | (bytes[2 * i + 1] << 8));
			}
			if (samples.length == 0) {
				throw new UnsupportedAudioFileException();
			}
			return new TGAudioData(samples, format.getChannels(), format.getSampleRate());
		} catch (IllegalArgumentException e) {	// no decoder
			throw new UnsupportedAudioFileException(e.getMessage());
		}
	}

	public int getChannels() {
		return this.channels;
	}

	public float getFrameRate() {
		return this.frameRate;
	}

	public long getFrameCount() {
		return this.samples.length / this.channels;
	}

	/** in ms */
	public double getDuration() {
		return this.getFrameCount() * 1000d / this.frameRate;
	}

	/** silence before the beginning, and after the end */
	public short getSample(long frame, int channel) {
		return (frame < 0 || frame >= this.getFrameCount() ? 0 : this.samples[(int) frame * this.channels + channel]);
	}

	/** @return highest level (from 0 to 1) of each part of the file */
	public float[] getPeaks(int count) {
		float[] peaks = new float[count];
		for (int i = 0; i < this.samples.length; i++) {
			int part = (int) ((long) i * count / this.samples.length);
			peaks[part] = Math.max(peaks[part], Math.abs(this.samples[i] / 32768f));
		}
		return peaks;
	}
}
