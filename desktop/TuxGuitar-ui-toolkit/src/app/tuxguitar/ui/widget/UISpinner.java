// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.widget;

import app.tuxguitar.ui.event.UISelectionListener;

public interface UISpinner extends UIControl {

	void setValue(int value);

	int getValue();

	void setToolTipText(String text);

	String getToolTipText();

	void setMaximum(int maximum);

	int getMaximum();

	void setMinimum(int minimum);

	int getMinimum();

	void setIncrement(int increment);

	/** number of decimals: with 2 digits, value 150 is displayed as 1.50. Returns false if not supported */
	default boolean setDigits(int digits) {
		return false;
	}

	int getIncrement();

	void addSelectionListener(UISelectionListener listener);

	void removeSelectionListener(UISelectionListener listener);
}
