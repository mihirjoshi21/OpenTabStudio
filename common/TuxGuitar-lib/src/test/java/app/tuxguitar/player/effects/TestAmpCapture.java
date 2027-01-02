package app.tuxguitar.player.effects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import org.junit.jupiter.api.Test;

public class TestAmpCapture {

	private static final String WAVENET = "{\"input_size\":1,\"condition_size\":1,\"head_size\":3,\"channels\":4,\"kernel_size\":3,\"dilations\":[1,2,4],\"activation\":\"Tanh\",\"gated\":true,\"head_bias\":false},"
		+ "{\"input_size\":4,\"condition_size\":1,\"head\":{\"out_channels\":1,\"kernel_size\":4,\"bias\":true},\"channels\":3,\"kernel_sizes\":[6,2],\"dilations\":[3,7],"
		+ "\"activation\":[{\"type\":\"LeakyReLU\",\"negative_slope\":0.01},\"ReLU\"],\"gating_mode\":[\"none\",\"none\"]}";
	private static final int[] PLACES = { 0, 10, 49, 100, 151, 199 };

	/** any numbers, the same as in the program which calculated the expected results */
	private static String weights(int count) {
		StringBuilder text = new StringBuilder("[");
		for (int i = 0; i < count; i++) {
			text.append(i == 0 ? "" : ",").append(0.6 * Math.sin(1.7 * i + (i * i) % 7));
		}
		return text.append("]").toString();
	}

	private static String waveNet(int weights) {
		return "{\"version\":\"0.5.4\",\"metadata\":{\"name\":\"a \\\"test\\\" \\u00e9\"},\"architecture\":\"WaveNet\",\"config\":{\"layers\":[" + WAVENET + "],\"head\":null,\"head_scale\":0.02},\"weights\":" + weights(weights) + ",\"sample_rate\":48000}";
	}

	private static String lstm(int weights) {
		return "{\"architecture\":\"LSTM\",\"config\":{\"input_size\":1,\"hidden_size\":5,\"num_layers\":2},\"weights\":" + weights(weights) + "}";
	}

	private static TGAmpCapture read(String text) throws IOException {
		return TGAmpCapture.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
	}

	private static void check(TGAmpCapture capture, double... expected) throws IOException {
		TGAmpCapture.Network network = capture.createNetwork();
		for (int turn = 0; turn < 2; turn++) {
			float[] result = new float[200];
			Random random = new Random(turn);
			for (int start = 0; start < result.length;) {
				int length = Math.min(result.length - start, 1 + random.nextInt(TGAmpCapture.BLOCK));
				float[] in = new float[TGAmpCapture.BLOCK];
				float[] out = new float[TGAmpCapture.BLOCK];
				for (int i = 0; i < length; i++) {
					in[i] = (float) (0.5 * Math.sin(0.2 * (start + i)) * (start + i < 150 ? 1 : 0.2));
				}
				network.process(in, out, length);
				System.arraycopy(out, 0, result, start, length);
				start += length;
			}
			for (int i = 0; i < PLACES.length; i++) {
				assertEquals(expected[i], result[PLACES[i]], 1e-4, "sample " + PLACES[i]);
			}
			network.reset();	// the same again
		}
	}

	/** the results are from another program, which was written from the description of these networks */
	@Test
	public void networksGiveTheExpectedResults() throws IOException {
		check(read(waveNet(546)), -0.626429, -0.421241, -0.698367, -0.260352, -0.630227, -0.601885);
		check(read(lstm(386)), 0.732837, 0.723683, 0.722079, 0.736211, 0.730239, 0.732614);
	}

	@Test
	public void largestOfSeveralSizesIsTaken() throws IOException {
		String text = "{\"architecture\":\"SlimmableContainer\",\"config\":{\"submodels\":[{\"max_value\":1,\"model\":" + waveNet(546) + "},{\"max_value\":0.5,\"model\":" + lstm(386) + "}]},\"weights\":[]}";
		check(read(text), -0.626429, -0.421241, -0.698367, -0.260352, -0.630227, -0.601885);
	}

	@Test
	public void otherFilesAreRefused() {
		String[] texts = { "", "text", "{", "[]", "{}", "[[[", "{\"architecture\":\"WaveNet\"}", waveNet(545), waveNet(547), waveNet(3), lstm(385), lstm(387), "{\"architecture\":\"ConvNet\",\"config\":{},\"weights\":[]}",
			waveNet(546).replace("48000", "1"), waveNet(546).replace("\"Tanh\"", "\"Other\""), waveNet(546).replace("\"kernel_size\":3", "\"kernel_size\":-3"), waveNet(546).replace("[1,2,4]", "[1,2,1e9]"),
			waveNet(546).replace("\"head_size\":3", "\"head_size\":1e5"), lstm(386).replace("\"hidden_size\":5", "\"hidden_size\":60000"), waveNet(546).substring(0, 2000), new String(new char[5000]).replace("\0", "[") };
		for (String text : texts) {
			assertThrows(IOException.class, () -> read(text), text.substring(0, Math.min(60, text.length())));
		}
	}

	private static float[] guitar(int length) {
		float[] samples = new float[length];
		for (int i = 0; i < length; i++) {
			double t = (i % 22050) / 44100d;
			for (int h = 1; h < 9; h++) {
				samples[i] += (float) (0.15 / h * Math.sin(2 * Math.PI * 146.8 * h * t) * Math.exp(-t * (3 + h)));
			}
		}
		return samples;
	}

	private static double loudness(float[] samples) {
		double sum = 0;
		for (float sample : samples) {
			sum += sample * sample;
		}
		return 10 * Math.log10(sum / samples.length);
	}

	private static float loudest(float[] samples) {
		float loudest = 0;
		for (float sample : samples) {
			loudest = Math.max(loudest, Math.abs(sample));
		}
		return loudest;
	}

	@Test
	public void captureIsPlayedInsteadOfTheDistortion() throws IOException {
		for (String text : new String[] { waveNet(546), waveNet(546).replace("48000", "44100"), waveNet(546).replace("48000", "96000"), lstm(386) }) {
			for (int gain = 0; gain <= 100; gain += 50) {
				TGEffectSettings settings = TGEffectSettings.parse("1;on=1;drive.on=1;drive.type=file;drive.file=My amp.nam;drive.gain=" + gain);
				assertEquals("My amp.nam", settings.getNeededCapture());
				assertEquals(settings.toString(), TGEffectSettings.parse(settings.toString()).toString());
				TGEffectChain chain = new TGEffectChain(44100);
				chain.set(settings, null, new TGAmpCaptureAmplifier(read(text), 44100));
				float[] silence = new float[44100];
				chain.process(silence, new float[44100], 44100);
				assertEquals(0, loudest(silence));
				float[] in = guitar(88200);
				float[] left = in.clone();
				chain.process(left, in.clone(), in.length);
				double difference = loudness(left) - loudness(in);
				// the numbers of the LSTM network are not like an amplifier: nearly only high frequencies go through
				assertTrue(Math.abs(difference) < (text.contains("LSTM") ? 25 : 6), gain + "%: " + difference);
				assertTrue(loudest(left) < 1);
				assertTrue(chain.isRinging());
				float[] end = new float[44100 * 2];
				chain.process(end, new float[end.length], end.length);
				assertFalse(chain.isRinging());
				// the next time it sounds the same
				float[] again = in.clone();
				chain.process(again, in.clone(), in.length);
				assertArrayEquals(left, again, 1e-4f);
			}
		}
	}

	@Test
	public void usualDistortionReplacesAMissingCapture() {
		float[][] results = new float[2][];
		for (int i = 0; i < 2; i++) {
			TGEffectChain chain = new TGEffectChain(44100);
			chain.set(TGEffectSettings.parse("1;on=1;drive.on=1;" + (i == 0 ? "drive.type=crunch" : "drive.type=file;drive.file=x.nam")), null);
			results[i] = guitar(20000);
			chain.process(results[i], new float[20000], 20000);
		}
		assertArrayEquals(results[0], results[1]);
		assertNull(TGEffectSettings.parse("1;on=1;drive.type=file;drive.file=x.nam").getNeededCapture());
	}

	@Test
	public void sampleRateIsChangedWithoutLoss() {
		for (double[] rates : new double[][] { { 44100, 48000 }, { 48000, 44100 }, { 44100, 96000 } }) {
			TGAmpCaptureAmplifier.Resampler up = new TGAmpCaptureAmplifier.Resampler(rates[0], rates[1], 0);
			TGAmpCaptureAmplifier.Resampler down = new TGAmpCaptureAmplifier.Resampler(rates[1], rates[0], 3);
			double[] in = new double[8000];
			double[] out = new double[8000];
			for (int i = 0; i < in.length; i++) {
				in[i] = Math.sin(i * 0.13) * 0.5 + Math.sin(i * 1.9) * 0.3;
			}
			double[] block = new double[TGAmpCapture.BLOCK];
			double[] step = new double[32];
			for (int start = 0; start < in.length; start += 32) {
				System.arraycopy(in, start, step, 0, 32);
				up.add(step, 32);
				for (int count = up.take(block, block.length); count > 0; count = up.take(block, block.length)) {
					down.add(block, count);
				}
				assertEquals(32, down.take(step, 32), "nothing is missing");
				System.arraycopy(step, 0, out, start, 32);
			}
			double delay = 3 + TGAmpCaptureAmplifier.Resampler.HALF * (1 + rates[0] / rates[1]);
			double largest = 0;
			for (int i = 500; i < in.length; i++) {
				double t = i - delay;
				largest = Math.max(largest, Math.abs(out[i] - Math.sin(t * 0.13) * 0.5 - Math.sin(t * 1.9) * 0.3));
			}
			assertTrue(largest < 0.002, rates[0] + " " + rates[1] + ": " + largest);
		}
	}
}
