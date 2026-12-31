package app.tuxguitar.app.action.impl.transport;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.app.document.TGDocument;
import app.tuxguitar.app.document.TGDocumentListManager;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.base.MidiPlayerMode;
import app.tuxguitar.util.TGBeatRange;
import app.tuxguitar.util.TGContext;

/** play in a loop: measures of the selection if there is one, else the whole song */
public class TGTransportToggleLoopAction extends TGActionBase {

	public static final String NAME = "action.transport.toggle-loop";

	public TGTransportToggleLoopAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context){
		MidiPlayer midiPlayer = MidiPlayer.getInstance(getContext());
		MidiPlayerMode mode = new MidiPlayerMode();
		mode.copyFrom(midiPlayer.getMode());
		mode.setLoop(!mode.isLoop());
		mode.setLoopSHeader(-1);
		mode.setLoopEHeader(-1);
		if (mode.isLoop()) {
			TGBeatRange beats = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT_RANGE);
			if (Boolean.TRUE.equals(context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_SELECTION_IS_ACTIVE)) && beats != null && !beats.isEmpty()) {
				mode.setLoopSHeader(beats.firstMeasure().getNumber());
				mode.setLoopEHeader(beats.lastMeasure().getNumber());
			}
		} else {
			// speed trainer always plays in a loop
			mode.setType(MidiPlayerMode.TYPE_SIMPLE);
		}
		apply(getContext(), mode);
	}

	/** change mode of the player, and of the current document */
	static void apply(TGContext context, MidiPlayerMode mode) {
		MidiPlayer midiPlayer = MidiPlayer.getInstance(context);
		midiPlayer.getMode().copyFrom(mode);
		TGDocument document = TGDocumentListManager.getInstance(context).findCurrentDocument();
		if (document != null) {
			document.setMidiPlayerMode(mode);
		}
		midiPlayer.refresh();
	}
}
