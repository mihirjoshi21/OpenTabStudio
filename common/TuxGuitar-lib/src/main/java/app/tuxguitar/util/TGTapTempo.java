package app.tuxguitar.util;

import java.util.ArrayList;
import java.util.List;

/** finds a tempo from times given by the user */
public class TGTapTempo {

	private static final long MAX_INTERVAL = 3000;	// ms. A longer pause starts a new measurement
	private static final int MAX_TAPS = 16;

	private final List<Long> times = new ArrayList<Long>();

	/**
	 * @param time in ms
	 * @return beats per minute, null if it is not known yet
	 */
	public Double tap(long time) {
		if (!this.times.isEmpty() && time - this.times.get(this.times.size() - 1) > MAX_INTERVAL) {
			this.times.clear();
		}
		this.times.add(time);
		if (this.times.size() > MAX_TAPS) {
			this.times.remove(0);
		}
		// slope of the line which is the closest to all points: errors on first and last taps are less important
		int n = this.times.size();
		double meanIndex = (n - 1) / 2d;
		double meanTime = 0;
		for (long t : this.times) {
			meanTime += (double) (t - this.times.get(0)) / n;
		}
		double numerator = 0;
		double denominator = 0;
		for (int i = 0; i < n; i++) {
			numerator += (i - meanIndex) * (this.times.get(i) - this.times.get(0) - meanTime);
			denominator += (i - meanIndex) * (i - meanIndex);
		}
		return (numerator <= 0 ? null : 60000d * denominator / numerator);
	}
}
