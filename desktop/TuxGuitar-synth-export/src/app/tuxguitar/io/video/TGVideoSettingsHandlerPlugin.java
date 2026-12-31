package app.tuxguitar.io.video;

import app.tuxguitar.app.io.persistence.TGPersistenceSettingsHandler;
import app.tuxguitar.app.io.persistence.TGPersistenceSettingsHandlerPlugin;
import app.tuxguitar.io.synth.TGSynthSongWriterPlugin;
import app.tuxguitar.util.TGContext;

public class TGVideoSettingsHandlerPlugin extends TGPersistenceSettingsHandlerPlugin {

	public TGPersistenceSettingsHandler createSettingsHandler(TGContext context) {
		return new TGVideoSettingsHandler(context);
	}

	public String getModuleId() {
		return TGSynthSongWriterPlugin.MODULE_ID;
	}
}
