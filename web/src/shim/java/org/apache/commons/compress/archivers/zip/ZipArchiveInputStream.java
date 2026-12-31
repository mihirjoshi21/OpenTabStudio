package org.apache.commons.compress.archivers.zip;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.utils.IOUtils;

/** reads the list of files at the end of the archive: local headers of Guitar Pro files do not contain sizes */
public class ZipArchiveInputStream extends InputStream {

	private final byte[] data;
	private int position;
	private int remaining;
	private InputStream content = new ByteArrayInputStream(new byte[0]);

	public ZipArchiveInputStream(InputStream stream) throws IOException {
		this.data = IOUtils.toByteArray(stream);
		int end = this.data.length - 22;
		while (end >= 0 && this.number(end, 4) != 0x06054b50) {
			end --;
		}
		if (end < 0) {
			throw new IOException("not a zip file");
		}
		this.remaining = this.number(end + 10, 2);
		this.position = this.number(end + 16, 4);
	}

	private int number(int offset, int length) throws IOException {
		if (offset < 0 || offset + length > this.data.length) {
			throw new IOException("invalid zip file");
		}
		int value = 0;
		for (int i = length - 1; i >= 0; i --) {
			value = (value << 8) | (this.data[offset + i] & 0xff);
		}
		return value;
	}

	public ArchiveEntry getNextEntry() throws IOException {
		if (this.remaining -- <= 0) {
			return null;
		}
		int header = this.position;
		if (this.number(header, 4) != 0x02014b50) {
			throw new IOException("invalid zip file");
		}
		int method = this.number(header + 10, 2);
		int compressed = this.number(header + 20, 4);
		int size = this.number(header + 24, 4);
		int nameLength = this.number(header + 28, 2);
		int local = this.number(header + 42, 4);
		this.position = header + 46 + nameLength + this.number(header + 30, 2) + this.number(header + 32, 2);
		int start = local + 30 + this.number(local + 26, 2) + this.number(local + 28, 2);
		if (compressed < 0 || size < 0 || start < 0 || start + compressed > this.data.length || this.position > this.data.length) {
			throw new IOException("invalid zip file");
		}
		final String name = new String(this.data, header + 46, nameLength, "UTF-8");
		if (method == 0) {
			this.content = new ByteArrayInputStream(this.data, start, compressed);
		} else if (method == 8) {
			this.content = new ByteArrayInputStream(this.inflate(start, compressed, size));
		} else {
			throw new IOException("unsupported compression");
		}
		return new ArchiveEntry() {
			public String getName() {
				return name;
			}
		};
	}

	private byte[] inflate(int start, int compressed, int size) throws IOException {
		// a wrong size in the file cannot reserve all the memory
		if (size > 1100L * compressed + 1024) {
			throw new IOException("invalid zip file");
		}
		byte[] result = new byte[size];
		Inflater inflater = new Inflater(true);
		try {
			inflater.setInput(this.data, start, compressed);
			int length = 0;
			while (length < size) {
				int count = inflater.inflate(result, length, size - length);
				if (count <= 0) {
					throw new IOException("invalid zip file");
				}
				length += count;
			}
			return result;
		} catch (DataFormatException e) {
			throw new IOException("invalid zip file");
		} finally {
			inflater.end();
		}
	}

	public int read() throws IOException {
		return this.content.read();
	}

	public int read(byte[] bytes, int offset, int length) throws IOException {
		return this.content.read(bytes, offset, length);
	}
}
