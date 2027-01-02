package app.tuxguitar.player.effects;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.configuration.TGConfigManager;
import app.tuxguitar.util.singleton.TGSingletonFactory;
import app.tuxguitar.util.singleton.TGSingletonUtil;

/**
 * Sound files of speaker cabinets on this computer. A song only has the name of the file: where it is, is kept in the settings of
 * the application. So a song does not show folders of its author, and works on a computer which has this file in another folder.
 */
public class TGEffectFiles {

	private static final String MODULE = "tuxguitar-effects";
	private static final String PREFIX = "cabinet.";

	private final TGConfigManager config;
	private final Map<String, TGImpulseResponse> responses = new HashMap<String, TGImpulseResponse>();
	private final Map<String, String> versions = new HashMap<String, String>();	// path and date of the file which was read

	private TGEffectFiles(TGContext context) {
		this.config = new TGConfigManager(context, MODULE);
	}

	/** @return name for the song @throws IOException with a message for the user if this file can not be used */
	public synchronized String addCabinet(File file) throws IOException {
		TGImpulseResponse response = read(file);
		String path = file.getAbsolutePath();
		String name = file.getName();
		int point = name.lastIndexOf('.');
		// another file with the same name keeps its name: songs need it
		for (int i = 2; this.isOther(name, path); i++) {
			name = (point < 0 ? file.getName() : file.getName().substring(0, point)) + " (" + i + ")" + (point < 0 ? "" : file.getName().substring(point));
		}
		this.config.setValue(PREFIX + name, path);
		this.config.save();
		this.responses.put(name, response);
		this.versions.put(name, getVersion(file));
		return name;
	}

	private boolean isOther(String name, String path) {
		String known = this.config.getStringValue(PREFIX + name);
		return (known != null && !known.equals(path) && new File(known).isFile());
	}

	private static String getVersion(File file) {
		return file.getAbsolutePath() + " " + file.lastModified() + " " + file.length();
	}

	private static TGImpulseResponse read(File file) throws IOException {
		if (!file.isFile()) {
			throw new FileNotFoundException(file.getName());
		}
		try (InputStream stream = new FileInputStream(file)) {
			return TGImpulseResponse.read(stream);
		}
	}

	/** @param name from a song @return null if this file is not on this computer, or if it can not be read any more */
	public synchronized TGImpulseResponse findCabinet(String name) {
		String path = (name == null ? null : this.config.getStringValue(PREFIX + name));
		if (path == null) {
			return null;
		}
		File file = new File(path);
		String version = getVersion(file);
		if (!version.equals(this.versions.get(name))) {
			TGImpulseResponse response = null;
			try {
				response = read(file);
			} catch (IOException e) {
				// the usual cabinet is used, and the window of effects tells it
			}
			this.responses.put(name, response);
			this.versions.put(name, version);
		}
		return this.responses.get(name);
	}

	public static TGEffectFiles getInstance(TGContext context) {
		return TGSingletonUtil.getInstance(context, TGEffectFiles.class.getName(), new TGSingletonFactory<TGEffectFiles>() {
			public TGEffectFiles createInstance(TGContext context) {
				return new TGEffectFiles(context);
			}
		});
	}
}
