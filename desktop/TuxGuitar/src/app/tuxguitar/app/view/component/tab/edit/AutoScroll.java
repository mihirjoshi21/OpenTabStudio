package app.tuxguitar.app.view.component.tab.edit;

import java.util.Timer;
import java.util.TimerTask;

import app.tuxguitar.app.view.component.tab.TGControl;
import app.tuxguitar.app.view.component.tabfolder.TGTabFolder;
import app.tuxguitar.ui.resource.UICursor;
import app.tuxguitar.ui.resource.UIPosition;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGSynchronizer;

/**
 * Scrolls with the middle button of the mouse: the more the pointer is far from the start position, the faster it scrolls.
 * - button is held and mouse is moved: stops when button is released
 * - simple click: continues until next click
 */
public class AutoScroll {

	private static final int PERIOD = 20;
	private static final float DEAD_ZONE = 8f;
	private static final float SPEED = 0.12f;

	private TGContext context;
	private UIPosition start;
	private UIPosition position;
	private boolean moved;
	private Timer timer;

	public AutoScroll(TGContext context) {
		this.context = context;
	}

	public boolean isActive() {
		return (this.start != null);
	}

	/** middle button is pressed */
	public void press(UIPosition position) {
		if (this.isActive()) {
			this.stop();
			return;
		}
		this.start = position.clone();
		this.position = position.clone();
		this.moved = false;
		this.setCursor(UICursor.SIZEALL);
		this.timer = new Timer("auto-scroll", true);
		this.timer.schedule(new TimerTask() {
			public void run() {
				TGSynchronizer.getInstance(AutoScroll.this.context).executeLater(AutoScroll.this::scroll);
			}
		}, PERIOD, PERIOD);
	}

	/** middle button is released */
	public void release() {
		if (this.moved) {
			this.stop();
		}
	}

	public void move(UIPosition position) {
		if (this.isActive()) {
			this.position = position.clone();
		}
	}

	/** mouse is moved while the button is held, position is relative to the start */
	public void drag(UIPosition distance) {
		if (this.isActive()) {
			this.position = this.start.clone();
			this.position.add(distance);
			this.moved |= (getSpeed(distance.getX()) != 0 || getSpeed(distance.getY()) != 0);
		}
	}

	public void stop() {
		if (this.isActive()) {
			this.start = null;
			this.timer.cancel();
			this.setCursor(UICursor.NORMAL);
		}
	}

	/** @return number of pixels to scroll at each step */
	public static int getSpeed(float distance) {
		float length = Math.abs(distance) - DEAD_ZONE;
		return (length <= 0 ? 0 : (int) (Math.signum(distance) * Math.ceil(length * SPEED)));
	}

	private void scroll() {
		TGControl control = this.getControl();
		if (this.isActive() && control != null && !control.isDisposed()) {
			control.scroll(getSpeed(this.position.getX() - this.start.getX()), getSpeed(this.position.getY() - this.start.getY()));
		}
	}

	private void setCursor(UICursor cursor) {
		TGControl control = this.getControl();
		if (control != null && !control.isDisposed()) {
			control.getCanvas().setCursor(cursor);
		}
	}

	private TGControl getControl() {
		return TGTabFolder.getInstance(this.context).findSelectedControl();
	}
}
