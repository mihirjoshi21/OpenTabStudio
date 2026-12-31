package app.tuxguitar.app.tools.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSyncPoint;

/** Synchronization points of a song, while they are edited */
public class TGSyncPointList {

	private static final Pattern TIME = Pattern.compile("(-?)(?:(\\d{1,4}):)?(\\d{1,6}(?:[.,]\\d{1,6})?)");

	private final TreeMap<Integer, List<TGSyncPoint>> points = new TreeMap<Integer, List<TGSyncPoint>>();	// index of measure

	public TGSyncPointList() {
		super();
	}

	public TGSyncPointList(TGSong song) {
		for (int i = 0; i < song.countMeasureHeaders(); i++) {
			for (TGSyncPoint point : song.getMeasureHeader(i).getSyncPoints()) {
				this.set(i, point);
			}
		}
	}

	/** replaces the point which is at the same place, if any */
	public void set(int measureIndex, TGSyncPoint point) {
		this.remove(measureIndex, point);
		List<TGSyncPoint> list = this.points.computeIfAbsent(measureIndex, key -> new ArrayList<TGSyncPoint>());
		list.add(point);
		list.sort((a, b) -> a.getOccurrence() != b.getOccurrence() ? Integer.compare(a.getOccurrence(), b.getOccurrence()) : Double.compare(a.getPosition(), b.getPosition()));
	}

	public void remove(int measureIndex, TGSyncPoint point) {
		List<TGSyncPoint> list = this.points.get(measureIndex);
		if (list != null) {
			list.removeIf(other -> other.getOccurrence() == point.getOccurrence() && other.getPosition() == point.getPosition());
			if (list.isEmpty()) {
				this.points.remove(measureIndex);
			}
		}
	}

	public void clear() {
		this.points.clear();
	}

	/** index of measure, points */
	public Map<Integer, List<TGSyncPoint>> getPoints() {
		return this.points;
	}

	/** e.g. 1:05.250 */
	public static String formatTime(double time) {
		long ms = Math.round(Math.abs(time));
		return String.format(Locale.ROOT, "%s%d:%02d.%03d", time < 0 && ms > 0 ? "-" : "", ms / 60000, ms / 1000 % 60, ms % 1000);
	}

	/** @return ms, null if this is not a valid time. Minutes are optional */
	public static Double parseTime(String text) {
		Matcher matcher = TIME.matcher(text.trim());
		if (!matcher.matches()) {
			return null;
		}
		double time = Double.parseDouble(matcher.group(3).replace(',', '.')) * 1000 + (matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2)) * 60000d);
		return (matcher.group(1).isEmpty() ? time : -time);
	}
}
