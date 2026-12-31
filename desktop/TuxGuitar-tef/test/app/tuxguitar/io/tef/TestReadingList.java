package app.tuxguitar.io.tef;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;

public class TestReadingList {

	private TGSong song(int measures) {
		TGSongManager manager = new TGSongManager(new TGFactory());
		TGSong song = manager.newSong();
		while (song.countMeasureHeaders() < measures) {
			manager.addNewMeasureBeforeEnd(song);
		}
		return song;
	}

	/** checks the order of measures, and returns repeats */
	private String convert(int measures, int... ranges) {
		TGSong song = song(measures);
		TGReadingList list = new TGReadingList(song);
		StringBuilder expected = new StringBuilder();
		for (int i = 0; i < ranges.length; i += 2) {
			list.addRange(ranges[i], ranges[i + 1]);
			for (int m = ranges[i]; m <= ranges[i + 1]; m++) {
				expected.append(m).append(" ");
			}
		}
		assertTrue(list.apply());
		StringBuilder played = new StringBuilder();
		TGReadingList.getPlayedMeasures(song).forEach(index -> played.append(index + 1).append(" "));
		assertEquals(expected.toString(), played.toString());

		StringBuilder text = new StringBuilder();
		for (int i = 0; i < measures; i++) {
			TGMeasureHeader header = song.getMeasureHeader(i);
			text.append(header.isRepeatOpen() ? "|:" : "");
			text.append(header.getRepeatAlternative() > 0 ? "[" + header.getRepeatAlternative() + "]" : "");
			text.append(i + 1);
			text.append(header.getRepeatClose() > 0 ? ":" + header.getRepeatClose() + "|" : "");
			text.append(" ");
		}
		return text.toString().trim();
	}

	@Test
	public void endings() {
		assertEquals("1 |:2 3 [1]4 5:1| [2]6 7", convert(7, 1, 5, 2, 3, 6, 7));
		// three endings
		assertEquals("|:1 2 [1]3:1| [2]4 5:1| [4]6", convert(6, 1, 3, 1, 2, 4, 5, 1, 2, 6, 6));
		// same ending 2 times
		assertEquals("|:1 2 [3]3:1| [4]4", convert(4, 1, 3, 1, 3, 1, 2, 4, 4));
	}

	@Test
	public void repeats() {
		assertEquals("|:1 2:1| 3", convert(3, 1, 2, 1, 3));
		assertEquals("1 |:2 3:2| 4", convert(4, 1, 3, 2, 3, 2, 4));
		assertEquals("|:1 2:1| |:3 4:1|", convert(4, 1, 2, 1, 2, 3, 4, 3, 4));
		assertEquals("1 2 3", convert(3, 1, 2, 3, 3));
	}

	@Test
	public void unsupportedOrderIsIgnored() {
		TGSong song = song(4);
		song.getMeasureHeader(2).setRepeatClose(1);
		TGReadingList list = new TGReadingList(song);
		list.addRange(3, 4);
		list.addRange(1, 1);
		assertFalse(list.apply());
		assertEquals(1, song.getMeasureHeader(2).getRepeatClose());
		assertFalse(song.getMeasureHeader(0).isRepeatOpen());
	}
}
