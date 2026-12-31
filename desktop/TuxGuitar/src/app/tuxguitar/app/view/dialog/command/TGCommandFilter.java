package app.tuxguitar.app.view.dialog.command;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Finds commands from a few letters: each typed word has to be in the name of the command, in any order */
public class TGCommandFilter {

	private static final int WHOLE_NAME = 0;
	private static final int START_OF_NAME = 1;
	private static final int START_OF_WORDS = 2;
	private static final int ANYWHERE = 3;
	private static final int NO_MATCH = 4;

	private final Map<String, String> names;	// action, name
	private final List<String> recent;	// actions, last one first

	public TGCommandFilter(Map<String, String> names, List<String> recent) {
		this.names = names;
		this.recent = recent;
	}

	/** @return actions, best match first */
	public List<String> find(String text) {
		final Map<String, Integer> ranks = new HashMap<String, Integer>();
		List<String> found = new ArrayList<String>();
		for (Map.Entry<String, String> command : this.names.entrySet()) {
			int rank = getRank(simplify(command.getValue()), simplify(text));
			if (rank != NO_MATCH) {
				ranks.put(command.getKey(), rank);
				found.add(command.getKey());
			}
		}
		Collections.sort(found, new Comparator<String>() {
			public int compare(String action1, String action2) {
				int result = Integer.compare(ranks.get(action1), ranks.get(action2));
				result = (result != 0 ? result : Integer.compare(getAge(action1), getAge(action2)));
				return (result != 0 ? result : names.get(action1).compareToIgnoreCase(names.get(action2)));
			}
		});
		return found;
	}

	private int getAge(String action) {
		int index = this.recent.indexOf(action);
		return (index >= 0 ? index : Integer.MAX_VALUE);
	}

	/** no accent, no upper case */
	private static String simplify(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
	}

	private static int getRank(String name, String text) {
		if (text.isEmpty()) {
			return ANYWHERE;
		}
		if (name.equals(text)) {
			return WHOLE_NAME;
		}
		if (name.startsWith(text)) {
			return START_OF_NAME;
		}
		int rank = START_OF_WORDS;
		String words = " " + name.replaceAll("[^\\p{L}\\p{N}]+", " ");
		for (String word : text.split("\\s+")) {
			if (!name.contains(word)) {
				return NO_MATCH;
			}
			rank = (words.contains(" " + word) ? rank : ANYWHERE);
		}
		return rank;
	}
}
