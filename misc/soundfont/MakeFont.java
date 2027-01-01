import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
}
