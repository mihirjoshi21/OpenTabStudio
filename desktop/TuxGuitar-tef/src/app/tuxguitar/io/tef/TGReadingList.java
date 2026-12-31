package app.tuxguitar.io.tef;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.player.base.MidiRepeatController;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;

/**
 * TablEdit defines the order of measures with a list of ranges, for example 1-8, 1-7, 9-25.
 * This is converted to repeats and alternate endings: here a repeat from 1 to 8, first ending on 8 and second one on 9.
 */
public class TGReadingList {

	private static final int MAX_ENDINGS = 8;

	private TGSong song;
	private List<int[]> ranges;	// indexes of first and last measure, from 0

	public TGReadingList(TGSong song) {
		this.song = song;
		this.ranges = new ArrayList<int[]>();
	}

	/** @param first and last: numbers of measures, from 1 */
	public void addRange(int first, int last) {
		int start = first - 1;
		int end = Math.min(last, this.song.countMeasureHeaders()) - 1;
		if (start >= 0 && start <= end) {
			int[] previous = (this.ranges.isEmpty() ? null : this.ranges.get(this.ranges.size() - 1));
			if (previous != null && previous[1] + 1 == start) {
				previous[1] = end;
			} else {
				this.ranges.add(new int[] {start, end});
			}
		}
	}

	/** @return false if this order can't be written with repeats and endings: nothing is modified in this case */
	public boolean apply() {
		List<Integer> expected = new ArrayList<Integer>();
		for (int[] range : this.ranges) {
			for (int i = range[0]; i <= range[1]; i++) {
				expected.add(i);
			}
		}
		if (this.ranges.size() < 2 || expected.equals(getPlayedMeasures(this.song))) {
			return true;
		}
		int count = this.song.countMeasureHeaders();
		int[][] saved = new int[count][];
		for (int i = 0; i < count; i++) {
			TGMeasureHeader header = this.song.getMeasureHeader(i);
			saved[i] = new int[] {header.isRepeatOpen() ? 1 : 0, header.getRepeatClose(), header.getRepeatAlternative()};
			this.set(i, false, 0, 0);
		}
		this.createRepeats();
		if (expected.equals(getPlayedMeasures(this.song))) {
			return true;
		}
		for (int i = 0; i < count; i++) {
			this.set(i, saved[i][0] == 1, saved[i][1], saved[i][2]);
		}
		return false;
	}

	private void set(int index, boolean open, int close, int alternative) {
		TGMeasureHeader header = this.song.getMeasureHeader(index);
		header.setRepeatOpen(open);
		header.setRepeatClose(close);
		header.setRepeatAlternative(alternative);
	}

	private void createRepeats() {
		int position = 0;
		while (position + 1 < this.ranges.size()) {
			int[] range = this.ranges.get(position);
			int start = this.ranges.get(position + 1)[0];
			if (start < range[0] || start > range[1]) {
				position ++;
				continue;
			}
			// passes: each one begins with the same measure, with another ending or not
			List<int[]> bodies = new ArrayList<int[]>();
			List<int[]> endings = new ArrayList<int[]>();
			bodies.add(new int[] {start, range[1]});
			endings.add(null);
			int next = position + 1;
			while (next < this.ranges.size() && this.ranges.get(next)[0] == start && bodies.size() < MAX_ENDINGS) {
				bodies.add(this.ranges.get(next));
				endings.add(null);
				next ++;
				if (next < this.ranges.size() && this.ranges.get(next)[0] > this.ranges.get(next - 1)[1]) {
					endings.set(endings.size() - 1, this.ranges.get(next));
					next ++;
				}
			}
			int bodyEnd = Integer.MAX_VALUE;
			for (int[] body : bodies) {
				bodyEnd = Math.min(bodyEnd, body[1]);
			}
			this.createRepeat(start, bodyEnd, bodies, endings);
			position = next - 1;
		}
	}

	private void createRepeat(int start, int bodyEnd, List<int[]> bodies, List<int[]> endings) {
		int last = bodies.size() - 1;
		this.song.getMeasureHeader(start).setRepeatOpen(true);
		boolean alternatives = false;
		for (int i = 0; i <= last; i++) {
			// without another range, ending directly follows the body
			alternatives |= (endings.get(i) != null || (i < last && bodies.get(i)[1] > bodyEnd));
		}
		if (!alternatives) {
			this.song.getMeasureHeader(bodyEnd).setRepeatClose(last);
			return;
		}
		for (int i = 0; i <= last; i++) {
			int[] ending = endings.get(i);
			if (ending == null) {
				if (bodies.get(i)[1] <= bodyEnd) {
					continue;	// this pass has no ending
				}
				ending = new int[] {bodyEnd + 1, bodies.get(i)[1]};
			}
			TGMeasureHeader first = this.song.getMeasureHeader(ending[0]);
			first.setRepeatAlternative(first.getRepeatAlternative() | (1 << i));
			if (i < last) {
				this.song.getMeasureHeader(ending[1]).setRepeatClose(1);
			}
		}
	}

	/** @return indexes of measures, in the order they are played */
	public static List<Integer> getPlayedMeasures(TGSong song) {
		List<Integer> measures = new ArrayList<Integer>();
		MidiRepeatController controller = new MidiRepeatController(song, -1, -1);
		while (!controller.finished()) {
			int index = controller.getIndex();
			controller.process();
			if (controller.shouldPlay()) {
				measures.add(index);
			}
		}
		return measures;
	}
}
