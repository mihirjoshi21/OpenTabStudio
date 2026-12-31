package app.tuxguitar.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

public class TestTapTempo {

	@Test
	public void regularTaps() {
		TGTapTempo tempo = new TGTapTempo();
		assertNull(tempo.tap(1000));
		for (int i = 1; i < 30; i++) {
			assertEquals(120, tempo.tap(1000 + 500 * i), 0.001);
		}
	}

	@Test
	public void unsteadyTaps() {
		TGTapTempo tempo = new TGTapTempo();
		int[] errors = {20, -15, 10, 0, -20, 15, -5, 10};
		Double value = null;
		for (int i = 0; i < errors.length; i++) {
			value = tempo.tap(600 * i + errors[i]);
		}
		assertEquals(100, value, 1);
	}

	@Test
	public void startsAgainAfterPause() {
		TGTapTempo tempo = new TGTapTempo();
		tempo.tap(0);
		assertEquals(60, tempo.tap(1000), 0.001);
		assertNull(tempo.tap(9000));
		assertEquals(150, tempo.tap(9400), 0.001);
	}

	@Test
	public void sameTime() {
		TGTapTempo tempo = new TGTapTempo();
		tempo.tap(5);
		assertNull(tempo.tap(5));
	}
}
