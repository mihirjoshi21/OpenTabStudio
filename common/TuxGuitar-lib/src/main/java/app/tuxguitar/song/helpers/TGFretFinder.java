package app.tuxguitar.song.helpers;

import java.util.List;

import app.tuxguitar.song.models.TGString;

/** Looks for a playable way to fret simultaneous notes, which are only defined by their pitch. */
public class TGFretFinder {

	private static final int NOT_PLAYED = -1;
	private static final int COMFORTABLE_SPAN = 4;

	private final List<TGString> strings;
	private final int maxFret;
	private int position;	// lowest fret of last notes, to avoid moving the hand

	public TGFretFinder(List<TGString> strings, int maxFret) {
		this.strings = strings;
		this.maxFret = maxFret;
	}

	public void setPosition(int fret) {
		this.position = Math.max(0, fret);
	}

	/**
	 * @param pitches midi values. Notes which are needed the most come first
	 * @param usedStrings numbers of strings which are not available (can be null)
	 * @return for each pitch, number of the string, or -1 if note cannot be played
	 */
	public int[] find(List<Integer> pitches, List<Integer> usedStrings) {
		int count = pitches.size();
		int[] current = new int[count];
		int[] best = new int[count];
		boolean[] used = new boolean[this.strings.size()];
		for (int s = 0; s < used.length; s++) {
			used[s] = (usedStrings != null && usedStrings.contains(this.strings.get(s).getNumber()));
		}
		for (int i = 0; i < count; i++) {
			best[i] = NOT_PLAYED;
		}
		double[] bestCost = {Double.MAX_VALUE};
		search(pitches, 0, used, current, best, bestCost, new int[] {200000});

		int lowest = Integer.MAX_VALUE;
		for (int i = 0; i < count; i++) {
			if (best[i] != NOT_PLAYED) {
				int fret = pitches.get(i) - this.strings.get(best[i]).getValue();
				if (fret > 0) lowest = Math.min(lowest, fret);
				best[i] = this.strings.get(best[i]).getNumber();
			}
		}
		if (lowest != Integer.MAX_VALUE) {
			this.position = lowest;
		}
		return best;
	}

	private void search(List<Integer> pitches, int index, boolean[] used, int[] current, int[] best, double[] bestCost, int[] remainingSteps) {
		if (remainingSteps[0]-- <= 0) {
			return;
		}
		if (index == pitches.size()) {
			double cost = getCost(pitches, current);
			if (cost < bestCost[0]) {
				bestCost[0] = cost;
				System.arraycopy(current, 0, best, 0, current.length);
			}
			return;
		}
		boolean playable = false;
		for (int s = 0; s < this.strings.size(); s++) {
			int fret = pitches.get(index) - this.strings.get(s).getValue();
			if (!used[s] && fret >= 0 && fret <= this.maxFret) {
				playable = true;
				used[s] = true;
				current[index] = s;
				search(pitches, index + 1, used, current, best, bestCost, remainingSteps);
				used[s] = false;
			}
		}
		if (!playable) {
			current[index] = NOT_PLAYED;
			search(pitches, index + 1, used, current, best, bestCost, remainingSteps);
		}
	}

	private double getCost(List<Integer> pitches, int[] current) {
		double cost = 0;
		int min = Integer.MAX_VALUE;
		int max = 0;
		for (int i = 0; i < current.length; i++) {
			if (current[i] == NOT_PLAYED) {
				cost += 1000;
			} else {
				int fret = pitches.get(i) - this.strings.get(current[i]).getValue();
				cost += 0.1 * fret;
				if (fret > 0) {
					min = Math.min(min, fret);
					max = Math.max(max, fret);
				}
			}
		}
		if (max > 0) {
			int span = max - min;
			cost += span + (span > COMFORTABLE_SPAN ? 10 * (span - COMFORTABLE_SPAN) : 0);
			// first position is always easy to find
			cost += (max <= COMFORTABLE_SPAN ? 0 : 0.5 * Math.abs(min - this.position));
		}
		return cost;
	}
}
