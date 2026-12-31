package app.tuxguitar.io.video;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGSongStreamContext;

public class TestVideo {

	private static final int WIDTH = 64;
	private static final int HEIGHT = 36;	// not a multiple of 16

	private static int[] picture(int background) {
		int[] pixels = new int[WIDTH * HEIGHT];
		Arrays.fill(pixels, background);
		return pixels;
	}

	@Test
	public void exponentialGolombCodes() {
		BitWriter bits = new BitWriter();
		bits.writeUnsigned(0);	// 1
		bits.writeUnsigned(1);	// 010
		bits.writeUnsigned(4);	// 00101
		bits.writeSigned(-1);	// 011
		assertEquals(12, bits.getBits());
		assertArrayEquals(new byte[] {(byte) 0b10100010, (byte) 0b10110000}, bits.toBytes());
	}

	@Test
	public void picturesAreSmallIfNothingChanges() {
		H264Encoder encoder = new H264Encoder(WIDTH, HEIGHT);
		int white = encoder.encode(picture(0xFFFFFF), true).length;
		assertTrue(white > 384 && white < 2 * 384, "only the first block is written completely: " + white);
		assertTrue(encoder.encode(null, false).length < 10);
		assertTrue(encoder.encode(picture(0xFFFFFF), false).length < 10);

		int[] pixels = picture(0xFFFFFF);
		pixels[20 * WIDTH + 20] = 0;
		int changed = encoder.encode(pixels, false).length;
		assertTrue(changed > 384 && changed < 2 * 384, "only one block has changed: " + changed);
	}

	@Test
	public void linesOfStaffArePredicted() {
		int[] pixels = picture(0xFFFFFF);
		Arrays.fill(pixels, 5 * WIDTH, 6 * WIDTH, 0x404040);
		int size = new H264Encoder(WIDTH, HEIGHT).encode(pixels, true).length;
		assertTrue(size < 3 * 384, "first block of the lines, and first block under it: " + size);
	}

	@Test
	public void startCodesAreEscaped() {
		H264Encoder encoder = new H264Encoder(WIDTH, HEIGHT);
		int[] pixels = picture(0);
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = 0x010203 * (i % 80);
		}
		byte[] unit = encoder.encode(pixels, true);
		for (int i = 2; i < unit.length; i++) {
			assertFalse(unit[i - 2] == 0 && unit[i - 1] == 0 && unit[i] >= 0 && unit[i] <= 2);
		}
	}

	@Test
	public void invalidSizeIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new H264Encoder(63, 36));
	}

	/** inverse transform, as it is defined by the format */
	private static double[] invert(double[] spectrum) {
		int size = 2 * spectrum.length;
		double[] output = new double[size];
		for (int n = 0; n < size; n++) {
			for (int k = 0; k < spectrum.length; k++) {
				output[n] += 2.0 / size * spectrum[k] * Math.cos(2 * Math.PI / size * (n + (size / 2 + 1) / 2.0) * (k + 0.5));
			}
		}
		return output;
	}

	@Test
	public void transformIsReversible() {
		int size = 32;
		double[] samples = new double[3 * size / 2];
		for (int i = 0; i < samples.length; i++) {
			samples[i] = 1000 * Math.sin(i * 0.7) + 10 * i;
		}
		double[] output = new double[samples.length];
		for (int start = 0; start <= size / 2; start += size / 2) {
			double[] input = new double[size];
			for (int i = 0; i < size; i++) {
				input[i] = samples[start + i] * Math.sin(Math.PI * (i + 0.5) / size);
			}
			double[] decoded = invert(AACEncoder.transform(input));
			for (int i = 0; i < size; i++) {
				output[start + i] += decoded[i] * Math.sin(Math.PI * (i + 0.5) / size);
			}
		}
		// 2 windows are needed: only the common part is complete
		for (int i = size / 2; i < size; i++) {
			assertEquals(samples[i], output[i], 0.001);
		}
	}

	@Test
	public void sizeOfSoundDependsOnContent() {
		int seconds = 1;
		short[] silence = new short[2 * 44100 * seconds];
		short[] sound = silence.clone();
		short[] noise = silence.clone();
		java.util.Random random = new java.util.Random(1);
		for (int i = 0; i < sound.length / 2; i++) {
			sound[2 * i] = sound[2 * i + 1] = (short) (10000 * Math.sin(2 * Math.PI * 440 * i / 44100));
			noise[2 * i] = (short) random.nextInt();
			noise[2 * i + 1] = (short) random.nextInt();
		}
		List<byte[]> frames = new AACEncoder().encode(silence);
		assertEquals((int) Math.ceil((44100 * seconds + AACEncoder.DELAY) / 1024.0), frames.size());
		assertTrue(frames.stream().allMatch(frame -> frame.length < 20));
		int size = new AACEncoder().encode(sound).stream().mapToInt(frame -> frame.length).sum();
		assertTrue(size > 2000 && size < 25000, "sound: " + size);
		assertTrue(new AACEncoder().encode(noise).stream().allMatch(frame -> frame.length <= 2 * 768), "limit of the format");
	}

	private static int find(byte[] content, String type) {
		return new String(content, StandardCharsets.ISO_8859_1).indexOf(type);
	}

	@Test
	public void positionsInFile() throws Exception {
		H264Encoder encoder = new H264Encoder(WIDTH, HEIGHT);
		MP4Writer writer = new MP4Writer(encoder, 30);
		List<byte[]> pictures = new ArrayList<byte[]>();
		for (int i = 0; i < 40; i++) {
			pictures.add(encoder.encode(i == 0 ? picture(0xFFFFFF) : null, i == 0));
			writer.addPicture(pictures.get(i), i == 0);
		}
		List<byte[]> sounds = new AACEncoder().encode(new short[2 * 58800]);
		writer.setAudio(sounds, 58800);
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		writer.write(stream);
		byte[] file = stream.toByteArray();
		ByteBuffer buffer = ByteBuffer.wrap(file);

		// boxes fill the whole file
		int position = 0;
		StringBuilder types = new StringBuilder();
		while (position < file.length) {
			types.append(new String(file, position + 4, 4, StandardCharsets.US_ASCII)).append(" ");
			position += buffer.getInt(position);
		}
		assertEquals(file.length, position);
		assertEquals("ftyp moov mdat ", types.toString());

		int offsets = find(file, "stco") + 8;
		assertEquals(2, buffer.getInt(offsets));	// 30 pictures, then 10
		int first = buffer.getInt(offsets + 4);
		assertEquals(pictures.get(0).length, buffer.getInt(first));
		assertArrayEquals(pictures.get(0), Arrays.copyOfRange(file, first + 4, first + 4 + pictures.get(0).length));
		int second = buffer.getInt(offsets + 8);
		assertArrayEquals(pictures.get(30), Arrays.copyOfRange(file, second + 4, second + 4 + pictures.get(30).length));
	}

	private static TGVideoSettings settings(String... options) {
		TGSongStreamContext context = new TGSongStreamContext();
		for (int i = 0; i < options.length; i += 2) {
			context.setAttribute(TGVideoSettings.ATTRIBUTE_PREFIX + options[i], options[i + 1]);
		}
		TGVideoSettings settings = new TGVideoSettings();
		settings.load(context);
		return settings;
	}

	@Test
	public void options() {
		assertTrue(settings().isScore());
		assertFalse(settings("show-score", "false").isScore());
		assertTrue(settings("layout", "linear").isLinear());
		assertEquals(150, settings("zoom", "1.5").getZoom());
		assertEquals(300, settings("zoom", "3").getZoom());
		assertEquals(80, settings("zoom", "80%").getZoom());
		assertEquals(1080, settings("size", "1920x1080").getHeight());
		assertThrows(IllegalArgumentException.class, () -> settings("layout", "round"));
		assertThrows(IllegalArgumentException.class, () -> settings("size", "big"));
		assertThrows(IllegalArgumentException.class, () -> settings("size", "10x10"));
		assertThrows(IllegalArgumentException.class, () -> settings("zoom", "x"));
		assertThrows(IllegalArgumentException.class, () -> settings("compact", "maybe"));
		assertThrows(IllegalArgumentException.class, () -> settings("show-score", "false", "show-tablature", "false"));
	}
}
