package app.tuxguitar.io.ascii;

import java.io.InputStream;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatDetector;

public class ASCIIFileFormatDetector implements TGFileFormatDetector {

	public TGFileFormat getFileFormat(InputStream inputStream) {
		try {
			return (ASCIITabParser.isTablature(ASCIISongReader.readText(inputStream)) ? ASCIISongReader.FILE_FORMAT : null);
		} catch (Throwable throwable) {
			return null;
		}
	}
}
