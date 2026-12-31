package app.tuxguitar.io.musicxml;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;

/** MusicXML files, compressed (.mxl) or not */
public class MusicXMLSongReader implements TGSongReader {

	public static final TGFileFormat FILE_FORMAT = new TGFileFormat("MusicXML", "application/vnd.recordare.musicxml+xml", new String[]{"musicxml", "mxl", "xml"});

	public TGFileFormat getFileFormat() {
		return FILE_FORMAT;
	}

	public void read(TGSongReaderHandle handle) throws TGFileFormatException {
		try {
			handle.setSong(new MusicXMLParser(handle.getFactory(), MusicXMLDocument.read(handle.getInputStream())).parse());
		} catch (Throwable throwable) {
			throw new TGFileFormatException(throwable);
		}
	}
}
