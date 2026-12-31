package org.apache.commons.compress.archivers;

import java.io.OutputStream;

public class ArchiveStreamFactory {

	public static final String ZIP = "zip";

	public <E extends ArchiveEntry> ArchiveOutputStream<E> createArchiveOutputStream(String name, OutputStream stream) throws ArchiveException {
		if (!ZIP.equals(name)) {
			throw new ArchiveException("only zip files are supported");
		}
		return new ArchiveOutputStream<E>(stream);
	}
}
