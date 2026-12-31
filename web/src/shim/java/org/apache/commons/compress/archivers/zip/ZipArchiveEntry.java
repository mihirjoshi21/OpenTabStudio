package org.apache.commons.compress.archivers.zip;

import org.apache.commons.compress.archivers.ArchiveEntry;

public class ZipArchiveEntry implements ArchiveEntry {

	private final String name;

	public ZipArchiveEntry(String name) {
		this.name = name;
	}

	public String getName() {
		return this.name;
	}
}
