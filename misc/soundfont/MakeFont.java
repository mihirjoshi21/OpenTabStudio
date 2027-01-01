import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import javax.sound.midi.Patch;

import com.sun.media.sound.ModelByteBuffer;
import com.sun.media.sound.SF2Instrument;
import com.sun.media.sound.SF2InstrumentRegion;
import com.sun.media.sound.SF2Layer;
import com.sun.media.sound.SF2LayerRegion;
import com.sun.media.sound.SF2Region;
import com.sun.media.sound.SF2Sample;
import com.sun.media.sound.SF2Soundbank;

/**
 * Replaces guitars of a General MIDI sound font by instruments of other sound fonts. See make.sh.
 * MakeFont base.sf2 output.sf2 program:gain in dB:guitar.sf2 ...
 */
public class MakeFont {

	/** some fonts have several recordings of each note, for different velocities. Only the one of this velocity is used */
	private static final int VELOCITY = 104;
	private static final double MAX_SECONDS = 10;
	private static final double FADE_SECONDS = 2.5;
	private static final int FIRST_NOTE = 8;	// lower keys are noises

	public static void main(String[] args) throws Exception {
		SF2Soundbank font = new SF2Soundbank(new File(args[0]));
		Map<SF2Sample, SF2Sample> otherSides = new HashMap<>();
		readOtherSides(font, otherSides);
		for (int i = 2; i < args.length; i++) {
			String[] guitar = args[i].split(":", 3);
			SF2Soundbank source = new SF2Soundbank(new File(guitar[2]));
			readOtherSides(source, otherSides);
			replace(font, Integer.parseInt(guitar[0]), Math.pow(10, Double.parseDouble(guitar[1]) / 20), source);
		}
		addNoises(font);
		removeUnused(font);
		List<SF2Sample> samples = Arrays.asList(font.getSamples());
		samples.forEach(sample -> sample.setSampleLink(Math.max(0, samples.indexOf(otherSides.get(sample)))));
		font.setName("OpenTabStudio GM");
		font.setTools("OpenTabStudio misc/soundfont");
		font.save(new File(args[1]));
		System.out.println(args[1] + ": " + font.getInstruments().length + " instruments, " + new File(args[1]).length() / 1000000 + " MB");
	}

	/** left and right samples refer to each other with their position in the file, which changes */
	private static void readOtherSides(SF2Soundbank font, Map<SF2Sample, SF2Sample> otherSides) {
		SF2Sample[] samples = font.getSamples();
		for (SF2Sample sample : samples) {
			if ((sample.getSampleType() & 1) == 0 && sample.getSampleLink() < samples.length) {
				otherSides.put(sample, samples[sample.getSampleLink()]);
			}
		}
	}

	private static void replace(SF2Soundbank font, int program, double gain, SF2Soundbank source) {
		SF2Instrument former = (SF2Instrument) font.getInstrument(new Patch(0, program));
		if (former == null || source.getInstruments().length != 1 || source.getLayers().length != 1) {
			throw new IllegalArgumentException("unexpected content, program " + program);
		}
		SF2Layer layer = source.getLayers()[0];
		layer.getRegions().removeIf(region -> !contains(region, SF2Region.GENERATOR_VELRANGE, VELOCITY));
		int lowest = layer.getRegions().stream().mapToInt(region -> range(region) & 0xff).min().orElseThrow();
		int highest = layer.getRegions().stream().mapToInt(region -> range(region) >> 8).max().orElseThrow();
		Set<SF2Sample> samples = new HashSet<>();
		Set<SF2Sample> looped = new HashSet<>();
		for (SF2LayerRegion region : layer.getRegions()) {
			region.getGenerators().remove(SF2Region.GENERATOR_VELRANGE);
			// guitars with a low tuning and notes after the last fret would have no sound
			int low = range(region) & 0xff;
			int high = range(region) >> 8;
			region.putInteger(SF2Region.GENERATOR_KEYRANGE, (low == lowest ? 0 : low) | (high == highest ? 127 : high) << 8);
			samples.add(region.getSample());
			if (region.contains(SF2Region.GENERATOR_SAMPLEMODES) && (region.getInteger(SF2Region.GENERATOR_SAMPLEMODES) & 1) != 0) {
				looped.add(region.getSample());
			}
		}
		for (SF2Sample sample : samples) {
			convert(sample, gain, looped.contains(sample));
			sample.setName(program + " " + sample.getName());
			font.addResource(sample);
		}
		layer.setName(former.getName());
		font.addResource(layer);

		SF2Instrument instrument = new SF2Instrument();
		instrument.setName(former.getName());
		instrument.setPatch(new Patch(0, program));
		SF2InstrumentRegion region = new SF2InstrumentRegion();
		region.setLayer(layer);
		instrument.getRegions().add(region);
		font.removeInstrument(former);
		font.addInstrument(instrument);
	}

	private static int range(SF2Region region) {
		return region.contains(SF2Region.GENERATOR_KEYRANGE) ? region.getInteger(SF2Region.GENERATOR_KEYRANGE) : 0x7f00;
	}

	private static boolean contains(SF2Region region, int generator, int value) {
		int range = region.contains(generator) ? region.getInteger(generator) : 0x7f00;
		return (range & 0xff) <= value && (range >> 8) >= value;
	}

	private static void convert(SF2Sample sample, double gain, boolean loop) {
		ModelByteBuffer data = sample.getDataBuffer();
		byte[] bytes = new byte[(int) data.capacity()];
		try (var input = data.getInputStream()) {
			input.readNBytes(bytes, 0, bytes.length);
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
		int rate = (int) sample.getSampleRate();
		int length = bytes.length / 2;
		int fade = 0;
		if (!loop && length > MAX_SECONDS * rate) {
			length = (int) (MAX_SECONDS * rate);
			fade = (int) (FADE_SECONDS * rate);
			sample.setStartLoop(0);
			sample.setEndLoop(0);
		}
		ByteBuffer samples = ByteBuffer.wrap(bytes, 0, length * 2).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < length; i++) {
			double value = samples.getShort(i * 2) * gain;
			if (i > length - fade) {
				value *= (double) (length - i) / fade;
			}
			if (Math.round(value) > 32767 || Math.round(value) < -32768) {
				throw new IllegalArgumentException("too loud: " + sample.getName());
			}
			samples.putShort(i * 2, (short) Math.round(value));
		}
		sample.setData(Arrays.copyOf(bytes, length * 2));
	}

	/** sounds which are not notes, for guitars and basses. Keys are the ones of MidiGuitarNoise */
	private static void addNoises(SF2Soundbank font) {
		double[][] noises = { Noises.golpe(true), Noises.golpe(false), Noises.deadSlap(), Noises.pickScrape(true), Noises.pickScrape(false), Noises.tap() };
		String[] names = { "Golpe finger", "Golpe thumb", "Dead slap", "Pick scrape down", "Pick scrape up", "Tap" };
		double[] volumes = { 1, 1, 1, 0.5, 0.5, 0.5 };
		SF2Layer layer = new SF2Layer(font);
		layer.setName("Guitar noises");
		font.addResource(layer);
		for (int key = 0; key < noises.length; key++) {
			SF2Sample sample = new SF2Sample(font);
			sample.setName(names[key]);
			sample.setData(Noises.toBytes(noises[key], volumes[key]));
			sample.setSampleRate(Noises.RATE);
			sample.setOriginalPitch(60);
			sample.setSampleType(1);
			font.addResource(sample);
			SF2LayerRegion region = new SF2LayerRegion();
			region.setSample(sample);
			region.putInteger(SF2Region.GENERATOR_KEYRANGE, key | key << 8);
			region.putInteger(SF2Region.GENERATOR_OVERRIDINGROOTKEY, key);
			boolean scrape = names[key].startsWith("Pick");
			region.putShort(SF2Region.GENERATOR_RELEASEVOLENV, (short) (scrape ? -3000 : 1200));	// a scrape stops with the note
			layer.getRegions().add(region);
			if (key != noises.length - 1) {	// twice as loud: these sounds are short, and have to be heard with a chord
				SF2LayerRegion again = new SF2LayerRegion();
				again.getGenerators().putAll(region.getGenerators());
				again.setSample(sample);
				layer.getRegions().add(again);
			}
		}
		for (SF2Instrument instrument : font.getInstruments()) {
			Patch patch = instrument.getPatch();
			if (patch.getBank() != 0 || patch.getProgram() < 24 || patch.getProgram() > 39 || instrument.toString().startsWith("Drum")) {
				continue;
			}
			for (SF2InstrumentRegion region : instrument.getRegions()) {
				region.putInteger(SF2Region.GENERATOR_KEYRANGE, Math.max(FIRST_NOTE, range(region) & 0xff) | (range(region) >> 8) << 8);
			}
			SF2InstrumentRegion region = new SF2InstrumentRegion();
			region.setLayer(layer);
			region.putInteger(SF2Region.GENERATOR_KEYRANGE, (FIRST_NOTE - 1) << 8);
			instrument.getRegions().add(region);
		}
	}

	private static void removeUnused(SF2Soundbank font) {
		Set<SF2Layer> layers = new HashSet<>();
		Set<SF2Sample> samples = new HashSet<>();
		for (SF2Instrument instrument : font.getInstruments()) {
			instrument.getRegions().forEach(region -> layers.add(region.getLayer()));
		}
		layers.forEach(layer -> layer.getRegions().forEach(region -> samples.add(region.getSample())));
		for (SF2Layer layer : font.getLayers()) {
			if (!layers.contains(layer)) {
				font.removeResource(layer);
			}
		}
		for (SF2Sample sample : font.getSamples()) {
			if (!samples.contains(sample)) {
				font.removeResource(sample);
			}
		}
	}

	/** calculated, not recorded. Always the same: random numbers have a fixed start */
	private static class Noises {

		static final int RATE = 44100;

		private final double[] data;
		private final Random random = new Random(1);

		private Noises(double seconds) {
			this.data = new double[(int) (seconds * RATE)];
		}

		/** something which is hit: frequency, level, and speed at which it gets silent */
		private Noises ring(double start, double[]... modes) {
			for (double[] mode : modes) {
				for (int i = (int) (start * RATE); i < this.data.length; i++) {
					double t = (double) i / RATE - start;
					this.data[i] += mode[1] * Math.sin(2 * Math.PI * mode[0] * t) * Math.exp(-mode[2] * t) * Math.min(1, t / 0.0006);
				}
			}
			return this;
		}

		/** short noise, between two frequencies */
		private Noises click(double start, double level, double speed, double low, double high) {
			double a = 0;
			double b = 0;
			double up = 1 - Math.exp(-2 * Math.PI * high / RATE);
			double down = 1 - Math.exp(-2 * Math.PI * low / RATE);
			for (int i = (int) (start * RATE); i < this.data.length; i++) {
				double t = (double) i / RATE - start;
				a += up * (this.random.nextGaussian() - a);
				b += down * (a - b);
				this.data[i] += level * (a - b) * Math.exp(-speed * t) * Math.min(1, t / 0.0004);
			}
			return this;
		}

		/** nails, or thumb, on the wood of an acoustic guitar */
		static double[] golpe(boolean finger) {
			if (finger) {
				double[][] body = { { 108, 0.55, 17 }, { 204, 0.9, 21 }, { 292, 0.6, 28 }, { 415, 0.5, 36 }, { 640, 0.38, 52 }, { 985, 0.26, 80 }, { 1720, 0.14, 130 } };
				// two nails do not arrive together
				return new Noises(0.5).ring(0, body).click(0, 1.3, 420, 1500, 7000).ring(0.007, scale(body, 0.5)).click(0.007, 0.8, 420, 1800, 8000).data;
			}
			return new Noises(0.6).ring(0, new double[][] { { 98, 1, 14 }, { 188, 0.75, 19 }, { 265, 0.35, 28 }, { 390, 0.18, 42 }, { 590, 0.08, 65 } }).click(0, 0.5, 250, 200, 1800).data;
		}

		/** hand on muted strings */
		static double[] deadSlap() {
			Noises noise = new Noises(0.5);
			double[] strings = { 82.4, 110, 146.8, 196, 246.9, 329.6 };
			for (int s = 0; s < strings.length; s++) {
				double start = s * 0.0011;
				for (int h = 1; h <= 7; h++) {
					noise.ring(start, new double[] { strings[s] * h * (1 + 0.002 * h * h), 0.34 / Math.pow(h, 0.8), 24 + 9 * h + 3 * s });
				}
				noise.click(start, 0.45, 210, 900, 6500);
			}
			return noise.ring(0, new double[] { 102, 0.5, 22 }, new double[] { 205, 0.4, 30 }).data;
		}

		/** finger which pushes a string on a fret */
		static double[] tap() {
			return new Noises(0.15).ring(0, new double[][] { { 190, 0.6, 60 }, { 430, 0.45, 85 }, { 1150, 0.3, 130 }, { 2900, 0.2, 200 } }).click(0, 0.7, 600, 1200, 6000).data;
		}

		/** edge of a pick which goes along a wound string: one small shock for each turn of the wire */
		static double[] pickScrape(boolean down) {
			double seconds = 2.6;
			Noises noise = new Noises(seconds);
			double phase = 0;
			double speed = 0;
			double rough = 0;
			double low = 0;
			double lower = 0;
			for (int i = 0; i < noise.data.length; i++) {
				double t = (double) i / RATE;
				double position = Math.min(1, t / 2.2);
				double frequency = 2300 * Math.pow(0.24, down ? position : 1 - position);
				speed += 0.0008 * (noise.random.nextGaussian() - speed);	// hand is not regular
				phase += frequency * (1 + 1.6 * speed) / RATE;
				double turn = phase - Math.floor(phase);
				rough += 0.45 * (noise.random.nextGaussian() - rough);
				double shock = Math.exp(-7 * turn) * (1 + 0.9 * rough) - 0.14;
				double value = Math.tanh(2.6 * (shock + 0.22 * rough));
				low += 0.55 * (value - low);		// without the highest and the lowest frequencies
				lower += 0.045 * (low - lower);
				noise.data[i] = (low - lower) * Math.min(1, t / 0.02) * Math.min(1, (seconds - t) / 0.3);
			}
			return noise.data;
		}

		private static double[][] scale(double[][] modes, double level) {
			double[][] result = new double[modes.length][];
			for (int i = 0; i < modes.length; i++) {
				result[i] = new double[] { modes[i][0] * 1.03, modes[i][1] * level, modes[i][2] };
			}
			return result;
		}

		static byte[] toBytes(double[] data, double volume) {
			double peak = Arrays.stream(data).map(Math::abs).max().orElse(1);
			ByteBuffer bytes = ByteBuffer.allocate(data.length * 2).order(ByteOrder.LITTLE_ENDIAN);
			for (int i = 0; i < data.length; i++) {
				double end = Math.min(1, (data.length - i) / (0.01 * RATE));
				bytes.putShort((short) Math.round(data[i] / peak * volume * end * 32000));
			}
			return bytes.array();
		}
	}
}
