// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.swt.widget;

import app.tuxguitar.ui.resource.UIRectangle;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Group;
import app.tuxguitar.ui.widget.UILegendPanel;

public class SWTLegendPanel extends SWTLayoutContainer<Group> implements UILegendPanel {

	public SWTLegendPanel(SWTContainer<? extends Composite> parent) {
		super(new Group(parent.getControl(), SWT.SHADOW_ETCHED_IN), parent);
	}

	public String getText() {
		return this.getControl().getText();
	}

	public void setText(String text) {
		this.getControl().setText(text);
	}

	/** on macOS client area of a group is too high until it is displayed: last lines were cut */
	@Override
	public UIRectangle getChildArea() {
		if (!"cocoa".equals(SWT.getPlatform())) {
			return super.getChildArea();
		}
		Point size = this.getControl().getSize();
		Rectangle trim = this.getControl().computeTrim(0, 0, 0, 0);
		return new UIRectangle(-trim.x, -trim.y, Math.max(0, size.x - trim.width), Math.max(0, size.y - trim.height));
	}
}
