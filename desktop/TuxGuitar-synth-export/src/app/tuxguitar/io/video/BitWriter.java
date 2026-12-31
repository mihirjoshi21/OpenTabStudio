package app.tuxguitar.io.video;

import java.util.Arrays;

/** Writes values which are not aligned on bytes */
class BitWriter {

	private byte[] buffer = new byte[4096];
	private int size;		// complete bytes
	private int current;
	private int count;		// bits of the current byte

	void write(int value, int bits) {
		for (int i = bits - 1; i >= 0; i--) {
			this.current = (this.current << 1) | ((value >>> i) & 1);
			if (++this.count == 8) {
				this.writeByte(this.current);
				this.current = 0;
				this.count = 0;
			}
		}
	}

	private void writeByte(int value) {
		if (this.size == this.buffer.length) {
			this.buffer = Arrays.copyOf(this.buffer, 2 * this.size);
		}
		this.buffer[this.size ++] = (byte) value;
	}

	/** only if it is aligned */
	void write(byte[] bytes, int offset, int length) {
		while (this.size + length > this.buffer.length) {
			this.buffer = Arrays.copyOf(this.buffer, 2 * this.buffer.length);
		}
		System.arraycopy(bytes, offset, this.buffer, this.size, length);
		this.size += length;
	}

	/** Exp-Golomb code */
	void writeUnsigned(int value) {
		int length = 32 - Integer.numberOfLeadingZeros(value + 1);
		this.write(0, length - 1);
		this.write(value + 1, length);
	}

	void writeSigned(int value) {
		this.writeUnsigned(value > 0 ? 2 * value - 1 : -2 * value);
	}

	void align() {
		while (this.count != 0) {
			this.write(0, 1);
		}
	}

	int getBits() {
		return 8 * this.size + this.count;
	}

	byte[] toBytes() {
		this.align();
		return Arrays.copyOf(this.buffer, this.size);
	}
}
