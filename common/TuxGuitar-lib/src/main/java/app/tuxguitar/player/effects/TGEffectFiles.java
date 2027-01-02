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
 * Sound files of speaker cabinets, and amp captures, on this computer. A song only has the name of the file: where it is, is kept in the settings of
 * the application. So a song does not show folders of its author, and works on a computer which has this file in another folder.
 */
public class TGEffectFiles {

	private static final String MODULE = "tuxguitar-effects";
	private static final String CABINET = "cabinet.";
	private static final String CAPTURE = "capture.";

	private interface Reader {
		Object read(InputStream stream) throws IOException;
	}

	private final TGConfigManager config;
	private final Map<String, Object> contents = new HashMap<String, Object>();
	private final Map<String, String> versions = new HashMap<String, String>();	// path and date of the file which was read

	private TGEffectFiles(TGContext context) {
		this.config = new TGConfigManager(context, MODULE);
	}

	/** @return name for the song @throws IOException with a message for the user if this file can not be used */
	public String addCabinet(File file) throws IOException {
		return this.add(CABINET, file, TGImpulseResponse::read);
	}

	/** the same for an amp capture (.nam) */
	public String addCapture(File file) throws IOException {
		return this.add(CAPTURE, file, TGAmpCapture::read);
	}

	private synchronized String add(String prefix, File file, Reader reader) throws IOException {
		Object content = read(file, reader);
		String path = file.getAbsolutePath();
		String name = file.getName();
		int point = name.lastIndexOf('.');
		// another file with the same name keeps its name: songs need it
		for (int i = 2; this.isOther(prefix + name, path); i++) {
			name = (point < 0 ? file.getName() : file.getName().substring(0, point)) + " (" + i + ")" + (point < 0 ? "" : file.getName().substring(point));
		}
		this.config.setValue(prefix + name, path);
		this.config.save();
		this.contents.put(prefix + name, content);
		this.versions.put(prefix + name, getVersion(file));
		return name;
	}

	private boolean isOther(String key, String path) {
		String known = this.config.getStringValue(key);
		return (known != null && !known.equals(path) && new File(known).isFile());
	}

	private static String getVersion(File file) {
		return file.getAbsolutePath() + " " + file.lastModified() + " " + file.length();
	}

	private static Object read(File file, Reader reader) throws IOException {
		if (!file.isFile()) {
			throw new FileNotFoundException(file.getName());
		}
		try (InputStream stream = new FileInputStream(file)) {
			return reader.read(stream);
		}
	}

	/** @param name from a song @return null if this file is not on this computer, or if it can not be read any more */
	public TGImpulseResponse findCabinet(String name) {
		return (TGImpulseResponse) this.find(CABINET, name, TGImpulseResponse::read);
	}

	/** the same for an amp capture */
	public TGAmpCapture findCapture(String name) {
		return (TGAmpCapture) this.find(CAPTURE, name, TGAmpCapture::read);
	}

	private synchronized Object find(String prefix, String name, Reader reader) {
		String key = prefix + name;
		String path = (name == null ? null : this.config.getStringValue(key));
		if (path == null) {
			return null;
		}
		File file = new File(path);
		String version = getVersion(file);
		if (!version.equals(this.versions.get(key))) {
			Object content = null;
			try {
				content = read(file, reader);
			} catch (IOException e) {
				// a usual sound is used instead, and the window of effects tells it
			}
			this.contents.put(key, content);
			this.versions.put(key, version);
		}
		return this.contents.get(key);
	}

	public static TGEffectFiles getInstance(TGContext context) {
		return TGSingletonUtil.getInstance(context, TGEffectFiles.class.getName(), new TGSingletonFactory<TGEffectFiles>() {
			public TGEffectFiles createInstance(TGContext context) {
				return new TGEffectFiles(context);
			}
		});
	}
}
