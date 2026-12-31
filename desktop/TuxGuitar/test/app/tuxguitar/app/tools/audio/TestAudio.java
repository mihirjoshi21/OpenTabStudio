package app.tuxguitar.app.tools.audio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import org.junit.jupiter.api.Test;

import app.tuxguitar.song.models.TGSyncPoint;

public class TestAudio {

	private static final int RATE = 44100;

	private static TGAudioData sine(double frequency, double seconds) {
		short[] samples = new short[(int) (seconds * RATE)];
		for (int i = 0; i < samples.length; i++) {
			samples[i] = (short) (10000 * Math.sin(2 * Math.PI * frequency * i / RATE));
		}
		return new TGAudioData(samples, 1, RATE);
	}

	private static double frequency(short[] samples, int from, int to) {
		int count = 0;
		for (int i = from + 1; i < to; i++) {
			if (samples[i - 1] < 0 && samples[i] >= 0) {
				count++;
			}
		}
		return (double) count * RATE / (to - from);
	}

	private static short[] stretch(TGAudioData data, double speed, int hops, double drift) {
		TGAudioStretcher stretcher = new TGAudioStretcher(data);
		short[] out = new short[hops * stretcher.getHop()];
		short[] part = new short[stretcher.getHop()];
		for (int i = 0; i < hops; i++) {
			double target = 1000 + i * stretcher.getHop() * speed * (1 + drift);
			assertEquals(target, stretcher.getPosition() == 0 ? target : stretcher.getPosition(), 0.03 * RATE);
			stretcher.read(target, speed, part);
			System.arraycopy(part, 0, out, i * part.length, part.length);
		}
		return out;
	}

	@Test
	public void decodeWave() throws IOException, UnsupportedAudioFileException {
		for (int bits : new int[] {8, 16, 24}) {
			AudioFormat format = new AudioFormat(22050, bits, 2, true, false);
			byte[] bytes = new byte[100 * format.getFrameSize()];
			for (int i = 0; i < 200; i++) {
				bytes[(i + 1) * bits / 8 - 1] = (byte) (i % 2 == 0 ? 64 : -64);		// half of the maximum: left +, right -
			}
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			AudioFormat file = (bits == 8 ? new AudioFormat(22050, 8, 2, false, false) : format);
			AudioSystem.write(AudioSystem.getAudioInputStream(file, new AudioInputStream(new ByteArrayInputStream(bytes), format, 100)), AudioFileFormat.Type.WAVE, out);
			TGAudioData data = TGAudioData.decode(out.toByteArray());
			assertEquals(2, data.getChannels());
			assertEquals(100, data.getFrameCount());
			assertEquals(100 / 22.05, data.getDuration(), 0.001);
			assertEquals(16384, data.getSample(50, 0), 200);
			assertEquals(-16384, data.getSample(50, 1), 200);
			assertEquals(0, data.getSample(-1, 0));
			assertEquals(0, data.getSample(100, 0));
			assertEquals(0.5f, data.getPeaks(10)[9], 0.01f);
		}
	}

	@Test
	public void unsupportedFile() {
		assertThrows(UnsupportedAudioFileException.class, () -> TGAudioData.decode("this is not an audio file".getBytes()));
	}

	@Test
	public void normalSpeedIsNotModified() {
		TGAudioData data = sine(330, 3);
		short[] out = stretch(data, 1, 100, 0);
		short[] expected = new short[out.length];
		for (int i = 0; i < out.length; i++) {
			expected[i] = data.getSample(1000 + i, 0);
		}
		assertArrayEquals(expected, out);
	}

	@Test
	public void pitchDoesNotDependOnSpeed() {
		for (double speed : new double[] {0.25, 0.5, 0.8, 1.25, 2}) {
			short[] out = stretch(sine(330, 6), speed, 100, 0);
			assertEquals(330, frequency(out, 2000, out.length), 4, "speed " + speed);
			int max = 0;
			for (int i = 2000; i < out.length; i++) {
				max = Math.max(max, Math.abs(out[i] - out[i - 1]));
			}
			assertTrue(max < 900, "speed " + speed + ": click of " + max);
		}
	}

	/** clocks of the sound card and of the computer are not exactly the same */
	@Test
	public void driftIsCorrected() {
		short[] out = stretch(sine(330, 13), 1, 600, 0.005);
		assertEquals(330, frequency(out, 0, out.length), 4);
	}

	@Test
	public void seek() {
		TGAudioData data = sine(330, 3);
		TGAudioStretcher stretcher = new TGAudioStretcher(data);
		short[] part = new short[stretcher.getHop()];
		stretcher.read(0, 1, part);
		stretcher.read(60000, 1, part);
		assertEquals(60000 + stretcher.getHop(), stretcher.getPosition(), 0.01);
		stretcher.read(60000 + stretcher.getHop(), 1, part);
		assertEquals(data.getSample(60000 + stretcher.getHop() + 7, 0), part[7]);
	}

	@Test
	public void time() {
		assertEquals("1:05.250", TGSyncPointList.formatTime(65250));
		assertEquals("-0:00.500", TGSyncPointList.formatTime(-500));
		assertEquals("0:00.000", TGSyncPointList.formatTime(-0.2));
		for (double time : new double[] {0, 1, 59999, 60000, 65250, -1234, 3723004}) {
			assertEquals(time, TGSyncPointList.parseTime(TGSyncPointList.formatTime(time)));
		}
		assertEquals(5500, TGSyncPointList.parseTime(" 5,5 "));
		for (String invalid : new String[] {"", "abc", "1:", "1:2:3", "--1"}) {
			assertNull(TGSyncPointList.parseTime(invalid), invalid);
		}
	}

	@Test
	public void points() {
		TGSyncPointList list = new TGSyncPointList();
		list.set(4, new TGSyncPoint(1, 0, 9000));
		list.set(4, new TGSyncPoint(0, 0, 1000));
		list.set(4, new TGSyncPoint(0, 0, 2000));
		assertEquals(2, list.getPoints().get(4).size());
		assertEquals(2000, list.getPoints().get(4).get(0).getTime());
		list.remove(4, new TGSyncPoint(0, 0, 0));
		list.remove(4, new TGSyncPoint(1, 0, 0));
		assertTrue(list.getPoints().isEmpty());
	}
}
