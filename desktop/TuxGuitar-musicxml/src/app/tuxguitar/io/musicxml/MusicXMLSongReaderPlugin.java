package app.tuxguitar.io.musicxml;

import app.tuxguitar.io.base.TGFileFormatDetector;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.plugin.TGSongReaderPlugin;
import app.tuxguitar.util.TGContext;

public class MusicXMLSongReaderPlugin extends TGSongReaderPlugin {

	public MusicXMLSongReaderPlugin() {
		super(false);
	}

	public String getModuleId() {
		return MusicXMLSongWriterPlugin.MODULE_ID;
	}

	protected TGSongReader createInputStream(TGContext context) {
		return new MusicXMLSongReader();
	}

	protected TGFileFormatDetector createFileFormatDetector(TGContext context) {
		return new MusicXMLFileFormatDetector();
	}
}
