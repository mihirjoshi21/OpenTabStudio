package app.tuxguitar.app.view.menu.impl;

import java.util.function.Predicate;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.view.component.tab.Caret;
import app.tuxguitar.app.view.component.tab.Tablature;
import app.tuxguitar.app.view.menu.TGMenuItem;
import app.tuxguitar.editor.action.notation.TGToggleArticulationAction;
import app.tuxguitar.editor.action.notation.TGToggleBeatMarkAction;
import app.tuxguitar.editor.action.notation.TGToggleCautionaryAccidentalAction;
import app.tuxguitar.editor.action.notation.TGToggleFingeringAction;
import app.tuxguitar.editor.action.notation.TGToggleSpanAction;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.ui.menu.UIMenu;
import app.tuxguitar.ui.menu.UIMenuCheckableItem;
import app.tuxguitar.util.TGNoteRange;

/**
 * Notation symbols, in beat menu
 */
public class NotationMenuItem extends TGMenuItem {

	private final UIMenu parent;
	private TGToggleMenu articulations;
	private TGToggleMenu marks;
	private TGToggleMenu spans;
	private TGToggleMenu fingering;
	private UIMenuCheckableItem cautionaryAccidental;

	public NotationMenuItem(UIMenu parent) {
		this.parent = parent;
	}

	public void showItems() {
		this.articulations = new TGToggleMenu(this.parent, "notation.articulations");
		for (TGArticulation articulation : TGArticulation.values()) {
			this.articulations.add(TGToggleArticulationAction.getActionName(articulation), () -> testNote(n -> n.getEffect().hasArticulation(articulation)));
		}
		this.marks = new TGToggleMenu(this.parent, "notation.marks");
		for (TGBeatMark mark : TGBeatMark.values()) {
			this.marks.add(TGToggleBeatMarkAction.getActionName(mark), () -> testBeat(b -> b.hasMark(mark)));
		}
		this.spans = new TGToggleMenu(this.parent, "notation.spans");
		for (TGSpan span : TGSpan.values()) {
			this.spans.add(TGToggleSpanAction.getActionName(span), () -> testBeat(b -> b.isInSpan(span)));
		}
		this.fingering = new TGToggleMenu(this.parent, "notation.fingering");
		for (TGFingering finger : TGFingering.values()) {
			if (finger == TGFingering.RIGHT_THUMB) {
				this.fingering.addSeparator();
			}
			this.fingering.add(TGToggleFingeringAction.getActionName(finger), () -> testNote(n -> n.getFinger(finger.isLeftHand()) == finger));
		}
		this.cautionaryAccidental = this.parent.createCheckItem();
		this.cautionaryAccidental.addSelectionListener(this.createActionProcessor(TGToggleCautionaryAccidentalAction.NAME));

		this.loadProperties();
	}

	public void update() {
		Tablature tablature = TuxGuitar.getInstance().getTablatureEditor().getTablature();
		boolean running = TuxGuitar.getInstance().getPlayer().isRunning();
		boolean percussion = getCaret().getTrack().isPercussion();
		TGNoteRange noteRange = tablature.getCurrentNoteRange();
		boolean noteSelected = (noteRange != null && !noteRange.isEmpty());

		this.articulations.update();
		this.articulations.setEnabled(!running && noteSelected && !percussion);
		this.marks.update();
		this.marks.setEnabled(!running);
		this.spans.update();
		this.spans.setEnabled(!running);
		this.fingering.update();
		this.fingering.setEnabled(!running && noteSelected);
		this.cautionaryAccidental.setChecked(testNote(TGNote::isCautionaryAccidental));
		this.cautionaryAccidental.setEnabled(!running && noteSelected && !percussion);
	}

	public void loadProperties() {
		this.articulations.loadProperties();
		this.marks.loadProperties();
		this.spans.loadProperties();
		this.fingering.loadProperties();
		setMenuItemTextAndAccelerator(this.cautionaryAccidental, TGToggleCautionaryAccidentalAction.NAME, TGToggleCautionaryAccidentalAction.NAME);
	}

	private Caret getCaret() {
		return TuxGuitar.getInstance().getTablatureEditor().getTablature().getCaret();
	}

	private boolean testNote(Predicate<TGNote> condition) {
		TGNote note = getCaret().getSelectedNote();
		return (note != null && condition.test(note));
	}

	private boolean testBeat(Predicate<TGBeat> condition) {
		TGBeat beat = getCaret().getSelectedBeat();
		return (beat != null && condition.test(beat));
	}
}
