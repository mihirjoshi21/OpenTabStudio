package app.tuxguitar.graphics.control;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGTrack;

/**
 * Part of a span (slur, crescendo, let ring...) visible in one measure.
 */
public class TGBeatRun {

	private final TGBeatImpl first;
	private final TGBeatImpl last;
	private final boolean started;	// false if span started in a previous measure
	private final boolean ended;	// false if span goes on in next measure
	private long spanStart;
	private long spanEnd;	// end of last beat
	private long spanLastBeat;	// start of last beat

	private TGBeatRun(TGBeatImpl first, TGBeatImpl last, boolean started, boolean ended) {
		this.first = first;
		this.last = last;
		this.started = started;
		this.ended = ended;
	}

	public TGBeatImpl getFirst() {
		return this.first;
	}

	public TGBeatImpl getLast() {
		return this.last;
	}

	public boolean isStarted() {
		return this.started;
	}

	public boolean isEnded() {
		return this.ended;
	}

	/** relative position in span, from 0 (beginning) to 1 (end) */
	public float getProgress(long time, boolean endsAtLastBeat) {
		long end = (endsAtLastBeat ? this.spanLastBeat : this.spanEnd);
		if (end <= this.spanStart) return 0f;
		return Math.min(1f, Math.max(0f, (time - this.spanStart) / (float)(end - this.spanStart)));
	}

	/**
	 * @param inside is this beat covered
	 * @param start is this beat the beginning of a new span, even if preceding one is also covered
	 */
	public static List<TGBeatRun> find(TGLayout layout, TGMeasureImpl measure, Predicate<TGBeat> inside, Predicate<TGBeat> start) {
		List<TGBeatRun> runs = new ArrayList<TGBeatRun>();
		int count = measure.countBeats();
		for (int i = 0; i < count; i++) {
			if (!inside.test(measure.getBeat(i))) {
				continue;
			}
			int from = i;
			while (i + 1 < count && inside.test(measure.getBeat(i + 1)) && !start.test(measure.getBeat(i + 1))) {
				i++;
			}
			TGBeat first = measure.getBeat(from);
			TGBeat last = measure.getBeat(i);

			// extend to neighbour measures
			TGBeat spanFirst = first;
			if (from == 0) {
				TGBeat previous = adjacent(layout, measure, spanFirst, -1);
				while (!start.test(spanFirst) && previous != null && inside.test(previous)) {
					spanFirst = previous;
					previous = adjacent(layout, measure, spanFirst, -1);
				}
			}
			TGBeat spanLast = last;
			if (i == count - 1) {
				TGBeat next = adjacent(layout, measure, spanLast, 1);
				while (next != null && inside.test(next) && !start.test(next)) {
					spanLast = next;
					next = adjacent(layout, measure, spanLast, 1);
				}
			}
			TGBeatRun run = new TGBeatRun((TGBeatImpl) first, (TGBeatImpl) last, spanFirst == first, spanLast == last);
			run.spanStart = spanFirst.getStart();
			run.spanLastBeat = spanLast.getStart();
			run.spanEnd = getEnd(spanLast);
			runs.add(run);
		}
		return runs;
	}

	public static long getEnd(TGBeat beat) {
		TGMeasure measure = beat.getMeasure();
		int index = measure.getBeats().indexOf(beat);
		if (index + 1 < measure.countBeats()) {
			return measure.getBeat(index + 1).getStart();
		}
		return measure.getStart() + measure.getLength();
	}

	private static TGBeat adjacent(TGLayout layout, TGMeasureImpl updatedMeasure, TGBeat beat, int offset) {
		TGMeasure measure = beat.getMeasure();
		TGTrack track = measure.getTrack();
		int index = measure.getBeats().indexOf(beat) + offset;
		while (index < 0 || index >= measure.countBeats()) {
			measure = track.getMeasure(measure.getNumber() - 1 + offset);
			if (measure == null) {
				return null;
			}
			// drawing depends on this other measure
			layout.addUpdateDependant(measure.getHeader(), updatedMeasure.getHeader());
			index = (offset > 0 ? 0 : measure.countBeats() - 1);
		}
		return measure.getBeat(index);
	}
}
