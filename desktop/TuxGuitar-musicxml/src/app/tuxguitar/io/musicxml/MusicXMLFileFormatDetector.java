package app.tuxguitar.io.musicxml;

import java.io.InputStream;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatDetector;

public class MusicXMLFileFormatDetector implements TGFileFormatDetector {

	public TGFileFormat getFileFormat(InputStream inputStream) {
		try {
			String root = MusicXMLDocument.read(inputStream).getDocumentElement().getNodeName();
			return (MusicXMLDocument.PARTWISE.equals(root) || MusicXMLDocument.TIMEWISE.equals(root) ? MusicXMLSongReader.FILE_FORMAT : null);
		} catch (Throwable throwable) {
			return null;
		}
	}
}
