package app.tuxguitar.app.action.impl.layout;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.app.view.component.tab.TablatureEditor;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.graphics.control.TGLayout;
import app.tuxguitar.util.TGContext;

/** display options which are only one bit of the layout style */
public class TGToggleLayoutStyleAction extends TGActionBase {

	public enum Option {
		FLIP_TABLATURE("flip-tablature", TGLayout.FLIP_TABLATURE),
		STRING_COLORS("string-colors", TGLayout.STRING_COLORS),
		DRUM_LABELS("drum-labels", TGLayout.DRUM_LABELS),
		SOUNDING_SCORE("sounding-score", TGLayout.SOUNDING_SCORE);

		private final String key;
		private final int flag;

		private Option(String key, int flag) {
			this.key = key;
			this.flag = flag;
		}

		public String getActionName() {
			return "action.view.layout." + this.key;
		}

		public boolean isEnabled(int style) {
			return ((style & this.flag) != 0);
		}
	}

	private final Option option;

	public TGToggleLayoutStyleAction(TGContext context, Option option) {
		super(context, option.getActionName());
		this.option = option;
	}

	@Override
	protected void processAction(TGActionContext context) {
		TGLayout layout = TablatureEditor.getInstance(getContext()).getTablature().getViewLayout();
		layout.setStyle(layout.getStyle() ^ this.option.flag);
	}
}
