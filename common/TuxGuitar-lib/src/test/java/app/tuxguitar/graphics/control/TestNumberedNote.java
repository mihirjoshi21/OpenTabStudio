package app.tuxguitar.graphics.control;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;

public class TestNumberedNote {

	private static final int G_MAJOR = 1;
	private static final int D_MAJOR = 2;
	private static final int B_FLAT_MAJOR = 9;

	private static String number(int midiNote, int keySignature) {
		TGNumberedNote note = new TGNumberedNote(midiNote, keySignature, TGMeasure.CLEF_TREBLE, false);
		return (note.getAccidental() > 0 ? "#" : note.getAccidental() < 0 ? "b" : "") + note.getDegree() + (note.getOctave() == 0 ? "" : ":" + note.getOctave());
	}

	@Test
	public void scaleOfC() {
		int[] scale = {48, 50, 52, 53, 55, 57, 59};
		for (int i = 0; i < scale.length; i++) {
			assertEquals(String.valueOf(i + 1), number(scale[i], 0));
			assertEquals((i + 1) + ":1", number(scale[i] + 12, 0));
			assertEquals((i + 1) + ":-1", number(scale[i] - 12, 0));
		}
		assertEquals("#4", number(54, 0));
	}

	@Test
	public void otherKeys() {
		int[] steps = {0, 2, 4, 5, 7, 9, 11};
		for (int i = 0; i < steps.length; i++) {
			assertEquals(String.valueOf(i + 1), number(55 + steps[i], G_MAJOR));
			assertEquals(String.valueOf(i + 1), number(50 + steps[i], D_MAJOR));
			assertEquals(String.valueOf(i + 1), number(58 + steps[i], B_FLAT_MAJOR));
		}
		// F natural
		assertEquals("b7", number(65, G_MAJOR));
		// E natural
		assertEquals("#4", number(64, B_FLAT_MAJOR));
	}

	/** the scale has no accidental, whatever the key is */
	@Test
	public void everyKey() {
		int[] steps = {0, 2, 4, 5, 7, 9, 11};
		for (int key = 0; key < 15; key++) {
			int tonic = 48 + (key <= 7 ? key * 7 : (key - 7) * 5) % 12;
			for (int i = 0; i < steps.length; i++) {
				TGNumberedNote note = new TGNumberedNote(tonic + steps[i], key, TGMeasure.CLEF_TREBLE, false);
				assertEquals(i + 1, note.getDegree(), "key " + key);
				assertEquals(0, note.getAccidental(), "key " + key + " degree " + (i + 1));
			}
		}
	}

	@Test
	public void keyLabels() {
		assertEquals("1=C", TGNumberedNote.getKeyLabel(0));
		assertEquals("1=G", TGNumberedNote.getKeyLabel(G_MAJOR));
		assertEquals("1=C#", TGNumberedNote.getKeyLabel(7));
		assertEquals("1=F", TGNumberedNote.getKeyLabel(8));
		assertEquals("1=Bb", TGNumberedNote.getKeyLabel(B_FLAT_MAJOR));
		assertEquals("1=Cb", TGNumberedNote.getKeyLabel(14));
	}

	@Test
	public void bassIsOneOctaveLower() {
		assertEquals(0, new TGNumberedNote(36, 0, TGMeasure.CLEF_BASS, false).getOctave());
	}

	private static String rhythm(int value, boolean dotted, boolean doubleDotted) {
		TGDuration duration = new TGFactory().newDuration();
		duration.setValue(value);
		duration.setDotted(dotted);
		duration.setDoubleDotted(doubleDotted);
		return TGNumberedNote.countDashes(duration) + " " + TGNumberedNote.countDots(duration) + " " + TGNumberedNote.countUnderlines(duration);
	}

	@Test
	public void rhythm() {
		assertEquals("3 0 0", rhythm(TGDuration.WHOLE, false, false));
		assertEquals("5 0 0", rhythm(TGDuration.WHOLE, true, false));
		assertEquals("1 0 0", rhythm(TGDuration.HALF, false, false));
		assertEquals("2 0 0", rhythm(TGDuration.HALF, true, false));
		assertEquals("2 1 0", rhythm(TGDuration.HALF, false, true));
		assertEquals("0 0 0", rhythm(TGDuration.QUARTER, false, false));
		assertEquals("0 1 0", rhythm(TGDuration.QUARTER, true, false));
		assertEquals("0 1 1", rhythm(TGDuration.EIGHTH, true, false));
		assertEquals("0 0 3", rhythm(TGDuration.THIRTY_SECOND, false, false));
	}
}
