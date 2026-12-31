package app.tuxguitar.io.video;

import app.tuxguitar.app.io.persistence.TGPersistenceSettingsHandler;
import app.tuxguitar.app.io.persistence.TGPersistenceSettingsMode;
import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGSynchronizer;

public class TGVideoSettingsHandler implements TGPersistenceSettingsHandler {

	private TGContext context;

	public TGVideoSettingsHandler(TGContext context) {
		this.context = context;
	}

	public TGFileFormat getFileFormat() {
		return TGVideoSongWriter.FILE_FORMAT;
	}

	public TGPersistenceSettingsMode getMode() {
		return TGPersistenceSettingsMode.WRITE;
	}

	public void handleSettings(final TGSongStreamContext context, final Runnable callback, TGPersistenceSettingsMode mode) {
		TGSynchronizer.getInstance(this.context).executeLater(new Runnable() {
			public void run() {
				final TGVideoSettings settings = new TGVideoSettings();
				new TGVideoSettingsDialog(TGVideoSettingsHandler.this.context).open(settings, new Runnable() {
					public void run() {
						context.setAttribute(TGVideoSettings.class.getName(), settings);
						callback.run();
					}
				});
			}
		});
	}
}
