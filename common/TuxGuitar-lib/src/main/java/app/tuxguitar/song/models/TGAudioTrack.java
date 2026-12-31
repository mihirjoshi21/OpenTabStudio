package app.tuxguitar.song.models;

/** A recording which is played with the song. It cannot be modified: see TGSyncPoint for its position */
public class TGAudioTrack {

	public static final int MAX_VOLUME = 100;

	private final String name;
	private final byte[] data;
	private final boolean enabled;
	private final int volume;

	/** @param data content of the audio file. It is shared: it must not be modified */
	public TGAudioTrack(String name, byte[] data, boolean enabled, int volume) {
		this.name = (name == null ? "" : name);
		this.data = data;
		this.enabled = enabled;
		this.volume = Math.min(Math.max(volume, 0), MAX_VOLUME);
	}

	public String getName() {
		return this.name;
	}

	public byte[] getData() {
		return this.data;
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	/** from 0 to MAX_VOLUME */
	public int getVolume() {
		return this.volume;
	}
}
