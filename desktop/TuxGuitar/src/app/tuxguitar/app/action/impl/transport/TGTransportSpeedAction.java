package app.tuxguitar.app.action.impl.transport;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.base.MidiPlayerMode;
import app.tuxguitar.util.TGContext;

/** change speed, in percent of the tempo of the song. It can be done while playing */
public class TGTransportSpeedAction extends TGActionBase {

	public static final String NAME = "action.transport.speed";
	public static final String ATTRIBUTE_PERCENT = "percent";
	public static final int MIN = 5;
	public static final int MAX = 300;
	public static final int STEP = 5;

	public TGTransportSpeedAction(TGContext context) {
		this(context, NAME);
	}

	protected TGTransportSpeedAction(TGContext context, String name) {
		super(context, name);
	}

	/** @return null if there is nothing to change */
	protected Integer getPercent(TGActionContext context, int current) {
		return context.getAttribute(ATTRIBUTE_PERCENT);
	}

	protected void processAction(TGActionContext context){
		MidiPlayerMode mode = new MidiPlayerMode();
		mode.copyFrom(MidiPlayer.getInstance(getContext()).getMode());
		Integer percent = getPercent(context, mode.getCurrentPercent());
		if (percent != null) {
			mode.setType(MidiPlayerMode.TYPE_SIMPLE);
			mode.setSimplePercent(Math.max(MIN, Math.min(MAX, percent)));
			mode.reset();
			TGTransportToggleLoopAction.apply(getContext(), mode);
		}
	}

	public static class Increase extends TGTransportSpeedAction {

		public static final String NAME = "action.transport.speed-increase";

		public Increase(TGContext context) {
			super(context, NAME);
		}

		protected Integer getPercent(TGActionContext context, int current) {
			return (current / STEP + 1) * STEP;
		}
	}

	public static class Decrease extends TGTransportSpeedAction {

		public static final String NAME = "action.transport.speed-decrease";

		public Decrease(TGContext context) {
			super(context, NAME);
		}

		protected Integer getPercent(TGActionContext context, int current) {
			return ((current - 1) / STEP) * STEP;
		}
	}
}
