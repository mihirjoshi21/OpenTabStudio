package app.tuxguitar.editor.action.composition;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationList;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

/** adds, replaces or removes a change of tempo, volume or pan in a measure */
public class TGSetAutomationAction extends TGActionBase {

	public static final String NAME = "action.composition.set-automation";

	public static final String ATTRIBUTE_AUTOMATION = "automation";
	public static final String ATTRIBUTE_REMOVE = "remove";

	public TGSetAutomationAction(TGContext context) {
		super(context, NAME);
	}

	protected void processAction(TGActionContext context) {
		TGMeasure measure = context.getAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE);
		TGAutomation automation = context.getAttribute(ATTRIBUTE_AUTOMATION);
		boolean remove = Boolean.TRUE.equals(context.getAttribute(ATTRIBUTE_REMOVE));

		if (automation.getType() == TGAutomationType.TEMPO) {
			this.setTempo(measure.getTrack().getSong(), measure.getHeader(), automation, remove);
		} else if (remove) {
			measure.getAutomations().remove(automation.getType(), automation.getPosition());
		} else {
			measure.getAutomations().add(automation);
		}
	}

	private void setTempo(TGSong song, TGMeasureHeader header, TGAutomation automation, boolean remove) {
		TGAutomationList automations = header.getAutomations();
		double before = header.getEndTempoValue();
		if (remove) {
			automations.remove(automation.getType(), automation.getPosition());
		} else {
			if (automation.getPosition() == 0) {
				if (Math.abs(header.getTempo().getPreciseQuarterValue() - automation.getValue()) > 0.001) {
					header.getTempo().setQuarterValue(automation.getValue());
				}
			}
			if (automation.getPosition() > 0 || automation.isGradual()) {
				automations.add(automation);
			} else {
				automations.remove(automation.getType(), 0);
			}
		}
		// new tempo goes on in following measures, until next change
		double after = header.getEndTempoValue();
		if (Math.abs(before - after) > 0.001) {
			for (int i = header.getNumber(); i < song.countMeasureHeaders(); i++) {
				TGMeasureHeader next = song.getMeasureHeader(i);
				if (Math.abs(next.getTempo().getPreciseQuarterValue() - before) > 0.001) {
					break;
				}
				next.getTempo().setQuarterValue(after);
				if (next.getEndTempoValue() != after) {
					break;
				}
			}
		}
	}
}
