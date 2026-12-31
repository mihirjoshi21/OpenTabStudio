package app.tuxguitar.song.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGMeasureManager;

public class TestNestedTuplets {

	private static final long WHOLE = TGDuration.WHOLE_PRECISE_DURATION;

	private final TGFactory factory = new TGFactory();

	private TGDuration duration(int value, TGDivisionType division, TGDivisionType nested) {
		TGDuration duration = this.factory.newDuration();
		duration.setValue(value);
		duration.getDivision().copyFrom(division);
		duration.getNestedDivision().copyFrom(nested);
		return duration;
	}

	private static long sum(List<TGDuration> durations) {
		long sum = 0;
		for (TGDuration duration : durations) {
			sum += duration.getPreciseTime();
		}
		return sum;
	}

	/** no rounding: a full tuplet has the exact time of the notes that it replaces */
	@Test
	public void exactTime() {
		for (int value = TGDuration.WHOLE; value <= TGDuration.SHORTEST; value *= 2) {
			for (TGDivisionType division : TGDivisionType.DIVISION_TYPES) {
				for (TGDivisionType nested : TGDivisionType.NESTED_DIVISION_TYPES) {
					if (!division.isEqual(TGDivisionType.NORMAL)) {
						for (int dots = 0; dots < 3; dots++) {
							TGDuration duration = duration(value, division, nested);
							duration.setDotted(dots == 1);
							duration.setDoubleDotted(dots == 2);
							long written = WHOLE / value * (dots == 0 ? 4 : dots == 1 ? 6 : 7) / 4;
							assertEquals(written * division.getTimes() * nested.getTimes(), duration.getPreciseTime() * division.getEnters() * nested.getEnters());
						}
					}
				}
			}
		}
	}

	@Test
	public void ignoredWithoutTuplet() {
		TGDuration duration = duration(TGDuration.QUARTER, TGDivisionType.NORMAL, TGDivisionType.NESTED_DIVISION_TYPES[1]);
		assertFalse(duration.isNested());
		assertEquals(WHOLE / 4, duration.getPreciseTime());
		assertTrue(duration.isEqual(duration(TGDuration.QUARTER, TGDivisionType.NORMAL, TGDivisionType.NORMAL)));
	}

	@Test
	public void unsupportedDivisionIsIgnored() {
		TGDuration duration = duration(TGDuration.QUARTER, TGDivisionType.DIVISION_TYPES[1], TGDivisionType.NORMAL);
		duration.setNestedDivision(17, 16);
		assertFalse(duration.isNested());
		duration.setNestedDivision(5, 4);
		assertTrue(duration.isNested());
	}

	/** whatever is missing in a tuplet can be written with rests */
	@Test
	public void remainingTimeCanBeSplit() {
		for (TGDivisionType division : TGDivisionType.DIVISION_TYPES) {
			for (TGDivisionType nested : TGDivisionType.NESTED_DIVISION_TYPES) {
				if (!division.isEqual(TGDivisionType.NORMAL) && !nested.isEqual(TGDivisionType.NORMAL)) {
					TGDuration duration = duration(TGDuration.SIXTEENTH, division, nested);
					long remaining = WHOLE - duration.getPreciseTime();
					List<TGDuration> list = TGDuration.splitPreciseDuration(remaining, WHOLE, duration, this.factory);
					assertEquals(remaining, sum(list), division.getEnters() + " " + nested.getEnters());
				}
			}
		}
	}

	/** files without exact rhythm never get nested tuplets */
	@Test
	public void onlyWhenAllowed() {
		TGDuration duration = duration(TGDuration.SIXTEENTH, TGDivisionType.DIVISION_TYPES[2], TGDivisionType.NESTED_DIVISION_TYPES[2]);
		assertNull(TGDuration.splitPreciseDuration(duration.getPreciseTime(), WHOLE, this.factory, null, null));
		List<TGDuration> list = TGDuration.splitPreciseDuration(duration.getPreciseTime(), WHOLE, this.factory);
		assertEquals(1, list.size());
		assertTrue(list.get(0).isEqual(duration));
	}

	/** 5 in 5 does not fit in the time unit of the file */
	@Test
	public void editSaveAndClone() {
		for (int type = 1; type <= 2; type++) {
			SongBuilder s = new SongBuilder(2).quarters(1, 1, 2, 3, 4);
			TGMeasure measure = s.measure(1);
			TGMeasureManager manager = s.getManager().getMeasureManager();
			TGDuration tuplet = duration(type == 1 ? TGDuration.EIGHTH : TGDuration.SIXTEENTH, TGDivisionType.DIVISION_TYPES[type], TGDivisionType.NORMAL);
			TGDuration nested = duration(tuplet.getValue() * 2, TGDivisionType.DIVISION_TYPES[type], TGDivisionType.NESTED_DIVISION_TYPES[type]);
			manager.changeDuration(measure, measure.getBeat(0), tuplet.clone(this.factory), 0, true);
			manager.changeDuration(measure, measure.getBeat(1), nested.clone(this.factory), 0, true);
			assertTrue(manager.isMeasureDurationValid(measure));
			// rests until the next quarter
			int count = (int) ((WHOLE / 4 - tuplet.getPreciseTime()) / nested.getPreciseTime());
			assertEquals(type == 1 ? 6 : 10, count);
			assertEquals(1 + count + 3, measure.countBeats());
			for (TGSong song : new TGSong[] {s.getSong(), SongBuilder.saveAndLoad(s.getSong()), s.getSong().clone(this.factory)}) {
				TGMeasure copy = song.getTrack(0).getMeasure(0);
				assertEquals(measure.countBeats(), copy.countBeats());
				for (int i = 0; i < copy.countBeats(); i++) {
					assertTrue(copy.getBeat(i).getVoice(0).getDuration().isEqual(measure.getBeat(i).getVoice(0).getDuration()), "beat " + i);
					assertEquals(measure.getBeat(i).getPreciseStart(), copy.getBeat(i).getPreciseStart(), "beat " + i);
					assertEquals(i > 0 && i <= count, copy.getBeat(i).getVoice(0).getDuration().isNested(), "beat " + i);
				}
			}
		}
	}
}
