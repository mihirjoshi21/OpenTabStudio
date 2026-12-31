package app.tuxguitar.io.gpx.v7;

import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.gpx.GPXPlugin;
import app.tuxguitar.io.plugin.TGSongWriterPlugin;
import app.tuxguitar.util.TGContext;

public class GPXOutputStreamPlugin extends TGSongWriterPlugin {

	protected TGSongWriter createOutputStream(TGContext context) {
		return new GPXOutputStream();
	}

	public String getModuleId() {
		return GPXPlugin.MODULE_ID;
	}
}
