package app.tuxguitar.player.effects;

/** reverb of an old amplifier: 2 springs, in which high frequencies need more time than low ones. Only makes the part which is added to the sound */
class TGEffectSpring {

	private static final double[] DELAYS = { 0.0413, 0.0497 };
	private static final int STAGES = 48;
	private static final double TURN = 0.62;	// how much later high frequencies arrive
	private static final double SMALL = 1e-15;

	private final double rate;
	private final double[][] lines = new double[2][];
	private final int[] positions = new int[2];
	private final double[][] memory;	// of all stages
	private final int stretch;
	private int place;
	private final double[] feedback = new double[2];
	private final TGEffectFilter[] filters;
	private final TGEffectFilter lowCut;
	private final TGEffectValue size = new TGEffectValue(TGEffectChain.SPEED);

	TGEffectSpring(double rate) {
		this.rate = rate;
		this.stretch = Math.max(1, (int) Math.round(rate / 11025));
		this.memory = new double[2][STAGES * this.stretch];
		for (int i = 0; i < 2; i++) {
			this.lines[i] = new double[(int) Math.round(DELAYS[i] * rate)];
		}
		this.filters = new TGEffectFilter[] { new TGEffectFilter(rate).lowPass(4300, 0.9), new TGEffectFilter(rate).lowPass(4300, 0.9) };
		this.lowCut = new TGEffectFilter(rate).highPass(260, 0.7);
	}

	void setSize(double size) {
		this.size.setTarget(size);
	}

	void jump() {
		this.size.jump();
		this.updateSize();
	}

	private void updateSize() {
		double time = TGEffectReverb.getTime(this.size.get());
		for (int i = 0; i < 2; i++) {
			double longest = DELAYS[i] + STAGES * this.stretch * (1 + TURN) / (1 - TURN) / this.rate;
			this.feedback[i] = -Math.pow(10, -3 * longest / time);
		}
	}

	void reset() {
		for (int i = 0; i < 2; i++) {
			java.util.Arrays.fill(this.lines[i], 0);
			java.util.Arrays.fill(this.memory[i], 0);
			this.filters[i].reset();
		}
		this.lowCut.reset();
	}

	/** @param in is changed */
	void process(double[] in, int length, double[] left, double[] right) {
		if (this.size.step()) {
			this.updateSize();
		}
		this.lowCut.process(in, length);
		int start = this.place;
		for (int c = 0; c < 2; c++) {
			double[] line = this.lines[c];
			double[] z = this.memory[c];
			double[] out = (c == 0 ? left : right);
			int position = this.positions[c];
			double back = this.feedback[c];
			int place = start;
			for (int i = 0; i < length; i++) {
				double y = line[position];
				for (int s = place; s < z.length; s += this.stretch) {
					double x = y;
					y = z[s] - TURN * x;
					double stored = x + TURN * y;
					z[s] = (stored < SMALL && stored > -SMALL ? 0 : stored);
				}
				out[i] = y;
				double value = in[i] + back * y;
				line[position] = (value < SMALL && value > -SMALL ? 0 : value);
				position = (position + 1 == line.length ? 0 : position + 1);
				place = (place + 1 == this.stretch ? 0 : place + 1);
			}
			this.positions[c] = position;
			this.place = place;
			this.filters[c].process(out, length);
		}
	}
}
