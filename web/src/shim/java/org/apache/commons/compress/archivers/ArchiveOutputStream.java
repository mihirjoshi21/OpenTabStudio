package org.apache.commons.compress.archivers;

import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** writes zip files */
public class ArchiveOutputStream<E extends ArchiveEntry> extends OutputStream {

	private final ZipOutputStream stream;

	ArchiveOutputStream(OutputStream stream) {
		this.stream = new ZipOutputStream(stream);
	}

	public void putArchiveEntry(E entry) throws IOException {
		this.stream.putNextEntry(new ZipEntry(entry.getName()));
	}

	public void closeArchiveEntry() throws IOException {
		this.stream.closeEntry();
	}

	public void write(int value) throws IOException {
		this.stream.write(value);
	}

	public void write(byte[] bytes, int offset, int length) throws IOException {
		this.stream.write(bytes, offset, length);
	}

	public void close() throws IOException {
		this.stream.close();
	}
}
