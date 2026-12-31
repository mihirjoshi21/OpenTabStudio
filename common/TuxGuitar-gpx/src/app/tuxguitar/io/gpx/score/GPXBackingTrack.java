package app.tuxguitar.io.gpx.score;

/** Audio file, since version 8 */
public class GPXBackingTrack {

	/** unit of positions, for any file */
	public static final double FRAMES_PER_MILLISECOND = 44.1;

	private final String name;
	private final String path;
	private final boolean enabled;
	private final double framePadding;
	private byte[] data;

	/** @param path of the audio file, in the archive */
	public GPXBackingTrack(String name, String path, boolean enabled, double framePadding) {
		this.name = name;
		this.path = path;
		this.enabled = enabled;
		this.framePadding = framePadding;
	}

	public String getName() {
		return this.name;
	}

	public String getPath() {
		return this.path;
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	public double getFramePadding() {
		return this.framePadding;
	}

	public byte[] getData() {
		return this.data;
	}

	public void setData(byte[] data) {
		this.data = data;
	}
}
