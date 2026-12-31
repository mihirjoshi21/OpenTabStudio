package org.xml.sax;

import java.io.Reader;

public class InputSource {

	private final Reader reader;

	public InputSource(Reader reader) {
		this.reader = reader;
	}

	public Reader getCharacterStream() {
		return this.reader;
	}
}
