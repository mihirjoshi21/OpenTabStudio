package app.tuxguitar.io.notation;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.io.base.TGFileFormatManager;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.musicxml.MusicXMLSongWriterPlugin;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.plugin.TGPlugin;

public class NotationWriterPlugin implements TGPlugin {

	private final List<TGSongWriter> writers = new ArrayList<TGSongWriter>();

	public String getModuleId() {
		return MusicXMLSongWriterPlugin.MODULE_ID;
	}

	public void connect(TGContext context) {
		if (this.writers.isEmpty()) {
			for (NotationFormat format : NotationFormats.FORMATS) {
				if (format.canWrite()) {
					TGSongWriter writer = new NotationFormats.Writer(format);
					TGFileFormatManager.getInstance(context).addWriter(writer);
					this.writers.add(writer);
				}
			}
		}
	}

	public void disconnect(TGContext context) {
		this.writers.forEach(TGFileFormatManager.getInstance(context)::removeWriter);
		this.writers.clear();
	}
}
