package app.tuxguitar.song.models;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Changes in one measure, sorted by position. There is only one change of each type at a given position.
 */
public class TGAutomationList {

	private final List<TGAutomation> items = new ArrayList<TGAutomation>();

	public List<TGAutomation> getItems() {
		return Collections.unmodifiableList(this.items);
	}

	public TGAutomation get(TGAutomationType type, long position) {
		for (TGAutomation item : this.items) {
			if (item.getType() == type && item.getPosition() == position) return item;
		}
		return null;
	}

	public void add(TGAutomation automation) {
		this.remove(automation.getType(), automation.getPosition());
		int index = 0;
		while (index < this.items.size() && this.items.get(index).getPosition() <= automation.getPosition()) {
			index++;
		}
		this.items.add(index, automation);
	}

	public void remove(TGAutomationType type, long position) {
		this.items.removeIf(item -> item.getType() == type && item.getPosition() == position);
	}

	public void copyFrom(TGAutomationList other) {
		List<TGAutomation> copy = new ArrayList<TGAutomation>(other.items);
		this.items.clear();
		this.items.addAll(copy);
	}
}
