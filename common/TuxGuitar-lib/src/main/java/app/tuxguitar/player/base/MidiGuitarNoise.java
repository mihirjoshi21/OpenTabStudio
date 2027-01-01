package app.tuxguitar.player.base;

/**
 * Sounds of a guitar which are not notes. In the sound font of OpenTabStudio, guitars and basses have them
 * on keys which are too low for a note: see misc/soundfont.
 */
public class MidiGuitarNoise {

	public static final int GOLPE_FINGER = 0;
	public static final int GOLPE_THUMB = 1;
	public static final int DEAD_SLAP = 2;
	public static final int PICK_SCRAPE_DOWN = 3;
	public static final int PICK_SCRAPE_UP = 4;
	/** finger which hits a string on the fretboard */
	public static final int TAP = 5;

	private static final int FIRST_PROGRAM = 24;	// General MIDI: guitars, then basses
	private static final int LAST_PROGRAM = 39;

	public static boolean isAvailable(int bank, int program) {
		return (bank == 0 && program >= FIRST_PROGRAM && program <= LAST_PROGRAM);
	}
}
