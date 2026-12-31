package app.tuxguitar.io.notation;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.io.base.TGFileFormatDetector;
import app.tuxguitar.io.base.TGFileFormatManager;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.musicxml.MusicXMLSongWriterPlugin;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.plugin.TGPlugin;

public class NotationReaderPlugin implements TGPlugin {

	private final List<TGSongReader> readers = new ArrayList<TGSongReader>();
	private TGFileFormatDetector detector;

	public String getModuleId() {
		return MusicXMLSongWriterPlugin.MODULE_ID;
	}

	public void connect(TGContext context) {
		if (this.readers.isEmpty()) {
			TGFileFormatManager manager = TGFileFormatManager.getInstance(context);
			for (NotationFormat format : NotationFormats.FORMATS) {
				if (format.canRead()) {
					TGSongReader reader = new NotationFormats.Reader(format);
					manager.addReader(reader);
					this.readers.add(reader);
				}
			}
			this.detector = new NotationFormats.Detector();
			manager.addFileFormatDetector(this.detector);
		}
	}

	public void disconnect(TGContext context) {
		if (!this.readers.isEmpty()) {
			TGFileFormatManager manager = TGFileFormatManager.getInstance(context);
			this.readers.forEach(manager::removeReader);
			this.readers.clear();
			manager.removeFileFormatDetector(this.detector);
		}
	}
}
