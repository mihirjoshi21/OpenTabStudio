package app.tuxguitar.player.effects;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;

/**
 * Settings of the amplifier and pedals of a channel. They are the same on a computer and in a browser.
 *
 * Format: the song stores one parameter of the channel, its key is {@link #PARAMETER}, its value is a text like
 * <pre>1;preset=rock;on=1;drive.on=1;drive.type=crunch;drive.gain=55;cab.on=1;cab.type=file;cab.file=My cabinet.wav</pre>
 * The first value is the version of the format. Then there are names and values, in any order, with the limits of {@link #CONTROLS}.
 * "block.on" switches a block on. A name which is not known is ignored, a value which is not there (or not valid) is the default one.
 * In names of files "%", ";", "=" and line ends are written as % and 2 hexadecimal digits. Files themselves are not in the song:
 * only their name without folder, each computer or browser keeps its own copy or path.
 * "drive.type=file" with "drive.file" is an amp capture (.nam). Where it is missing, or can not be played, "crunch" is used.
 * A channel without this parameter, or without "on=1", sounds as if there were no effects at all.
 */
public class TGEffectSettings {

	public static final String PARAMETER = "effects";
	public static final String VERSION = "1";

	public static final String FILE = "file";

	/** a value which can be changed. Numbers, or one of the options */
	public static class Control {

		private final String id;
		private final String unit;
		private final double minimum;
		private final double maximum;
		private final double step;
		private final double value;
		private final String[] options;

		private Control(String id, String unit, double minimum, double maximum, double step, double value, String... options) {
			this.id = id;
			this.unit = unit;
			this.minimum = minimum;
			this.maximum = maximum;
			this.step = step;
			this.value = value;
			this.options = options;
		}

		/** name of the block, a point, name of the value */
		public String getId() {
			return this.id;
		}

		public String getBlock() {
			int point = this.id.indexOf('.');
			return (point < 0 ? "" : this.id.substring(0, point));
		}

		public String getUnit() {
			return this.unit;
		}

		public double getMinimum() {
			return this.minimum;
		}

		public double getMaximum() {
			return this.maximum;
		}

		public double getStep() {
			return this.step;
		}

		public double getDefault() {
			return this.value;
		}

		/** empty for a number. Otherwise the value is an index of this list, and its text is stored */
		public String[] getOptions() {
			return this.options;
		}

		private double limit(double number) {
			if (Double.isNaN(number)) {
				return this.value;
			}
			double rounded = Math.round(number / this.step) * this.step;
			return Math.max(this.minimum, Math.min(this.maximum, Math.round(rounded * 100) / 100d));
		}
	}

	/** in the order in which the sound goes through them */
	public static final String[] BLOCKS = { "gate", "comp", "drive", "amp", "cab", "phaser", "chorus", "tremolo", "delay", "reverb" };

	/** length of a repetition of the delay: in quarters */
	static final double[] DELAY_QUARTERS = { 0, 1, 0.75, 2 / 3d, 0.5, 1 / 3d, 0.25 };

	public static final List<Control> CONTROLS = Collections.unmodifiableList(createControls());

	private static final Map<String, Control> CONTROLS_BY_ID = createMap();

	private final Map<String, Double> numbers = new HashMap<String, Double>();
	private String preset = "";
	private String cabinetFile = "";
	private String captureFile = "";

	private static List<Control> createControls() {
		List<Control> list = new ArrayList<Control>();
		list.add(new Control("level", "dB", -20, 12, 0.5, 0));
		list.add(new Control("gate.threshold", "dB", -80, -20, 1, -60));
		list.add(new Control("comp.amount", "%", 0, 100, 1, 40));
		list.add(new Control("comp.attack", "ms", 1, 50, 1, 10));
		list.add(options("drive.type", "soft", "crunch", "high", "fuzz", FILE));
		list.add(new Control("drive.gain", "%", 0, 100, 1, 40));
		list.add(new Control("drive.tone", "%", 0, 100, 1, 50));
		list.add(new Control("drive.level", "dB", -20, 12, 1, 0));
		list.add(new Control("amp.bass", "", 0, 10, 0.5, 5));
		list.add(new Control("amp.middle", "", 0, 10, 0.5, 5));
		list.add(new Control("amp.treble", "", 0, 10, 0.5, 5));
		list.add(new Control("amp.presence", "", 0, 10, 0.5, 5));
		list.add(options("cab.type", "small", "medium", "large", "bass", "radio", FILE));
		list.add(new Control("phaser.rate", "Hz", 0.1, 6, 0.1, 0.6));
		list.add(new Control("phaser.depth", "%", 0, 100, 1, 70));
		list.add(new Control("phaser.feedback", "%", 0, 90, 1, 40));
		list.add(new Control("chorus.rate", "Hz", 0.1, 6, 0.1, 0.8));
		list.add(new Control("chorus.depth", "%", 0, 100, 1, 40));
		list.add(new Control("chorus.mix", "%", 0, 100, 1, 50));
		list.add(new Control("tremolo.rate", "Hz", 0.5, 12, 0.1, 5));
		list.add(new Control("tremolo.depth", "%", 0, 100, 1, 50));
		list.add(options("delay.sync", "off", "4", "8d", "4t", "8", "8t", "16"));
		list.add(new Control("delay.time", "ms", 20, 2000, 5, 350));
		list.add(new Control("delay.feedback", "%", 0, 90, 1, 30));
		list.add(new Control("delay.mix", "%", 0, 100, 1, 25));
		list.add(options("reverb.type", "room", "spring"));
		list.add(new Control("reverb.size", "%", 0, 100, 1, 40));
		list.add(new Control("reverb.mix", "%", 0, 100, 1, 20));
		return list;
	}

	private static Control options(String id, String... options) {
		return new Control(id, "", 0, options.length - 1, 1, 0, options);
	}

	private static Map<String, Control> createMap() {
		Map<String, Control> map = new LinkedHashMap<String, Control>();
		for (Control control : CONTROLS) {
			map.put(control.getId(), control);
		}
		return map;
	}

	/** @param text value of the parameter, null for no effects */
	public static TGEffectSettings parse(String text) {
		TGEffectSettings settings = new TGEffectSettings();
		if (text != null) {
			for (String part : text.split(";")) {
				int equal = part.indexOf('=');
				if (equal > 0) {
					settings.read(part.substring(0, equal).trim(), part.substring(equal + 1).trim());
				}
			}
		}
		return settings;
	}

	private void read(String id, String value) {
		Control control = CONTROLS_BY_ID.get(id);
		if (id.equals("preset")) {
			this.preset = decode(value);
		} else if (id.equals("cab.file")) {
			this.cabinetFile = decode(value);
		} else if (id.equals("drive.file")) {
			this.captureFile = decode(value);
		} else if (id.equals("on") || (id.endsWith(".on") && isBlock(id.substring(0, id.length() - 3)))) {
			this.numbers.put(id, value.equals("1") ? 1d : 0d);
		} else if (control != null && control.getOptions().length > 0) {
			this.setOption(id, value);
		} else if (control != null) {
			try {
				this.set(id, Double.parseDouble(value));
			} catch (NumberFormatException e) {
				// the default value is used
			}
		}
	}

	private static boolean isBlock(String name) {
		for (String block : BLOCKS) {
			if (block.equals(name)) {
				return true;
			}
		}
		return false;
	}

	/** settings of the channel */
	public static TGEffectSettings get(TGChannel channel) {
		return parse(getText(channel));
	}

	/** @return null if there are no effects */
	public static String getText(TGChannel channel) {
		for (int i = 0; i < channel.countParameters(); i++) {
			if (PARAMETER.equals(channel.getParameter(i).getKey())) {
				return channel.getParameter(i).getValue();
			}
		}
		return null;
	}

	/** @param settings null to remove the effects */
	public static void set(TGFactory factory, TGChannel channel, TGEffectSettings settings) {
		for (int i = channel.countParameters() - 1; i >= 0; i--) {
			if (PARAMETER.equals(channel.getParameter(i).getKey())) {
				channel.removeParameter(i);
			}
		}
		if (settings != null) {
			TGChannelParameter parameter = factory.newChannelParameter();
			parameter.setKey(PARAMETER);
			parameter.setValue(settings.toString());
			channel.addParameter(parameter);
		}
	}

	public boolean isOn() {
		return this.isOn("");
	}

	/** @param block empty for the whole chain */
	public boolean isOn(String block) {
		Double value = this.numbers.get(block.isEmpty() ? "on" : block + ".on");
		return (value != null && value != 0);
	}

	public void setOn(String block, boolean on) {
		this.numbers.put(block.isEmpty() ? "on" : block + ".on", on ? 1d : 0d);
	}

	public double get(String id) {
		Double value = this.numbers.get(id);
		return (value != null ? value : CONTROLS_BY_ID.get(id).getDefault());
	}

	public void set(String id, double value) {
		this.numbers.put(id, CONTROLS_BY_ID.get(id).limit(value));
	}

	public String getOption(String id) {
		return CONTROLS_BY_ID.get(id).getOptions()[(int) this.get(id)];
	}

	/** an option which is not known changes nothing */
	public void setOption(String id, String option) {
		String[] options = CONTROLS_BY_ID.get(id).getOptions();
		for (int i = 0; i < options.length; i++) {
			if (options[i].equals(option)) {
				this.numbers.put(id, (double) i);
			}
		}
	}

	/** preset which was chosen last: its values may have been changed since then. Empty if there is not any */
	public String getPreset() {
		return this.preset;
	}

	public void setPreset(String preset) {
		this.preset = preset;
	}

	/** name of the sound file of a speaker cabinet, without its folder */
	public String getCabinetFile() {
		return this.cabinetFile;
	}

	public void setCabinetFile(String cabinetFile) {
		this.cabinetFile = cabinetFile;
	}

	/** @return file of the speaker cabinet which is needed for the sound, null if there is not any */
	public String getNeededFile() {
		return (this.isOn() && this.isOn("cab") && FILE.equals(this.getOption("cab.type")) && !this.cabinetFile.isEmpty() ? this.cabinetFile : null);
	}

	/** name of the amp capture, without its folder */
	public String getCaptureFile() {
		return this.captureFile;
	}

	public void setCaptureFile(String captureFile) {
		this.captureFile = captureFile;
	}

	/** @return amp capture which is needed for the sound, null if there is not any */
	public String getNeededCapture() {
		return (this.isOn() && this.isOn("drive") && FILE.equals(this.getOption("drive.type")) && !this.captureFile.isEmpty() ? this.captureFile : null);
	}

	/** seconds which are heard after the last note, at most */
	public double getTail(double tempo) {
		if (!this.isOn()) {
			return 0;
		}
		double tail = (this.isOn("drive") ? 0.8 : 0.3);	// the soft end of a note becomes loud
		if (this.isOn("delay")) {
			// until repetitions are 60 dB softer
			double feedback = Math.max(0.01, this.get("delay.feedback") / 100 * TGEffectChain.DELAY_LOSS);
			tail += getDelay(tempo) * (1 + Math.log(0.001) / Math.log(feedback));
		}
		if (this.isOn("reverb")) {
			tail += TGEffectReverb.getTime(this.get("reverb.size") / 100);
		}
		return Math.min(MAXIMUM_TAIL, tail);
	}

	public static final double MAXIMUM_TAIL = 20;

	/** @return seconds */
	double getDelay(double tempo) {
		double quarters = DELAY_QUARTERS[(int) this.get("delay.sync")];
		return Math.max(0.02, Math.min(TGEffectChain.MAXIMUM_DELAY, quarters > 0 ? quarters * 60 / Math.max(10, tempo) : this.get("delay.time") / 1000));
	}

	/** all values of blocks which are on are written: the sound stays the same if a default value is changed later */
	public String toString() {
		StringBuilder text = new StringBuilder(VERSION);
		if (!this.preset.isEmpty()) {
			text.append(";preset=").append(encode(this.preset));
		}
		text.append(";on=").append(this.isOn() ? 1 : 0);
		for (String block : BLOCKS) {
			if (this.isOn(block)) {
				text.append(";").append(block).append(".on=1");
			}
		}
		for (Control control : CONTROLS) {
			double value = this.get(control.getId());
			if (value != control.getDefault() || control.getBlock().isEmpty() || this.isOn(control.getBlock())) {
				text.append(";").append(control.getId()).append("=");
				text.append(control.getOptions().length > 0 ? control.getOptions()[(int) value] : format(value));
			}
		}
		if (!this.cabinetFile.isEmpty()) {
			text.append(";cab.file=").append(encode(this.cabinetFile));
		}
		if (!this.captureFile.isEmpty()) {
			text.append(";drive.file=").append(encode(this.captureFile));
		}
		return text.toString();
	}

	/** also used to show a value */
	public static String format(double value) {
		long hundredths = Math.round(Math.abs(value) * 100);
		String text = (value < 0 && hundredths > 0 ? "-" : "") + (hundredths / 100);
		if (hundredths % 100 != 0) {
			text += "." + (hundredths % 100 / 10) + (hundredths % 10 != 0 ? String.valueOf(hundredths % 10) : "");
		}
		return text;
	}

	private static String encode(String text) {
		StringBuilder result = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '%' || c == ';' || c == '=' || c < ' ') {
				result.append('%').append(Character.forDigit(c / 16, 16)).append(Character.forDigit(c % 16, 16));
			} else {
				result.append(c);
			}
		}
		return result.toString();
	}

	private static String decode(String text) {
		StringBuilder result = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			int first = (text.charAt(i) == '%' && i + 2 < text.length() ? Character.digit(text.charAt(i + 1), 16) : -1);
			int second = (first < 0 ? -1 : Character.digit(text.charAt(i + 2), 16));
			if (second >= 0) {
				result.append((char) (first * 16 + second));
				i += 2;
			} else {
				result.append(text.charAt(i));
			}
		}
		return result.toString();
	}
}
