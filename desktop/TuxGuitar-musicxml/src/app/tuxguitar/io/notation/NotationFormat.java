package app.tuxguitar.io.notation;

import java.nio.charset.StandardCharsets;

import app.tuxguitar.io.base.TGFileFormat;

/** One file format */
public abstract class NotationFormat {

	private final TGFileFormat fileFormat;

	protected NotationFormat(String name, String mimeType, String... extensions) {
		this.fileFormat = new TGFileFormat(name, mimeType, extensions);
	}

	public TGFileFormat getFileFormat() {
		return this.fileFormat;
	}

	/** only needed if extension of file is not enough */
	public boolean isDetected(byte[] content) {
		return false;
	}

	public boolean canRead() {
		return true;
	}

	public boolean canWrite() {
		return true;
	}

	public abstract Score read(byte[] content) throws Exception;

	public abstract byte[] write(Score score) throws Exception;

	protected static String toText(byte[] content) {
		String text = new String(content, StandardCharsets.UTF_8);
		if (text.indexOf('\uFFFD') >= 0) {
			text = new String(content, StandardCharsets.ISO_8859_1);
		}
		return text.replaceFirst("^\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
	}

	protected static byte[] toBytes(CharSequence text) {
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** text on a single line */
	protected static String line(String text) {
		return (text == null ? "" : text.replaceAll("\\s+", " ").trim());
	}
}
