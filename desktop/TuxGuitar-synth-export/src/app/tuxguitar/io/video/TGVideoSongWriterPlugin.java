package app.tuxguitar.io.video;

import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.plugin.TGSongWriterPlugin;
import app.tuxguitar.io.synth.TGSynthSongWriterPlugin;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.plugin.TGPluginException;

public class TGVideoSongWriterPlugin extends TGSongWriterPlugin {

	protected TGSongWriter createOutputStream(TGContext context) throws TGPluginException {
		return new TGVideoSongWriter(context);
	}

	public String getModuleId() {
		return TGSynthSongWriterPlugin.MODULE_ID;
	}
}
