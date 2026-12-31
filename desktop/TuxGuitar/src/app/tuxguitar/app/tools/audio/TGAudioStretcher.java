package app.tuxguitar.app.tools.audio;

/**
 * Reads an audio file at any speed, without changing its pitch: short parts of the file are mixed, each one is chosen near the expected position
 * so that it looks like the end of the previous part. At normal speed, samples are not modified.
 */
public class TGAudioStretcher {

	private static final double HOP = 0.020;			// seconds
	private static final double SEARCH = 0.010;
	private static final double TOLERANCE = 0.015;		// smaller differences with the expected position are ignored
	private static final double SEEK = 0.200;			// larger differences are not corrected progressively
	private static final double CORRECTION = 0.1;
	private static final int SEARCH_STEP = 4;

	private final TGAudioData data;
	private final int hop;
	private final float[] fadeIn;
	private long current;			// first frame of the last part
	private double position;		// expected frame of next part
	private boolean started;

	public TGAudioStretcher(TGAudioData data) {
		this.data = data;
		this.hop = (int) Math.round(HOP * data.getFrameRate());
		this.fadeIn = new float[this.hop];
		for (int i = 0; i < this.hop; i++) {
			this.fadeIn[i] = (float) (0.5 - 0.5 * Math.cos(Math.PI * (i + 0.5) / this.hop));
		}
	}

	/** number of frames written by each call to read */
	public int getHop() {
		return this.hop;
	}

	/** first frame that the next call to read is expected to play */
	public double getPosition() {
		return this.position;
	}

	/**
	 * @param target frame of the file which should be heard
	 * @param speed 1 is the normal speed
	 * @param out getHop() frames
	 */
	public void read(double target, double speed, short[] out) {
		long previous = this.current + this.hop;
		double difference = target - this.position;
		if (!this.started || Math.abs(difference) > SEEK * this.data.getFrameRate()) {
			this.position = target;
			if (!this.started) {
				previous = Math.round(target);
			}
			this.current = Math.round(target);
			this.started = true;
		} else {
			if (Math.abs(difference) > TOLERANCE * this.data.getFrameRate()) {
				this.position += difference * CORRECTION;
			}
			boolean natural = (speed == 1 && Math.abs(this.position - previous) <= TOLERANCE * this.data.getFrameRate());
			this.current = (natural ? previous : this.findBest(previous, Math.round(this.position)));
		}
		int channels = this.data.getChannels();
		for (int i = 0; i < this.hop; i++) {
			for (int c = 0; c < channels; c++) {
				short end = this.data.getSample(previous + i, c);
				short start = this.data.getSample(this.current + i, c);
				out[i * channels + c] = (short) Math.round(end + (start - end) * this.fadeIn[i]);
			}
		}
		this.position += this.hop * speed;
	}

	/** position near the expected one, where the file looks like it does at the reference */
	private long findBest(long reference, long expected) {
		int range = (int) (SEARCH * this.data.getFrameRate());
		long best = expected;
		double bestScore = 0;
		for (int offset = -range; offset <= range; offset++) {
			double product = 0;
			double energy = 1;
			for (int i = 0; i < this.hop; i += SEARCH_STEP) {
				double a = this.data.getSample(reference + i, 0);
				double b = this.data.getSample(expected + offset + i, 0);
				product += a * b;
				energy += b * b;
			}
			double score = product / Math.sqrt(energy);
			if (score > bestScore) {
				bestScore = score;
				best = expected + offset;
			}
		}
		return best;
	}
}
