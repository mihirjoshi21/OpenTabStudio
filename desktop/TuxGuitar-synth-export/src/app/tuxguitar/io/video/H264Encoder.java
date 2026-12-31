package app.tuxguitar.io.video;

import java.util.Arrays;

/**
 * Minimal H.264 encoder (constrained baseline profile), made for scores: pictures are not modified, and most of the
 * blocks of a picture are the same as in the previous one. Each block of 16x16 pixels is either
 * - skipped: same as in the previous picture
 * - predicted from its neighbours: background, lines of the staff
 * - written without compression
 */
class H264Encoder {

	private static final int INTRA_PCM = 25;
	private static final int VERTICAL = 0;
	private static final int HORIZONTAL = 1;
	private static final int AVERAGE = 2;
	// the same modes have other numbers for colors
	private static final int[] CHROMA_MODES = {2, 1, 0};

	private final int width;
	private final int height;
	private final int columns;
	private final int rows;
	private byte[][] planes;		// Y, Cb, Cr
	private byte[][] previous;
	private int frameNumber;
	private int keyFrameId;

	H264Encoder(int width, int height) {
		if (width % 2 != 0 || height % 2 != 0 || width <= 0 || height <= 0) {
			throw new IllegalArgumentException("invalid size: " + width + "x" + height);
		}
		this.width = width;
		this.height = height;
		this.columns = (width + 15) / 16;
		this.rows = (height + 15) / 16;
		this.planes = this.createPlanes();
		this.previous = this.createPlanes();
	}

	private byte[][] createPlanes() {
		int size = this.columns * this.rows * 256;
		return new byte[][] {new byte[size], new byte[size / 4], new byte[size / 4]};
	}

	int getWidth() {
		return this.width;
	}

	int getHeight() {
		return this.height;
	}

	/** high enough for blocks without compression */
	int getLevel() {
		return (this.columns * this.rows <= 8192 ? 42 : 52);
	}

	byte[] getSequenceParameters() {
		BitWriter bits = new BitWriter();
		bits.write(66, 8);					// baseline
		bits.write(0xC0, 8);				// constrained
		bits.write(this.getLevel(), 8);
		bits.writeUnsigned(0);
		bits.writeUnsigned(4);				// 8 bits for frame numbers
		bits.writeUnsigned(2);				// pictures are displayed in the order of the file
		bits.writeUnsigned(1);				// 1 reference
		bits.write(0, 1);
		bits.writeUnsigned(this.columns - 1);
		bits.writeUnsigned(this.rows - 1);
		bits.write(1, 1);					// not interlaced
		bits.write(1, 1);
		boolean cropped = (this.width != 16 * this.columns || this.height != 16 * this.rows);
		bits.write(cropped ? 1 : 0, 1);
		if (cropped) {
			bits.writeUnsigned(0);
			bits.writeUnsigned((16 * this.columns - this.width) / 2);
			bits.writeUnsigned(0);
			bits.writeUnsigned((16 * this.rows - this.height) / 2);
		}
		bits.write(1, 1);					// colors: BT.709
		bits.write(0, 1);
		bits.write(0, 1);
		bits.write(1, 1);
		bits.write(5, 3);
		bits.write(0, 1);
		bits.write(1, 1);
		bits.write(1, 8);
		bits.write(1, 8);
		bits.write(1, 8);
		bits.write(0, 1);
		bits.write(0, 1);					// timing is in the MP4 file
		bits.write(0, 1);
		bits.write(0, 1);
		bits.write(0, 1);
		bits.write(1, 1);					// no picture has to be reordered
		bits.write(1, 1);
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.writeUnsigned(1);
		return toUnit(0x67, bits);
	}

	byte[] getPictureParameters() {
		BitWriter bits = new BitWriter();
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.write(0, 1);
		bits.write(0, 1);
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.writeUnsigned(0);
		bits.write(0, 1);
		bits.write(0, 2);
		bits.writeSigned(0);
		bits.writeSigned(0);
		bits.writeSigned(0);
		bits.write(1, 1);					// deblocking filter can be disabled
		bits.write(0, 1);
		bits.write(0, 1);
		return toUnit(0x68, bits);
	}

	/** end of data, and bytes which can not be confused with a start code */
	private static byte[] toUnit(int header, BitWriter bits) {
		bits.write(1, 1);
		byte[] content = bits.toBytes();
		byte[] unit = new byte[1 + content.length + content.length / 2 + 1];
		int size = 0;
		unit[size ++] = (byte) header;
		int zeros = 0;
		for (byte value : content) {
			if (zeros >= 2 && (value & 0xFF) <= 3) {
				unit[size ++] = 3;
				zeros = 0;
			}
			unit[size ++] = value;
			zeros = (value == 0 ? zeros + 1 : 0);
		}
		return Arrays.copyOf(unit, size);
	}

	/** @param pixels RGB. null: same picture as before */
	byte[] encode(int[] pixels, boolean keyFrame) {
		byte[][] last = this.previous;
		this.previous = this.planes;
		this.planes = last;
		if (pixels == null) {
			for (int p = 0; p < 3; p++) {
				System.arraycopy(this.previous[p], 0, this.planes[p], 0, this.planes[p].length);
			}
		} else {
			this.convert(pixels);
		}
		BitWriter bits = new BitWriter();
		this.frameNumber = (keyFrame ? 0 : (this.frameNumber + 1) & 0xFF);
		bits.writeUnsigned(0);
		bits.writeUnsigned(keyFrame ? 7 : 5);
		bits.writeUnsigned(0);
		bits.write(this.frameNumber, 8);
		if (keyFrame) {
			bits.writeUnsigned(this.keyFrameId);
			this.keyFrameId = (this.keyFrameId + 1) & 0xFF;
			bits.write(0, 2);
		} else {
			bits.write(0, 3);
		}
		bits.writeSigned(0);
		bits.writeUnsigned(1);				// no deblocking filter

		int skipped = 0;
		boolean[] raw = new boolean[this.columns * this.rows];
		for (int row = 0; row < this.rows; row++) {
			for (int column = 0; column < this.columns; column++) {
				if (!keyFrame) {
					if (pixels == null || this.isUnchanged(column, row)) {
						skipped ++;
						continue;
					}
					bits.writeUnsigned(skipped);
					skipped = 0;
				}
				raw[row * this.columns + column] = this.writeBlock(bits, column, row, keyFrame ? 0 : 5, raw);
			}
		}
		if (skipped > 0) {
			bits.writeUnsigned(skipped);
		}
		return toUnit(keyFrame ? 0x65 : 0x61, bits);
	}

	private void convert(int[] pixels) {
		int stride = 16 * this.columns;
		byte[] luma = this.planes[0];
		for (int y = 0; y < 16 * this.rows; y++) {
			int source = Math.min(y, this.height - 1) * this.width;
			for (int x = 0; x < stride; x++) {
				int rgb = pixels[source + Math.min(x, this.width - 1)];
				luma[y * stride + x] = (byte) (16 + ((11966 * ((rgb >> 16) & 0xFF) + 40254 * ((rgb >> 8) & 0xFF) + 4064 * (rgb & 0xFF) + 32768) >> 16));
			}
		}
		for (int y = 0; y < 8 * this.rows; y++) {
			int first = Math.min(2 * y, this.height - 2) * this.width;
			for (int x = 0; x < stride / 2; x++) {
				int a = first + Math.min(2 * x, this.width - 2);
				int red = 0;
				int green = 0;
				int blue = 0;
				for (int index : new int[] {a, a + 1, a + this.width, a + this.width + 1}) {
					red += (pixels[index] >> 16) & 0xFF;
					green += (pixels[index] >> 8) & 0xFF;
					blue += pixels[index] & 0xFF;
				}
				this.planes[1][y * stride / 2 + x] = (byte) (128 + ((-6596 * red - 22189 * green + 28784 * blue + 131072) >> 18));
				this.planes[2][y * stride / 2 + x] = (byte) (128 + ((28784 * red - 26145 * green - 2639 * blue + 131072) >> 18));
			}
		}
	}

	private boolean isUnchanged(int column, int row) {
		for (int p = 0; p < 3; p++) {
			int size = (p == 0 ? 16 : 8);
			int stride = size * this.columns;
			for (int y = 0; y < size; y++) {
				int start = (row * size + y) * stride + column * size;
				if (!Arrays.equals(this.planes[p], start, start + size, this.previous[p], start, start + size)) {
					return false;
				}
			}
		}
		return true;
	}

	/** @return true if the block is written without compression */
	private boolean writeBlock(BitWriter bits, int column, int row, int typeOffset, boolean[] raw) {
		int mode = -1;
		if (row > 0 && this.isPredicted(column, row, VERTICAL)) {
			mode = VERTICAL;
		} else if (column > 0 && this.isPredicted(column, row, HORIZONTAL)) {
			mode = HORIZONTAL;
		} else if (row + column > 0 && this.isPredicted(column, row, AVERAGE)) {
			mode = AVERAGE;
		}
		if (mode >= 0) {
			bits.writeUnsigned(typeOffset + 1 + mode);
			bits.writeUnsigned(CHROMA_MODES[mode]);
			bits.writeSigned(0);
			// there is nothing to add to the prediction. The code depends on the neighbours
			int left = (column > 0 && raw[row * this.columns + column - 1] ? 16 : 0);
			int top = (row > 0 && raw[(row - 1) * this.columns + column] ? 16 : 0);
			int coefficients = (column > 0 && row > 0 ? (left + top + 1) / 2 : left + top);
			if (coefficients >= 8) {
				bits.write(3, 6);
			} else {
				bits.write(1, 1);
			}
			return false;
		}
		bits.writeUnsigned(typeOffset + INTRA_PCM);
		bits.align();
		for (int p = 0; p < 3; p++) {
			int size = (p == 0 ? 16 : 8);
			for (int y = 0; y < size; y++) {
				bits.write(this.planes[p], (row * size + y) * size * this.columns + column * size, size);
			}
		}
		return true;
	}

	private boolean isPredicted(int column, int row, int mode) {
		for (int p = 0; p < 3; p++) {
			byte[] plane = this.planes[p];
			int size = (p == 0 ? 16 : 8);
			int stride = size * this.columns;
			int start = row * size * stride + column * size;
			for (int i = 0; i < size; i++) {
				if (mode == AVERAGE) {
					// only if there is only one color
					if ((row > 0 && plane[start - stride + i] != plane[start]) || (column > 0 && plane[start + i * stride - 1] != plane[start])) {
						return false;
					}
				}
				for (int j = 0; j < size; j++) {
					byte expected = (mode == VERTICAL ? plane[start - stride + j] : mode == HORIZONTAL ? plane[start + i * stride - 1] : plane[start]);
					if (plane[start + i * stride + j] != expected) {
						return false;
					}
				}
			}
		}
		return true;
	}
}
