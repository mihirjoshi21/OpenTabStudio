package app.tuxguitar.graphics.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGTrack;

public class TestTrackDisplay {

	@Test
	public void neverHidesBoth() {
		TGTrack track = new SongBuilder(1).getSong().getTrack(0);
		assertTrue(track.isScoreVisible() && track.isTablatureVisible());
		track.setScoreVisible(false);
		assertTrue(!track.isScoreVisible() && track.isTablatureVisible());
		track.setTablatureVisible(false);
		assertTrue(track.isScoreVisible() && !track.isTablatureVisible());
	}

	@Test
	public void savedInFile() {
		SongBuilder builder = new SongBuilder(4);
		TGTrack track = builder.getSong().getTrack(0);
		track.setTablatureVisible(false);
		builder.getManager().getTrackManager().changeClef(track, builder.measure(2), TGMeasure.CLEF_BASS, -2, false);
		TGTrack copy = SongBuilder.saveAndLoad(builder.getSong()).getTrack(0);
		assertTrue(copy.isScoreVisible());
		assertFalse(copy.isTablatureVisible());
		int[] shifts = {0, -2, 0, 0};
		for (int i = 0; i < shifts.length; i++) {
			assertEquals(shifts[i], copy.getMeasure(i).getClefShift());
		}
		assertEquals(TGMeasure.CLEF_BASS, copy.getMeasure(1).getClef());
		TGTrack clone = copy.clone(new TGFactory(), builder.getSong());
		assertFalse(clone.isTablatureVisible());
		assertEquals(-2, clone.getMeasure(1).getClefShift());
	}

	@Test
	public void clefPosition() {
		SongBuilder builder = new SongBuilder(3);
		TGTrack track = builder.getSong().getTrack(0);
		builder.getManager().getTrackManager().changeClef(track, builder.measure(2), TGMeasure.CLEF_TREBLE, -2, true);
		assertEquals(0, builder.measure(1).getClefShift());
		assertEquals(-2, builder.measure(3).getClefShift());
		builder.getManager().addNewMeasureBeforeEnd(builder.getSong());
		assertEquals(-2, builder.measure(4).getClefShift());
		assertThrows(IllegalArgumentException.class, () -> builder.measure(1).setClefShift(5));
	}

	@Test
	public void drumLabels() {
		TGDrumMap map = new TGDrumMap();
		assertEquals("B", map.getLabel(36));
		assertEquals("60", map.getLabel(60));
		map.setLabels("36 = K, wrong, 60=Bo, =x, 38=");
		assertEquals("K", map.getLabel(36));
		assertEquals("Bo", map.getLabel(60));
		assertEquals("S", map.getLabel(38));
		map.setLabels(null);
		assertEquals("B", map.getLabel(36));
	}

	@Test
	public void eachStringHasAColor() {
		for (int string = 1; string < 8; string++) {
			assertFalse(TGLayout.getStringColorValue(string).isEqual(TGLayout.getStringColorValue(string + 1)));
		}
		TGLayout.getStringColorValue(25);
	}
}
