package app.tuxguitar.io.ascii;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGFileFormatUtils;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;

public class ASCIISongReader implements TGSongReader {

	public static final TGFileFormat FILE_FORMAT = new TGFileFormat("ASCII", "text/x-tab", new String[]{"tab", "txt"});

	public TGFileFormat getFileFormat() {
		return FILE_FORMAT;
	}

	public void read(TGSongReaderHandle handle) throws TGFileFormatException {
		try {
			handle.setSong(new ASCIITabParser(handle.getFactory(), readText(handle.getInputStream())).parse());
		} catch (Throwable throwable) {
			throw new TGFileFormatException(throwable);
		}
	}

	static String readText(InputStream inputStream) throws Throwable {
		byte[] content = TGFileFormatUtils.getBytes(inputStream);
		String text;
		try {
			text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
		} catch (CharacterCodingException e) {
			text = new String(content, StandardCharsets.ISO_8859_1);
		}
		return (text.startsWith("\ufeff") ? text.substring(1) : text);
	}
}
