package app.tuxguitar.io.ascii;

import app.tuxguitar.io.base.TGFileFormatDetector;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.plugin.TGSongReaderPlugin;
import app.tuxguitar.util.TGContext;

public class ASCIISongReaderPlugin extends TGSongReaderPlugin {

	public ASCIISongReaderPlugin() {
		super(false);
	}

	public String getModuleId() {
		return ASCIISongWriterPlugin.MODULE_ID;
	}

	protected TGSongReader createInputStream(TGContext context) {
		return new ASCIISongReader();
	}

	protected TGFileFormatDetector createFileFormatDetector(TGContext context) {
		return new ASCIIFileFormatDetector();
	}
}
