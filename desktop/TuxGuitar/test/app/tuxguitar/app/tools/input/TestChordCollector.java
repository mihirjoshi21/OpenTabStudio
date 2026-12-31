package app.tuxguitar.app.tools.input;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

public class TestChordCollector {

	private final BlockingQueue<int[]> chords = new LinkedBlockingQueue<int[]>();

	private TGChordCollector newCollector(long delay) {
		return new TGChordCollector((pitches, channels) -> {
			assertEquals(pitches.length, channels.length);
			this.chords.add(pitches);
		}, delay);
	}

	@Test
	public void closeNotesAreAChord() throws InterruptedException {
		TGChordCollector collector = this.newCollector(200);
		collector.addNote(60, 0);
		collector.addNote(64, 0);
		collector.addNote(67, 1);
		assertArrayEquals(new int[] {60, 64, 67}, this.chords.poll(5, TimeUnit.SECONDS));
		collector.addNote(72, 0);
		assertArrayEquals(new int[] {72}, this.chords.poll(5, TimeUnit.SECONDS));
		collector.close();
	}

	@Test
	public void nothingAfterClose() throws InterruptedException {
		TGChordCollector collector = this.newCollector(50);
		collector.addNote(60, 0);
		collector.close();
		collector.addNote(64, 0);
		assertNull(this.chords.poll(200, TimeUnit.MILLISECONDS));
	}
}
