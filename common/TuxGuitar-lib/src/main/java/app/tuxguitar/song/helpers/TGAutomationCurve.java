package app.tuxguitar.song.helpers;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;

/**
 * Value of tempo, volume or pan at any time of a song. Repeats are not considered.
 */
public class TGAutomationCurve {

	private static class Point {
		private final long time;
		private final double value;
		private final boolean gradual;

		private Point(long time, double value, boolean gradual) {
			this.time = time;
			this.value = value;
			this.gradual = gradual;
		}
	}

	private final List<Point> points = new ArrayList<Point>();

	private TGAutomationCurve() {
		super();
	}

	public static TGAutomationCurve forTempo(TGSong song) {
		TGAutomationCurve curve = new TGAutomationCurve();
		for (int i = 0; i < song.countMeasureHeaders(); i++) {
			TGMeasureHeader header = song.getMeasureHeader(i);
			double value = header.getTempo().getPreciseQuarterValue();
			TGAutomation start = header.getAutomations().get(TGAutomationType.TEMPO, 0);
			// tempo is defined in each measure: this is a change only if value is different
			if (curve.points.isEmpty() || start != null || Math.abs(curve.points.get(curve.points.size() - 1).value - value) > 0.001) {
				curve.points.add(new Point(header.getStart(), value, start != null && start.isGradual()));
			}
			for (TGAutomation item : header.getAutomations().getItems()) {
				if (item.getType() == TGAutomationType.TEMPO && item.getPosition() > 0 && item.getPosition() < header.getLength()) {
					curve.points.add(new Point(header.getStart() + item.getPosition(), item.getValue(), item.isGradual()));
				}
			}
		}
		return curve;
	}

	public static TGAutomationCurve forTrack(TGTrack track, TGAutomationType type) {
		TGAutomationCurve curve = new TGAutomationCurve();
		for (int i = 0; i < track.countMeasures(); i++) {
			TGMeasure measure = track.getMeasure(i);
			for (TGAutomation item : measure.getAutomations().getItems()) {
				if (item.getType() == type && item.getPosition() < measure.getLength()) {
					curve.points.add(new Point(measure.getStart() + item.getPosition(), item.getValue(), item.isGradual()));
				}
			}
		}
		return curve;
	}

	public boolean isEmpty() {
		return this.points.isEmpty();
	}

	private int indexAt(long time) {
		int index = -1;
		while (index + 1 < this.points.size() && this.points.get(index + 1).time <= time) {
			index++;
		}
		return index;
	}

	/** null before first change */
	public Double getValue(long time) {
		int index = this.indexAt(time);
		if (index < 0) {
			return null;
		}
		Point point = this.points.get(index);
		if (!point.gradual || index + 1 >= this.points.size()) {
			return point.value;
		}
		Point next = this.points.get(index + 1);
		return point.value + (next.value - point.value) * (time - point.time) / (next.time - point.time);
	}

	/** value of following change, null if there is none */
	public Double getNextValue(long time) {
		int index = this.indexAt(time) + 1;
		return (index < this.points.size() ? this.points.get(index).value : null);
	}

	/** times where value has to be updated, in [start, end[: start, each change, and regular steps where change is gradual */
	public List<Long> getTimes(long start, long end, long step) {
		List<Long> times = new ArrayList<Long>();
		long time = start;
		while (time < end) {
			times.add(time);
			int index = this.indexAt(time);
			long next = (index + 1 < this.points.size() ? this.points.get(index + 1).time : end);
			boolean gradual = (index >= 0 && index + 1 < this.points.size() && this.points.get(index).gradual);
			time = (gradual ? Math.min(time + step, next) : next);
		}
		return times;
	}
}
