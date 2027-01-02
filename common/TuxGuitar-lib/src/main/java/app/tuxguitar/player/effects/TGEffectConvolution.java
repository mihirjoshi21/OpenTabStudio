package app.tuxguitar.player.effects;

/** filter made from a recorded sound (impulse response), without delay: its first part is calculated directly, other ones with a Fourier transform */
class TGEffectConvolution {

	private static final int BLOCK = 128;
	private static final int SIZE = 2 * BLOCK;

	private final double[] first = new double[BLOCK];
	private final double[] last = new double[2 * BLOCK];	// last samples, each one is written twice
	private final double[] block = new double[BLOCK];
	private final double[] ready = new double[BLOCK];	// result of other parts for the block which is played
	private final double[] overlap = new double[BLOCK];
	private final double[][] partsRe;
	private final double[][] partsIm;
	private final double[][] blocksRe;
	private final double[][] blocksIm;
	private final double[] re = new double[SIZE];
	private final double[] im = new double[SIZE];
	private final double[] cos = new double[BLOCK];
	private final double[] sin = new double[BLOCK];
	private int position;
	private int blockIndex;

	TGEffectConvolution(double[] response) {
		for (int i = 0; i < BLOCK; i++) {
			this.cos[i] = Math.cos(2 * Math.PI * i / SIZE);
			this.sin[i] = -Math.sin(2 * Math.PI * i / SIZE);
		}
		System.arraycopy(response, 0, this.first, 0, Math.min(BLOCK, response.length));
		int parts = Math.max(0, (response.length - 1) / BLOCK);
		this.partsRe = new double[parts][BLOCK + 1];
		this.partsIm = new double[parts][BLOCK + 1];
		this.blocksRe = new double[parts][BLOCK + 1];
		this.blocksIm = new double[parts][BLOCK + 1];
		for (int p = 0; p < parts; p++) {
			int start = (p + 1) * BLOCK;
			for (int i = 0; i < SIZE; i++) {
				this.re[i] = (i < BLOCK && start + i < response.length ? response[start + i] : 0);
				this.im[i] = 0;
			}
			this.transform();
			System.arraycopy(this.re, 0, this.partsRe[p], 0, BLOCK + 1);
			System.arraycopy(this.im, 0, this.partsIm[p], 0, BLOCK + 1);
		}
	}

	void reset() {
		for (int i = 0; i < BLOCK; i++) {
			this.last[i] = 0;
			this.last[i + BLOCK] = 0;
			this.ready[i] = 0;
			this.overlap[i] = 0;
		}
		for (int p = 0; p < this.blocksRe.length; p++) {
			for (int i = 0; i <= BLOCK; i++) {
				this.blocksRe[p][i] = 0;
				this.blocksIm[p][i] = 0;
			}
		}
		this.position = 0;
	}

	void process(double[] samples, int length) {
		for (int i = 0; i < length; i++) {
			double x = samples[i];
			int newest = BLOCK - 1 - this.position;
			this.last[newest] = x;
			this.last[newest + BLOCK] = x;
			this.block[this.position] = x;
			double sum = this.ready[this.position];
			for (int j = 0; j < BLOCK; j++) {
				sum += this.first[j] * this.last[newest + j];
			}
			samples[i] = sum;
			this.position++;
			if (this.position == BLOCK) {
				this.position = 0;
				this.prepareNextBlock();
			}
		}
	}

	private void prepareNextBlock() {
		int parts = this.partsRe.length;
		if (parts == 0) {
			return;
		}
		for (int i = 0; i < BLOCK; i++) {
			this.re[i] = this.block[i];
			this.re[i + BLOCK] = 0;
			this.im[i] = 0;
			this.im[i + BLOCK] = 0;
		}
		this.transform();
		this.blockIndex = (this.blockIndex + parts - 1) % parts;
		System.arraycopy(this.re, 0, this.blocksRe[this.blockIndex], 0, BLOCK + 1);
		System.arraycopy(this.im, 0, this.blocksIm[this.blockIndex], 0, BLOCK + 1);
		for (int i = 0; i <= BLOCK; i++) {
			this.re[i] = 0;
			this.im[i] = 0;
		}
		for (int p = 0; p < parts; p++) {
			int index = (this.blockIndex + p) % parts;
			double[] aRe = this.partsRe[p];
			double[] aIm = this.partsIm[p];
			double[] bRe = this.blocksRe[index];
			double[] bIm = this.blocksIm[index];
			for (int i = 0; i <= BLOCK; i++) {
				this.re[i] += aRe[i] * bRe[i] - aIm[i] * bIm[i];
				this.im[i] += aRe[i] * bIm[i] + aIm[i] * bRe[i];
			}
		}
		// the transform backwards is the same one, with the other direction of the imaginary part. The result is real
		for (int i = 1; i < BLOCK; i++) {
			this.re[SIZE - i] = this.re[i];
			this.im[SIZE - i] = this.im[i];
			this.im[i] = -this.im[i];
		}
		this.im[0] = 0;
		this.im[BLOCK] = 0;
		this.transform();
		for (int i = 0; i < BLOCK; i++) {
			this.ready[i] = this.re[i] / SIZE + this.overlap[i];
			this.overlap[i] = this.re[i + BLOCK] / SIZE;
		}
	}

	private void transform() {
		double[] re = this.re;
		double[] im = this.im;
		for (int i = 1, j = 0; i < SIZE; i++) {
			int bit = SIZE >> 1;
			while ((j & bit) != 0) {
				j ^= bit;
				bit >>= 1;
			}
			j |= bit;
			if (i < j) {
				double value = re[i];
				re[i] = re[j];
				re[j] = value;
				value = im[i];
				im[i] = im[j];
				im[j] = value;
			}
		}
		for (int half = 1; half < SIZE; half *= 2) {
			int step = BLOCK / half;
			for (int start = 0; start < SIZE; start += 2 * half) {
				for (int k = 0; k < half; k++) {
					int a = start + k;
					int b = a + half;
					double wRe = this.cos[k * step];
					double wIm = this.sin[k * step];
					double bRe = re[b] * wRe - im[b] * wIm;
					double bIm = re[b] * wIm + im[b] * wRe;
					re[b] = re[a] - bRe;
					im[b] = im[a] - bIm;
					re[a] += bRe;
					im[a] += bIm;
				}
			}
		}
	}
}
