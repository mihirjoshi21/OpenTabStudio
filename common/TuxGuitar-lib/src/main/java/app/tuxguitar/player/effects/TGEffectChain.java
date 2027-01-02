package app.tuxguitar.player.effects;

/**
 * Amplifier and pedals for the sound of one channel: noise gate, compressor, drive, tone of the amplifier, speaker cabinet,
 * chorus, tremolo, delay, reverb. Blocks which are off need no time.
 *
 * The same class is used by the application and (as JavaScript) by pages in a browser. It has no threads, no files and
 * does not create objects while it plays. {@link #process} is called by the thread which plays, {@link #set} by any other one.
 */
public class TGEffectChain {

	/** samples between 2 changes of values */
	static final int STEP = 32;
	/** part of the way which a value does at each step: about 15 ms */
	static final double SPEED = 0.05;
	static final double MAXIMUM_DELAY = 2;
	static final double DELAY_LOSS = 1;

	/** loudest samples of a guitar are around this value */
	private static final double REFERENCE = 0.3;
	private static final double SILENCE = 1.5e-5;	// half of the smallest value of a sound with 16 bits
	private static final double LIMIT = 0.85;

	private final double rate;
	private final double inputVolume;

	private final TGEffectValue on = value();
	private final TGEffectValue sound = new TGEffectValue(0.12);	// 0 while a block is replaced by another one
	private final TGEffectValue level = value();
	private final TGEffectValue width = value();	// 0 when left and right go through the same amplifier
	private final TGEffectValue gateOn = value();
	private final TGEffectValue compressorOn = value();
	private final TGEffectValue driveOn = value();
	private final TGEffectValue driveLevel = value();
	private final TGEffectValue ampOn = value();
	private final TGEffectValue[] tones = { value(), value(), value(), value() };
	private final TGEffectValue cabinetOn = value();
	private final TGEffectValue phaserDepth = value();
	private final TGEffectValue chorusMix = value();
	private final TGEffectValue chorusDepth = value();
	private final TGEffectValue tremoloDepth = value();
	private final TGEffectValue delayOn = value();	// what goes in: otherwise the first repetition would start with a click
	private final TGEffectValue delayMix = value();
	private final TGEffectValue reverbOn = value();
	private final TGEffectValue reverbMix = value();
	private final TGEffectValue captureGain = value();
	private final TGEffectValue spring = value();	// 0: reverb of a room, 1: of a spring
	private final TGEffectValue[] all = { this.on, this.sound, this.level, this.width, this.gateOn, this.compressorOn, this.driveOn, this.driveLevel, this.ampOn,
		this.tones[0], this.tones[1], this.tones[2], this.tones[3], this.cabinetOn, this.chorusMix, this.chorusDepth, this.tremoloDepth, this.delayOn, this.delayMix, this.reverbOn, this.reverbMix, this.captureGain, this.spring, this.phaserDepth };

	private final TGEffectDrive drive;
	private TGEffectAmplifier amplifier;	// instead of the drive, if there is one
	private final TGEffectFilter[] toneFilters;
	private TGEffectCabinet cabinet;
	private TGEffectCabinet cabinetRight;	// only for a recorded response with 2 channels
	private final TGEffectDelay delay;
	private final TGEffectReverb reverb;
	private final TGEffectSpring springReverb;
	private final TGEffectPhaser phaser;

	private double gateThreshold;
	private double gateEnvelope;
	private double gateGain;
	private int gateHold;
	private double compressorThreshold;
	private double compressorRatio;
	private double compressorVolume;
	private double compressorAttack;
	private double compressorEnvelope;
	private double compressorReduction;
	private double chorusRate;
	private double chorusPhase;
	private double[][] chorusLines;
	private int chorusPosition;
	private double tremoloRate;
	private double tremoloPhase;

	private final double[] left = new double[STEP];
	private final double[] right = new double[STEP];
	private final double[] dryLeft = new double[STEP];
	private final double[] dryRight = new double[STEP];
	private final double[] middle = new double[STEP];
	private final double[] middleRight = new double[STEP];
	private final double[] a = new double[STEP];
	private final double[] b = new double[STEP];
	private final double[] springLeft = new double[STEP];
	private final double[] springRight = new double[STEP];

	private TGEffectSettings settings = new TGEffectSettings();
	private volatile Change change;	// wanted by another thread
	private Change replacing;	// waits for a silence
	private double tempo = 120;
	private boolean idle = true;	// nothing has to be calculated
	private boolean silent = true;	// last sound which came in
	private double quiet;

	private static class Change {
		private TGEffectSettings settings;
		private int driveType;
		private int cabinetType;
		private TGImpulseResponse response;
		private TGEffectAmplifier amplifier;
		private TGEffectCabinet cabinet;
		private TGEffectCabinet cabinetRight;
	}

	private Change current;

	public TGEffectChain(double rate) {
		this(rate, 1);
	}

	/** @param inputVolume correction for a synthesizer which is not as loud as the one of the application. The result has the loudness of this synthesizer */
	public TGEffectChain(double rate, double inputVolume) {
		this.rate = rate;
		this.inputVolume = inputVolume;
		this.drive = new TGEffectDrive(rate);
		this.cabinet = new TGEffectCabinet(rate);
		this.toneFilters = new TGEffectFilter[] { new TGEffectFilter(rate), new TGEffectFilter(rate), new TGEffectFilter(rate), new TGEffectFilter(rate) };
		this.delay = new TGEffectDelay(rate);
		this.reverb = new TGEffectReverb(rate);
		this.springReverb = new TGEffectSpring(rate);
		this.phaser = new TGEffectPhaser(rate);
		this.chorusLines = new double[2][(int) Math.ceil(0.04 * rate)];
		this.sound.setTarget(1);
		this.sound.jump();
	}

	private static TGEffectValue value() {
		return new TGEffectValue(SPEED);
	}

	/** heard at once, also while the song is played. @param response of the speaker cabinet, null if it is not needed or not there: then the usual one is used */
	public void set(TGEffectSettings settings, TGImpulseResponse response) {
		this.set(settings, response, null);
	}

	/** @param amplifier an amp capture, null if it is not needed or not there: then the usual distortion is used */
	public void set(TGEffectSettings settings, TGImpulseResponse response, TGEffectAmplifier amplifier) {
		Change change = new Change();
		change.settings = settings;
		change.driveType = (int) settings.get("drive.type");
		change.amplifier = (change.driveType == TGEffectDrive.FILE ? amplifier : null);
		change.driveType = (change.driveType == TGEffectDrive.FILE ? TGEffectDrive.CRUNCH : change.driveType);
		change.cabinetType = (int) settings.get("cab.type");
		change.response = (change.cabinetType == TGEffectCabinet.FILE ? response : null);
		Change last = this.change;
		last = (last != null ? last : this.replacing != null ? this.replacing : this.current);
		if (last != null && last.cabinetType == change.cabinetType && last.response == change.response) {
			change.cabinet = last.cabinet;
			change.cabinetRight = last.cabinetRight;
		} else {
			change.cabinet = new TGEffectCabinet(this.rate);
			change.cabinet.set(change.cabinetType, change.response == null ? null : change.response.getSamples(0, this.rate));
			if (change.response != null && change.response.isStereo()) {
				change.cabinetRight = new TGEffectCabinet(this.rate);
				change.cabinetRight.set(change.cabinetType, change.response.getSamples(1, this.rate));
			}
		}
		this.change = change;
	}

	/** @param tempo quarters in a minute, for a delay which follows the song */
	public void setTempo(double tempo) {
		if (tempo > 0 && Math.abs(tempo - this.tempo) > 0.01) {
			this.tempo = tempo;
			this.updateDelay();
		}
	}

	private void updateDelay() {
		this.delay.set(this.settings.getDelay(this.tempo) * this.rate, this.settings.get("delay.feedback") / 100);
	}

	/** @return true if the sound is not changed at all */
	public boolean isOff() {
		return (this.change == null && this.on.isZero());
	}

	/** @return true if something is still heard after the last note */
	public boolean isRinging() {
		return (!this.isOff() && !this.idle);
	}

	private static double volume(double decibels) {
		return Math.pow(10, decibels / 20);
	}

	private void apply(Change change) {
		TGEffectSettings s = change.settings;
		this.settings = s;
		boolean replace = (this.current == null || this.current.driveType != change.driveType || this.current.amplifier != change.amplifier || this.current.cabinet != change.cabinet);
		this.on.setTarget(s.isOn() ? 1 : 0);
		this.level.setTarget(volume(s.get("level")));
		boolean amplifier = (s.isOn("drive") || s.isOn("amp") || s.isOn("cab"));
		this.width.setTarget(amplifier ? 0 : 1);
		this.gateOn.setTarget(s.isOn("gate") ? 1 : 0);
		this.gateThreshold = volume(s.get("gate.threshold"));
		this.compressorOn.setTarget(s.isOn("comp") ? 1 : 0);
		double amount = s.get("comp.amount") / 100;
		this.compressorThreshold = -14 - 28 * amount;
		this.compressorRatio = 1 + 9 * amount;
		// notes of a usual loudness stay as loud as before
		this.compressorVolume = (-14 - this.compressorThreshold) * (1 - 1 / this.compressorRatio);
		this.compressorAttack = 1 - Math.exp(-1000 / (s.get("comp.attack") * this.rate));
		this.driveOn.setTarget(s.isOn("drive") ? 1 : 0);
		this.driveLevel.setTarget(volume(s.get("drive.level")));
		this.drive.set(s.get("drive.gain") / 100, s.get("drive.tone") / 100);
		this.captureGain.setTarget(s.get("drive.gain") / 100);
		this.ampOn.setTarget(s.isOn("amp") ? 1 : 0);
		this.tones[0].setTarget((s.get("amp.bass") - 5) * 3.2);
		this.tones[1].setTarget((s.get("amp.middle") - 5) * 3);
		this.tones[2].setTarget((s.get("amp.treble") - 5) * 3.2);
		this.tones[3].setTarget((s.get("amp.presence") - 5) * 2.4);
		this.cabinetOn.setTarget(s.isOn("cab") ? 1 : 0);
		this.phaserDepth.setTarget(s.isOn("phaser") ? s.get("phaser.depth") / 100 : 0);
		this.phaser.set(s.get("phaser.rate"), s.get("phaser.feedback") / 100);
		this.chorusMix.setTarget(s.isOn("chorus") ? s.get("chorus.mix") / 100 : 0);
		this.chorusDepth.setTarget(s.get("chorus.depth") / 100);
		this.chorusRate = s.get("chorus.rate");
		this.tremoloDepth.setTarget(s.isOn("tremolo") ? s.get("tremolo.depth") / 100 : 0);
		this.tremoloRate = s.get("tremolo.rate");
		this.updateDelay();
		this.delayOn.setTarget(s.isOn("delay") ? 1 : 0);
		this.delayMix.setTarget(s.isOn("delay") ? s.get("delay.mix") / 100 : 0);
		this.reverbOn.setTarget(s.isOn("reverb") ? 1 : 0);
		this.reverbMix.setTarget(s.isOn("reverb") ? s.get("reverb.mix") / 100 * 1.4 : 0);
		this.reverb.setSize(s.get("reverb.size") / 100);
		this.springReverb.setSize(s.get("reverb.size") / 100);
		this.spring.setTarget(s.getOption("reverb.type").equals("spring") ? 1 : 0);
		if (replace && (this.idle || this.on.isZero() || this.current == null)) {
			this.replace(change);
		} else if (replace) {
			this.replacing = change;
			this.sound.setTarget(0);
		} else {
			this.current = change;
			if (this.replacing != null) {	// back to what it was
				this.replacing = null;
				this.sound.setTarget(1);
			}
		}
		if (this.idle || this.on.isZero()) {
			this.jump();
		}
	}

	private void replace(Change change) {
		if (this.current == null || this.current.driveType != change.driveType) {
			this.drive.setType(change.driveType);
		}
		if (this.amplifier != change.amplifier) {
			this.amplifier = change.amplifier;
			this.resetDrive();
		}
		this.cabinet = change.cabinet;
		this.cabinetRight = change.cabinetRight;
		this.current = change;
		this.replacing = null;
		this.sound.setTarget(1);
	}

	/** effects are not heard now: all values are taken at once. Switching on is smooth if there is a sound */
	private void jump() {
		for (TGEffectValue value : this.all) {
			if (value != this.on || this.silent) {
				value.jump();
			}
		}
		this.drive.jump();
		this.updateTones();
		this.delay.jump();
		this.reverb.jump();
		this.springReverb.jump();
		this.phaser.jump();
	}

	private void updateTones() {
		this.toneFilters[0].lowShelf(160, this.tones[0].get());
		this.toneFilters[1].peak(650, 0.7, this.tones[1].get());
		this.toneFilters[2].highShelf(2200, this.tones[2].get());
		this.toneFilters[3].peak(4200, 0.8, this.tones[3].get());
	}

	private void resetDrive() {
		this.drive.reset();
		if (this.amplifier != null) {
			this.amplifier.reset();
		}
	}

	private void reset() {
		this.resetDrive();
		this.cabinet.reset();
		if (this.cabinetRight != null) {
			this.cabinetRight.reset();
		}
		for (TGEffectFilter filter : this.toneFilters) {
			filter.reset();
		}
		this.delay.reset();
		this.reverb.reset();
		this.springReverb.reset();
		this.phaser.reset();
		java.util.Arrays.fill(this.chorusLines[0], 0);
		java.util.Arrays.fill(this.chorusLines[1], 0);
		this.gateEnvelope = 0;
		this.gateGain = 0;
		this.gateHold = 0;
		this.compressorEnvelope = 0;
		this.compressorReduction = 0;
	}

	/** replaces the sound. Values are between -1 and 1. @return false if nothing was changed */
	public boolean process(float[] left, float[] right, int length) {
		boolean changed = false;
		for (int start = 0; start < length; start += STEP) {
			int count = Math.min(STEP, length - start);
			for (int i = 0; i < count; i++) {
				this.left[i] = left[start + i];
				this.right[i] = right[start + i];
			}
			if (this.processStep(count)) {
				for (int i = 0; i < count; i++) {
					left[start + i] = (float) this.left[i];
					right[start + i] = (float) this.right[i];
				}
				changed = true;
			}
		}
		return changed;
	}

	/** samples of the next step: at most {@link #STEP}. For callers which have their own arrays */
	public double[] getLeft() {
		return this.left;
	}

	public double[] getRight() {
		return this.right;
	}

	/** @return false if the sound was not changed */
	public boolean processStep(int length) {
		Change change = this.change;
		if (change != null) {
			this.change = null;
			this.apply(change);
		}
		double loudest = 0;
		for (int i = 0; i < length; i++) {
			loudest = Math.max(loudest, Math.max(Math.abs(this.left[i]), Math.abs(this.right[i])));
		}
		this.silent = (loudest < 1e-9);
		if (this.on.isZero()) {
			if (!this.idle) {
				this.reset();
				this.idle = true;
			}
			if (this.replacing != null) {
				this.replace(this.replacing);
				this.sound.jump();
			}
			return false;
		}
		if (this.idle && this.silent && this.on.get() == this.on.getTarget()) {
			return false;
		}
		if (loudest >= SILENCE) {
			this.quiet = 0;
		}
		this.idle = false;

		for (int i = 0; i < length; i++) {
			this.dryLeft[i] = this.left[i];
			this.dryRight[i] = this.right[i];
			this.left[i] *= this.inputVolume;
			this.right[i] *= this.inputVolume;
		}
		this.stepValues();
		if (!this.gateOn.isZero()) {
			this.gate(length);
		}
		if (!this.compressorOn.isZero()) {
			this.compress(length);
		}
		this.amplify(length);
		if (!this.phaserDepth.isZero()) {
			this.phaser.process(this.left, this.right, length, this.phaserDepth.getPrevious(), this.phaserDepth.get());
		}
		this.chorus(length);
		if (!this.tremoloDepth.isZero()) {
			this.tremolo(length);
		}
		if (!this.delayMix.isZero()) {
			this.scale(this.delayOn, length);
			this.delay.process(this.middle, this.middleRight, length, this.a, this.b);
			this.add(this.delayMix, length);
		}
		if (!this.reverbMix.isZero()) {
			this.scale(this.reverbOn, length);
			for (int i = 0; i < length; i++) {
				this.middle[i] = (this.middle[i] + this.middleRight[i]) / 2;
			}
			this.reverberate(length);
			this.add(this.reverbMix, length);
		}
		return this.finish(length);
	}

	private void reverberate(int length) {
		if (this.spring.isZero()) {
			this.reverb.process(this.middle, length, this.a, this.b);
		} else if (this.spring.get() == 1 && this.spring.getPrevious() == 1) {
			this.springReverb.process(this.middle, length, this.a, this.b);
		} else {	// from one kind to the other one
			System.arraycopy(this.middle, 0, this.middleRight, 0, length);
			this.reverb.process(this.middleRight, length, this.a, this.b);
			this.springReverb.process(this.middle, length, this.springLeft, this.springRight);
			mix(this.spring, this.a, this.springLeft, length);
			mix(this.spring, this.b, this.springRight, length);
		}
	}

	private void stepValues() {
		boolean tonesMoved = false;
		for (TGEffectValue value : this.all) {
			if (value.step()) {
				tonesMoved |= (value == this.tones[0] || value == this.tones[1] || value == this.tones[2] || value == this.tones[3]);
				if (value.get() == 0) {
					this.forget(value);
				}
				if (value == this.spring && value.get() == 1) {
					this.reverb.reset();
				}
			}
		}
		if (tonesMoved) {
			this.updateTones();
		}
		if (this.replacing != null && this.sound.get() == 0) {
			this.replace(this.replacing);
		}
	}

	/** a block which is off does not keep an old sound */
	private void forget(TGEffectValue value) {
		if (value == this.driveOn) {
			this.resetDrive();
		} else if (value == this.cabinetOn) {
			this.cabinet.reset();
			if (this.cabinetRight != null) {
				this.cabinetRight.reset();
			}
		} else if (value == this.delayMix) {
			this.delay.reset();
		} else if (value == this.reverbMix) {
			this.reverb.reset();
			this.springReverb.reset();
		} else if (value == this.spring) {
			this.springReverb.reset();
		} else if (value == this.phaserDepth) {
			this.phaser.reset();
		}
	}

	/** the sound which goes into a block */
	private void scale(TGEffectValue part, int length) {
		double volume = part.getPrevious();
		double change = (part.get() - volume) / length;
		for (int i = 0; i < length; i++) {
			volume += change;
			this.middle[i] = this.left[i] * volume;
			this.middleRight[i] = this.right[i] * volume;
		}
	}

	private void add(TGEffectValue mix, int length) {
		double volume = mix.getPrevious();
		double change = (mix.get() - volume) / length;
		for (int i = 0; i < length; i++) {
			volume += change;
			this.left[i] += this.a[i] * volume;
			this.right[i] += this.b[i] * volume;
		}
	}

	private void gate(int length) {
		double release = Math.exp(-1 / (0.012 * this.rate));
		double open = 1 - Math.exp(-1 / (0.0008 * this.rate));
		double close = 1 - Math.exp(-1 / (0.05 * this.rate));
		double part = this.gateOn.get();
		for (int i = 0; i < length; i++) {
			this.gateEnvelope = Math.max(this.gateEnvelope * release, Math.max(Math.abs(this.left[i]), Math.abs(this.right[i])));
			if (this.gateEnvelope > this.gateThreshold) {
				this.gateHold = (int) (0.04 * this.rate);
			} else if (this.gateHold > 0 && this.gateEnvelope < this.gateThreshold * 0.5) {
				this.gateHold--;
			}
			this.gateGain += (this.gateHold > 0 ? open * (1 - this.gateGain) : -close * this.gateGain);
			double gain = 1 - part + part * this.gateGain;
			this.left[i] *= gain;
			this.right[i] *= gain;
		}
		this.gateEnvelope = (this.gateEnvelope < 1e-12 ? 0 : this.gateEnvelope);
		this.gateGain = (this.gateGain < 1e-9 ? 0 : this.gateGain);
	}

	private void compress(int length) {
		double fall = Math.exp(-1 / (0.02 * this.rate));
		double release = 1 - Math.exp(-1 / (0.14 * this.rate));
		double part = this.compressorOn.get();
		double slope = 1 - 1 / this.compressorRatio;
		for (int i = 0; i < length; i++) {
			this.compressorEnvelope = Math.max(this.compressorEnvelope * fall, Math.max(Math.abs(this.left[i]), Math.abs(this.right[i])));
			double over = (this.compressorEnvelope < 1e-6 ? 0 : 20 * Math.log10(this.compressorEnvelope) - this.compressorThreshold);
			double reduction = Math.max(0, over) * slope;
			this.compressorReduction += (reduction - this.compressorReduction) * (reduction > this.compressorReduction ? this.compressorAttack : release);
			double gain = Math.exp((this.compressorVolume - this.compressorReduction) * part * 0.11512925464970229);
			this.left[i] *= gain;
			this.right[i] *= gain;
		}
		this.compressorEnvelope = (this.compressorEnvelope < 1e-12 ? 0 : this.compressorEnvelope);
	}

	/** drive, tone and cabinet: one amplifier for both channels */
	private void amplify(int length) {
		if (this.driveOn.isZero() && this.ampOn.isZero() && this.cabinetOn.isZero() && this.width.get() == 1 && this.width.getPrevious() == 1) {
			return;
		}
		double[] x = this.middle;
		for (int i = 0; i < length; i++) {
			x[i] = (this.left[i] + this.right[i]) / 2;
			this.left[i] -= x[i];	// difference with the middle
		}
		if (!this.driveOn.isZero()) {
			for (int i = 0; i < length; i++) {
				this.a[i] = x[i] / REFERENCE;
			}
			if (this.amplifier != null) {
				this.amplifier.process(this.a, length, this.captureGain.get());
			} else {
				this.drive.process(this.a, length);
			}
			double volume = this.driveLevel.getPrevious() * REFERENCE;
			double change = (this.driveLevel.get() * REFERENCE - volume) / length;
			for (int i = 0; i < length; i++) {
				volume += change;
				this.a[i] *= volume;
			}
			mix(this.driveOn, x, this.a, length);
		}
		if (!this.ampOn.isZero()) {
			System.arraycopy(x, 0, this.a, 0, length);
			for (TGEffectFilter filter : this.toneFilters) {
				filter.process(this.a, length);
			}
			mix(this.ampOn, x, this.a, length);
		}
		double[] y = x;
		if (!this.cabinetOn.isZero()) {
			System.arraycopy(x, 0, this.a, 0, length);
			if (this.cabinetRight != null) {
				y = this.middleRight;
				System.arraycopy(x, 0, y, 0, length);
				System.arraycopy(x, 0, this.b, 0, length);
				this.cabinetRight.process(this.b, length);
				mix(this.cabinetOn, y, this.b, length);
			}
			this.cabinet.process(this.a, length);
			mix(this.cabinetOn, x, this.a, length);
		}
		double width = this.width.get();
		for (int i = 0; i < length; i++) {
			double side = this.left[i] * width;
			this.left[i] = x[i] + side;
			this.right[i] = y[i] - side;
		}
	}

	/** goes from the sound without the block to the one with it */
	private static void mix(TGEffectValue part, double[] samples, double[] effect, int length) {
		double volume = part.getPrevious();
		double change = (part.get() - volume) / length;
		for (int i = 0; i < length; i++) {
			volume += change;
			samples[i] += (effect[i] - samples[i]) * volume;
		}
	}

	private void chorus(int length) {
		if (this.chorusMix.isZero()) {
			// the last sounds are ready when it is switched on
			for (int i = 0; i < length; i++) {
				this.chorusLines[0][this.chorusPosition] = this.left[i];
				this.chorusLines[1][this.chorusPosition] = this.right[i];
				this.chorusPosition = (this.chorusPosition + 1 == this.chorusLines[0].length ? 0 : this.chorusPosition + 1);
			}
			return;
		}
		double mix = this.chorusMix.getPrevious();
		double change = (this.chorusMix.get() - mix) / length;
		double depth = this.chorusDepth.getPrevious() * 0.005 * this.rate;
		double depthChange = (this.chorusDepth.get() * 0.005 * this.rate - depth) / length;
		double center = 0.011 * this.rate;
		double step = 2 * Math.PI * this.chorusRate / this.rate;
		for (int i = 0; i < length; i++) {
			mix += change;
			depth += depthChange;
			this.chorusPhase += step;
			this.left[i] = this.chorus(0, this.left[i], center + depth * Math.sin(this.chorusPhase), mix);
			this.right[i] = this.chorus(1, this.right[i], center + 0.003 * this.rate - depth * Math.sin(this.chorusPhase), mix);	// the other way: wide
			this.chorusPosition = (this.chorusPosition + 1 == this.chorusLines[0].length ? 0 : this.chorusPosition + 1);
		}
		this.chorusPhase = (this.chorusPhase > 2 * Math.PI ? this.chorusPhase - 2 * Math.PI : this.chorusPhase);
	}

	private double chorus(int channel, double x, double delay, double mix) {
		double[] line = this.chorusLines[channel];
		line[this.chorusPosition] = x;
		double position = this.chorusPosition - delay;
		position = (position < 0 ? position + line.length : position);
		int index = (int) position;
		double t = position - index;
		// curve through 4 samples
		double p0 = line[index == 0 ? line.length - 1 : index - 1];
		double p1 = line[index];
		double p2 = line[index + 1 >= line.length ? index + 1 - line.length : index + 1];
		double p3 = line[index + 2 >= line.length ? index + 2 - line.length : index + 2];
		double wet = p1 + 0.5 * t * (p2 - p0 + t * (2 * p0 - 5 * p1 + 4 * p2 - p3 + t * (3 * (p1 - p2) + p3 - p0)));
		return x * (1 - 0.35 * mix) + wet * 0.85 * mix;
	}

	private void tremolo(int length) {
		double depth = this.tremoloDepth.getPrevious();
		double change = (this.tremoloDepth.get() - depth) / length;
		double step = 2 * Math.PI * this.tremoloRate / this.rate;
		for (int i = 0; i < length; i++) {
			depth += change;
			this.tremoloPhase += step;
			double gain = 1 - depth * (0.5 - 0.5 * Math.cos(this.tremoloPhase));
			this.left[i] *= gain;
			this.right[i] *= gain;
		}
		this.tremoloPhase = (this.tremoloPhase > 2 * Math.PI ? this.tremoloPhase - 2 * Math.PI : this.tremoloPhase);
	}

	private boolean finish(int length) {
		double volume = this.level.getPrevious() * this.sound.getPrevious() / this.inputVolume;
		double change = (this.level.get() * this.sound.get() / this.inputVolume - volume) / length;
		double part = this.on.getPrevious();
		double partChange = (this.on.get() - part) / length;
		double loudest = 0;
		for (int i = 0; i < length; i++) {
			volume += change;
			part += partChange;
			double x = limit(this.left[i] * volume);
			double y = limit(this.right[i] * volume);
			loudest = Math.max(loudest, Math.max(Math.abs(x), Math.abs(y)));
			this.left[i] = this.dryLeft[i] + (x - this.dryLeft[i]) * part;
			this.right[i] = this.dryRight[i] + (y - this.dryRight[i]) * part;
		}
		this.quiet = (loudest < SILENCE ? this.quiet + length : 0);
		double wait = 0.3 + (this.delayMix.isZero() ? 0 : this.settings.getDelay(this.tempo));
		if (this.quiet > wait * this.rate) {
			this.reset();
			this.idle = true;
			this.quiet = 0;
		}
		return true;
	}

	/** loud sounds are rounded, they never go over 1 */
	private static double limit(double x) {
		if (x > LIMIT) {
			double over = (x - LIMIT) / (1 - LIMIT);
			return LIMIT + (1 - LIMIT) * over / (1 + over);
		}
		if (x < -LIMIT) {
			return -limit(-x);
		}
		return x;
	}
}
