package app.tuxguitar.player.effects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;

/** sounds are measured: loudness, frequencies which should not be there, clicks, silence */
public class TestEffects {

	private static final int RATE = 44100;

	private static TGEffectChain chain(String settings) {
		TGEffectChain chain = new TGEffectChain(RATE);
		chain.set(TGEffectSettings.parse(settings), null);
		return chain;
	}

	private static float[] process(TGEffectChain chain, float[] in, int block) {
		float[] left = in.clone();
		float[] right = in.clone();
		for (int i = 0; i < in.length; i += block) {
			int count = Math.min(block, in.length - i);
			float[] l = Arrays.copyOfRange(left, i, i + count);
			float[] r = Arrays.copyOfRange(right, i, i + count);
			chain.process(l, r, count);
			System.arraycopy(l, 0, left, i, count);
			System.arraycopy(r, 0, right, i, count);
		}
		return left;
	}

	private static float[] tone(double frequency, double volume, double seconds) {
		float[] result = new float[(int) (seconds * RATE)];
		for (int i = 0; i < result.length; i++) {
			result[i] = (float) (volume * Math.sin(2 * Math.PI * frequency * i / RATE));
		}
		return result;
	}

	/** notes like the ones of a string, with many harmonics which fade */
	private static float[] guitar(double seconds) {
		float[] result = new float[(int) (seconds * RATE)];
		int[] keys = { 40, 47, 52, 55, 59, 64, 57, 52 };
		for (int n = 0; n * 0.25 < seconds; n++) {
			double frequency = 440 * Math.pow(2, (keys[n % keys.length] - 69) / 12d);
			for (int h = 1; h < 20 && h * frequency < 8000; h++) {
				for (int i = 0, at = (int) (n * 0.25 * RATE); i < RATE && at + i < result.length; i++) {
					double time = i / (double) RATE;
					result[at + i] += (float) (0.2 / h * Math.min(1, time * 500) * Math.exp(-time * (2 + h)) * Math.sin(2 * Math.PI * h * frequency * time));
				}
			}
		}
		return result;
	}

	private static double loudness(float[] samples, int from, int to) {
		double sum = 0;
		for (int i = from; i < to; i++) {
			sum += samples[i] * samples[i];
		}
		return 10 * Math.log10(sum / (to - from) + 1e-30);
	}

	private static double loudest(float[] samples, int from, int to) {
		double loudest = 0;
		for (int i = from; i < to; i++) {
			assertFalse(Float.isNaN(samples[i]) || Float.isInfinite(samples[i]));
			loudest = Math.max(loudest, Math.abs(samples[i]));
		}
		return loudest;
	}

	/** energy of a whole number of Hertz in the second which starts there */
	private static double energy(float[] samples, int from, int frequency) {
		double re = 0;
		double im = 0;
		for (int i = 0; i < RATE; i++) {
			double angle = 2 * Math.PI * ((long) i * frequency % RATE) / RATE;
			re += samples[from + i] * Math.cos(angle);
			im += samples[from + i] * Math.sin(angle);
		}
		return 2 * (re * re + im * im) / RATE / RATE;
	}

	@Test
	public void settingsAreWrittenAndRead() {
		TGEffectSettings settings = TGEffectPreset.find("lead").getSettings();
		settings.set("drive.gain", 72.4);
		settings.setOn("cab", true);
		settings.setOption("cab.type", "file");
		settings.setCabinetFile("My 50% ; a=b.wav");
		TGEffectSettings copy = TGEffectSettings.parse(settings.toString());
		assertEquals(settings.toString(), copy.toString());
		assertEquals(72, copy.get("drive.gain"));
		assertEquals("high", copy.getOption("drive.type"));
		assertEquals("My 50% ; a=b.wav", copy.getCabinetFile());
		assertEquals("My 50% ; a=b.wav", copy.getNeededFile());
		assertEquals("lead", copy.getPreset());
		assertTrue(copy.isOn() && copy.isOn("delay") && !copy.isOn("chorus"));
	}

	@Test
	public void wrongSettingsAreIgnored() {
		TGEffectSettings settings = TGEffectSettings.parse("2;on=1;new.on=1;new.value=3;drive.on=1;drive.gain=900;drive.tone=x;drive.type=other;comp.amount=NaN;=;;drive.level");
		assertTrue(settings.isOn() && settings.isOn("drive"));
		assertEquals(100, settings.get("drive.gain"));
		assertEquals(50, settings.get("drive.tone"));
		assertEquals("soft", settings.getOption("drive.type"));
		assertEquals(40, settings.get("comp.amount"));
		assertFalse(TGEffectSettings.parse(null).isOn());
		assertFalse(TGEffectSettings.parse("").isOn());
	}

	@Test
	public void settingsOfChannel() {
		TGFactory factory = new TGFactory();
		TGChannel channel = factory.newChannel();
		TGChannelParameter other = factory.newChannelParameter();
		other.setKey("output-port");
		other.setValue("x");
		channel.addParameter(other);
		assertNull(TGEffectSettings.getText(channel));
		TGEffectSettings.set(factory, channel, TGEffectPreset.find("rock").getSettings());
		TGEffectSettings.set(factory, channel, TGEffectPreset.find("funk").getSettings());
		assertEquals(2, channel.countParameters());
		assertEquals("funk", TGEffectSettings.get(channel).getPreset());
		TGEffectSettings.set(factory, channel, null);
		assertEquals(1, channel.countParameters());
		assertEquals("output-port", channel.getParameter(0).getKey());
	}

	@Test
	public void nothingChangesWithoutEffects() {
		float[] in = guitar(1);
		assertArrayEquals(in, process(chain(null), in, 512));
		assertArrayEquals(in, process(chain("1;drive.on=1;reverb.on=1"), in, 512));
	}

	@Test
	public void silenceStaysSilent() {
		for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
			TGEffectChain chain = chain(preset.getSettings().toString());
			assertEquals(0, loudest(process(chain, new float[RATE], 512), 0, RATE), preset.getId());
			assertFalse(chain.isRinging());
		}
	}

	@Test
	public void soundsEndAfterTheLastNote() {
		for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
			TGEffectSettings settings = preset.getSettings();
			int tail = (int) ((settings.getTail(120) + 1) * RATE);
			float[] in = Arrays.copyOf(guitar(1), 2 * RATE + tail + 512);
			Arrays.fill(in, RATE, 2 * RATE, 0);
			TGEffectChain chain = chain(settings.toString());
			float[] out = process(chain, in, 512);
			assertTrue(loudest(out, 0, RATE) > 0.05);
			assertTrue(loudest(out, RATE + (int) (settings.getTail(120) * RATE), out.length) < 0.002, preset.getId());
			if (preset.getId().equals("ambient")) {
				assertTrue(loudest(out, 2 * RATE, 3 * RATE) > 0.005, "repetitions are heard");
			}
		}
		// with the longest settings it also ends, by itself
		TGEffectChain chain = chain("1;on=1;reverb.on=1;reverb.size=100;reverb.mix=100;delay.on=1;delay.feedback=60;delay.time=500;delay.mix=100");
		process(chain, guitar(1), 512);
		assertTrue(chain.isRinging());
		process(chain, new float[40 * RATE], 512);
		assertFalse(chain.isRinging());
	}

	/** one note at a time, or chords */
	private static float[] riff(boolean chords) {
		float[] result = new float[3 * RATE];
		int[] keys = (chords ? new int[] { 40, 43, 40, 45, 43, 40 } : new int[] { 64, 67, 69, 71, 69, 64 });
		for (int n = 0; n < keys.length; n++) {
			for (int key : chords ? new int[] { keys[n], keys[n] + 7, keys[n] + 12, keys[n] + 16, keys[n] + 19 } : new int[] { keys[n] }) {
				double frequency = 440 * Math.pow(2, (key - 69) / 12d);
				for (int h = 1; h < 20 && h * frequency < 8000; h++) {
					for (int i = 0, at = n * RATE / 2; i < RATE / 2; i++) {
						double time = i / (double) RATE;
						result[at + i] += (float) ((chords ? 0.07 : 0.12) / Math.pow(h, 1.3) * Math.min(1, Math.min(time, 0.5 - time) * 500) * Math.exp(-time * (1 + 0.6 * h)) * Math.sin(2 * Math.PI * h * frequency * time + h));
					}
				}
			}
		}
		// as loud as the guitar of the synthesizer, before the volume of its channel
		double volume = Math.pow(10, ((chords ? -16 : -19) - heard(result)) / 20);
		for (int i = 0; i < result.length; i++) {
			result[i] *= volume;
		}
		return result;
	}

	private static float[] join(float[] first, float[] second) {
		float[] result = Arrays.copyOf(first, first.length + second.length);
		System.arraycopy(second, 0, result, first.length, second.length);
		return result;
	}

	/** loudness with the weights of ITU-R BS.1770: ears hear low frequencies less */
	private static double heard(float[] samples) {
		double[] x = new double[samples.length];
		for (int i = 0; i < x.length; i++) {
			x[i] = samples[i];
		}
		new TGEffectFilter(RATE).highShelf(1500, 4).process(x, x.length);
		new TGEffectFilter(RATE).highPass(38, 0.5).process(x, x.length);
		double sum = 0;
		for (double value : x) {
			sum += value * value;
		}
		return 10 * Math.log10(sum / x.length);
	}

	@Test
	public void loudnessOfPresets() {
		for (boolean chords : new boolean[] { true, false }) {
			float[] in = riff(chords);
			double dry = heard(in);
			for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
				float[] out = process(chain(preset.getSettings().toString()), in, 512);
				double difference = heard(out) - dry;
				assertTrue(Math.abs(difference) < 8, preset.getId() + ": " + difference);
				assertTrue(loudest(out, 0, out.length) < 0.95, preset.getId());
			}
		}
	}

	/** what can be heard within 2 seconds is clearly different for each pair, see {@link EffectFeatures} */
	@Test
	public void presetsAreDifferent() {
		float[] riff = join(riff(true), riff(false));
		float[] note = new float[3 * RATE];
		for (int h = 1; h < 20; h++) {
			for (int i = 0; i < 2.9 * RATE; i++) {
				double time = i / (double) RATE;
				note[i] += (float) (0.15 / Math.pow(h, 1.3) * Math.min(1, Math.min(time, 2.9 - time) * 200) * Math.exp(-time * (0.5 + 0.3 * h)) * Math.sin(2 * Math.PI * h * 164.8 * time + h));
			}
		}
		List<EffectFeatures> features = new ArrayList<EffectFeatures>();
		for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
			EffectFeatures next = new EffectFeatures(preset.getSettings(), 112, new float[][] { riff, riff }, new float[][] { note, note }, 2.9);
			for (int i = 0; i < features.size(); i++) {
				double distance = next.distance(features.get(i));
				assertTrue(distance >= 1, TGEffectPreset.PRESETS.get(i).getId() + " and " + preset.getId() + ": " + distance + "\n" + features.get(i) + "\n" + next);
			}
			features.add(next);
		}
	}

	@Test
	public void presetsAreInGroups() {
		Set<String> ids = new HashSet<String>();
		int group = 0;
		for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
			while (!TGEffectPreset.GROUPS[group].equals(preset.getGroup())) {
				group++;
			}
			assertTrue(ids.add(preset.getId()));
			assertEquals(preset.getSettings().toString(), TGEffectSettings.parse(preset.getSettings().toString()).toString());
		}
		assertEquals(TGEffectPreset.GROUPS.length - 1, group);
	}

	/** frequencies which are not a multiple of the tone */
	@Test
	public void distortionHasNoWrongFrequencies() {
		for (String type : new String[] { "soft", "crunch", "high", "fuzz" }) {
			for (int frequency : new int[] { 1009, 2003, 3001, 4001, 4999 }) {
				float[] out = process(chain("1;on=1;drive.on=1;drive.tone=100;drive.gain=100;drive.type=" + type), tone(frequency, 0.5, 2), 512);
				double all = Math.pow(10, loudness(out, RATE, 2 * RATE) / 10);
				double right = 0;
				for (int f = frequency; f < RATE / 2; f += frequency) {
					right += energy(out, RATE, f);
				}
				double wrong = 10 * Math.log10(Math.max(1e-15, all - right) / all);
				assertTrue(wrong < -55, type + " " + frequency + ": " + wrong);
			}
		}
	}

	@Test
	public void sameResultForOtherLengthsOfBuffers() {
		float[] in = guitar(1.5);
		String settings = TGEffectPreset.find("lead").getSettings().toString();
		assertArrayEquals(process(chain(settings), in, 512), process(chain(settings), in, 128), 1e-6f);
	}

	@Test
	public void extremeSoundsAndSettings() {
		Random random = new Random(1);
		for (double rate : new double[] { 22050, 44100, 48000, 96000, 192000 }) {
			TGEffectChain chain = new TGEffectChain(rate, 0.5);
			float[] left = new float[512];
			float[] right = new float[512];
			for (int i = 0; i < 1500; i++) {
				if (i % 7 == 0) {
					TGEffectSettings settings = new TGEffectSettings();
					settings.setOn("", random.nextInt(8) > 0);
					for (String block : TGEffectSettings.BLOCKS) {
						settings.setOn(block, random.nextBoolean());
					}
					for (TGEffectSettings.Control control : TGEffectSettings.CONTROLS) {
						int value = random.nextInt(4);
						settings.set(control.getId(), value == 0 ? control.getMinimum() : value == 1 ? control.getMaximum() : control.getMinimum() + random.nextDouble() * (control.getMaximum() - control.getMinimum()));
					}
					chain.set(settings, null);
					chain.setTempo(20 + random.nextInt(300));
				}
				for (int j = 0; j < 512; j++) {
					left[j] = (i % 50 < 10 ? 0 : i % 50 < 30 ? random.nextFloat() * 2 - 1 : j % 100 < 50 ? 1 : -1);
					right[j] = (i % 3 == 0 ? left[j] : -left[j]);
				}
				chain.process(left, right, 512);
				assertTrue(Math.max(loudest(left, 0, 512), loudest(right, 0, 512)) <= 1);
			}
		}
	}

	/** biggest change of the curve between samples: a click has a much bigger one than a tone */
	private static double click(float[] samples, int from, int to) {
		double biggest = 0;
		for (int i = from; i < to; i++) {
			biggest = Math.max(biggest, Math.abs(samples[i] - 3 * samples[i - 1] + 3 * samples[i - 2] - samples[i - 3]));
		}
		return biggest;
	}

	@Test
	public void noClicksWhenSettingsChange() {
		String base = "1;on=1;comp.on=1;amp.on=1;cab.on=1;cab.type=medium;drive.type=crunch;delay.time=300;";
		String[][] changes = {
			{ base, base + "amp.bass=10;amp.middle=0;amp.treble=10" }, { base, base + "level=-12" }, { base, "1;on=0" }, { "1;on=0", base }, { base, base + "cab.type=large" },
			{ base, base + "chorus.on=1" }, { base + "delay.on=1", base + "delay.on=1;delay.time=500" }, { base, base + "reverb.on=1;reverb.mix=100" },
			{ base, base + "drive.on=1;drive.gain=0" }, { base, base + "tremolo.on=1;tremolo.depth=100" },
			{ base, base + "phaser.on=1;phaser.depth=100;phaser.feedback=80" }, { base + "phaser.on=1", base }, { base + "reverb.on=1;reverb.mix=100", base + "reverb.on=1;reverb.mix=100;reverb.type=spring" },
			{ base, base + "reverb.on=1;reverb.type=spring;reverb.mix=100" }, { base, base + "cab.type=radio" }, { base + "drive.on=1", base + "drive.on=1;drive.type=fuzz;drive.gain=0" },
		};
		for (String[] change : changes) {
			float[] in = tone(220, 0.3, 2);
			TGEffectChain chain = chain(change[0]);
			float[] first = process(chain, Arrays.copyOf(in, 100 * 512), 512);
			chain.set(TGEffectSettings.parse(change[1]), null);
			float[] second = process(chain, Arrays.copyOfRange(in, 100 * 512, 160 * 512), 512);
			float[] out = Arrays.copyOf(first, 160 * 512);
			System.arraycopy(second, 0, out, 100 * 512, second.length);
			double usual = Math.max(click(out, 80 * 512, 100 * 512), click(out, 140 * 512, 160 * 512));
			double changed = click(out, 100 * 512, 140 * 512);
			assertTrue(changed < Math.max(0.002, 1.05 * usual), change[1] + ": " + changed + " " + usual);
		}
	}

	@Test
	public void delayFollowsTempo() {
		float[] in = new float[2 * RATE];
		Arrays.fill(in, 1000, 1040, 0.5f);
		TGEffectChain chain = new TGEffectChain(RATE);
		chain.setTempo(100);
		chain.set(TGEffectSettings.parse("1;on=1;delay.on=1;delay.sync=8d;delay.mix=100;delay.feedback=0"), null);
		float[] out = process(chain, in, 512);
		int start = 2000;
		while (Math.abs(out[start]) < 0.1) {
			start++;
		}
		assertEquals(1000 + 0.75 * 60 / 100 * RATE, start, 2);	// 3 eighths of a measure are 0.45 seconds
	}

	@Test
	public void gateClosesAndKeepsNotes() {
		Random random = new Random(1);
		float[] in = new float[2 * RATE];
		for (int i = 0; i < in.length; i++) {
			in[i] = (random.nextFloat() - 0.5f) * 0.0005f;
		}
		float[] note = guitar(0.25);
		for (int i = 0; i < note.length; i++) {
			in[RATE + i] += note[i];
		}
		String settings = "1;on=1;drive.on=1;drive.type=high;drive.gain=70";
		float[] without = process(chain(settings), in, 512);
		float[] with = process(chain(settings + ";gate.on=1;gate.threshold=-55"), in, 512);
		assertTrue(loudness(without, RATE / 2, RATE) > -50);
		assertTrue(loudness(with, RATE / 2, RATE) < -90, "noise is removed: " + loudness(with, RATE / 2, RATE));
		assertEquals(loudness(without, RATE, RATE * 5 / 4), loudness(with, RATE, RATE * 5 / 4), 0.5);
	}

	@Test
	public void convolutionIsExact() {
		Random random = new Random(1);
		for (int length : new int[] { 1, 100, 128, 129, 256, 257, 3000 }) {
			double[] response = new double[length];
			double[] in = new double[4000];
			for (int i = 0; i < response.length; i++) {
				response[i] = random.nextDouble() - 0.5;
			}
			for (int i = 0; i < in.length; i++) {
				in[i] = random.nextDouble() - 0.5;
			}
			double[] out = in.clone();
			TGEffectConvolution convolution = new TGEffectConvolution(response);
			convolution.process(out, out.length);
			for (int i = 0; i < in.length; i += 13) {
				double expected = 0;
				for (int j = 0; j < length && j <= i; j++) {
					expected += response[j] * in[i - j];
				}
				assertEquals(expected, out[i], 1e-10);
			}
		}
	}

	private static byte[] wave(double[][] channels, int rate, int bits, boolean real, boolean extensible) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int bytes = bits / 8;
		int size = channels[0].length * channels.length * bytes;
		text(out, "RIFF");
		number(out, size + 100, 4);
		text(out, "WAVE");
		text(out, "LIST");	// other parts of the file are ignored
		number(out, 3, 4);
		number(out, 0, 4);
		text(out, "fmt ");
		number(out, extensible ? 40 : 16, 4);
		number(out, extensible ? 0xfffe : real ? 3 : 1, 2);
		number(out, channels.length, 2);
		number(out, rate, 4);
		number(out, rate * channels.length * bytes, 4);
		number(out, channels.length * bytes, 2);
		number(out, bits, 2);
		if (extensible) {
			number(out, 22, 2);
			number(out, bits, 2);
			number(out, 0, 4);
			number(out, real ? 3 : 1, 2);
			number(out, 0, 8);
			number(out, 0, 6);
		}
		text(out, "data");
		number(out, size, 4);
		for (int i = 0; i < channels[0].length; i++) {
			for (double[] channel : channels) {
				number(out, real ? Float.floatToIntBits((float) channel[i]) : Math.round(channel[i] * (Math.pow(2, bits - 1) - 1)), bytes);
			}
		}
		return out.toByteArray();
	}

	private static void text(ByteArrayOutputStream out, String text) {
		for (char c : text.toCharArray()) {
			out.write(c);
		}
	}

	private static void number(ByteArrayOutputStream out, long value, int bytes) {
		for (int i = 0; i < bytes; i++) {
			out.write((int) (value >> (8 * i)));
		}
	}

	/** a response which fades and has a resonance */
	private static double[] response(int rate, double frequency, double seconds) {
		double[] result = new double[(int) (seconds * rate)];
		for (int i = 0; i < result.length; i++) {
			double time = i / (double) rate;
			result[i] = 0.8 * Math.exp(-time * 200) * Math.cos(2 * Math.PI * frequency * time);
		}
		return result;
	}

	@Test
	public void responsesOfAllFormatsSoundTheSame() throws IOException {
		double[] expected = null;
		for (int bits : new int[] { 16, 24, 32, -32 }) {
			for (int rate : new int[] { 44100, 48000, 96000 }) {
				double[] samples = response(rate, 700, 0.05);
				TGImpulseResponse response = TGImpulseResponse.read(wave(new double[][] { samples }, rate, Math.abs(bits), bits < 0, rate == 48000));
				double[] result = response.getSamples(0, RATE);
				assertFalse(response.isStereo());
				assertEquals(0.05, response.getLength(), 0.001);
				if (expected == null) {
					expected = result;
				}
				double difference = 0;
				double all = 0;
				// the first sample is a step: it can not be the same with another sample rate
				for (int i = 0; i < 2000; i++) {
					difference += Math.pow(result[i] - expected[i], 2);
					all += expected[i] * expected[i];
				}
				assertTrue(difference / all < (rate == RATE ? 1e-6 : 0.02), bits + " bits, " + rate + ": " + difference / all);
			}
		}
	}

	@Test
	public void stereoAndLongResponses() throws IOException {
		TGImpulseResponse response = TGImpulseResponse.read(wave(new double[][] { response(RATE, 300, 3), response(RATE, 2000, 3) }, RATE, 24, false, false));
		assertTrue(response.isStereo());
		assertEquals(TGImpulseResponse.MAXIMUM_LENGTH * RATE, response.getSamples(0, RATE).length, 1);
		TGEffectChain chain = new TGEffectChain(RATE);
		chain.set(TGEffectSettings.parse("1;on=1;cab.on=1;cab.type=file;cab.file=x.wav"), response);
		float[] left = tone(300, 0.2, 1);
		float[] right = left.clone();
		chain.process(left, right, left.length);
		assertTrue(loudness(left, RATE / 2, RATE) > loudness(right, RATE / 2, RATE) + 10);
	}

	@Test
	public void missingResponseIsReplaced() {
		float[] in = guitar(0.5);
		assertArrayEquals(process(chain("1;on=1;cab.on=1;cab.type=medium"), in, 512), process(chain("1;on=1;cab.on=1;cab.type=file;cab.file=gone.wav"), in, 512));
	}

	@Test
	public void wrongFilesAreRefused() {
		byte[] good = wave(new double[][] { response(RATE, 300, 0.05) }, RATE, 16, false, false);
		assertThrows(IOException.class, () -> TGImpulseResponse.read("a text".getBytes()));
		assertThrows(IOException.class, () -> TGImpulseResponse.read(new byte[0]));
		assertThrows(IOException.class, () -> TGImpulseResponse.read(wave(new double[][] { new double[100] }, RATE, 16, false, false)));
		Random random = new Random(1);
		for (int i = 0; i < 3000; i++) {
			byte[] damaged = Arrays.copyOf(good, random.nextInt(good.length));
			for (int j = 0; j < 3 && damaged.length > 0; j++) {
				damaged[random.nextInt(Math.min(damaged.length, 70))] = (byte) random.nextInt(256);
			}
			try {
				TGImpulseResponse.read(damaged);
			} catch (IOException e) {
				assertFalse(e.getMessage().isEmpty());
			}
		}
	}
}
