package app.tuxguitar.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.tuxguitar.action.TGActionContext;
import app.tuxguitar.action.TGActionManager;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionBase;
import app.tuxguitar.editor.action.note.TGInsertPitchesAction;
import app.tuxguitar.editor.action.notation.TGToggleArticulationAction;
import app.tuxguitar.editor.action.notation.TGToggleBeatMarkAction;
import app.tuxguitar.editor.action.notation.TGToggleCautionaryAccidentalAction;
import app.tuxguitar.editor.action.notation.TGToggleDirectionAction;
import app.tuxguitar.editor.action.notation.TGToggleFingeringAction;
import app.tuxguitar.editor.action.notation.TGToggleSpanAction;
import app.tuxguitar.editor.action.track.TGChangeTrackTuningAction;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.util.TGBeatRange;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGNoteRange;

public class TestNotationActions {

	private TGContext context;
	private TGActionContext actionContext;
	private TGMeasure measure;
	private TGBeat[] beats;
	private TGNote[] notes;

	@BeforeEach
	public void init() {
		TGSongManager songManager = new TGSongManager(new TGFactory());
		TGSong song = songManager.newSong();
		this.context = new TGContext();
		this.measure = song.getTrack(0).getMeasure(0);
		while (this.measure.countBeats() > 0) {
			this.measure.removeBeat(this.measure.getBeat(0));
		}
		this.beats = new TGBeat[3];
		this.notes = new TGNote[3];
		for (int i = 0; i < 3; i++) {
			this.beats[i] = songManager.getFactory().newBeat();
			this.beats[i].setStart(this.measure.getStart() + i * 960);
			this.beats[i].getVoice(0).setEmpty(false);
			this.notes[i] = songManager.getFactory().newNote();
			this.notes[i].setString(1);
			this.beats[i].getVoice(0).addNote(this.notes[i]);
			this.measure.addBeat(this.beats[i]);
		}
		songManager.updatePreciseStart(song);
		this.actionContext = new TGActionContext() {
		};
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG_MANAGER, songManager);
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG, song);
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_TRACK, song.getTrack(0));
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_HEADER, this.measure.getHeader());
		this.select(0, 1);
	}

	private void select(Integer... indexes) {
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_NOTE_RANGE, new TGNoteRange(Arrays.asList(Arrays.stream(indexes).map(i -> notes[i]).toArray(TGNote[]::new))));
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT_RANGE, new TGBeatRange(Arrays.asList(Arrays.stream(indexes).map(i -> beats[i]).toArray(TGBeat[]::new))));
	}

	private void run(TGActionBase action) {
		TGActionManager manager = TGActionManager.getInstance(this.context);
		manager.mapAction(action.getName(), action);
		manager.execute(action.getName(), this.actionContext);
	}

	@Test
	public void testEveryArticulation() {
		for (TGArticulation articulation : TGArticulation.values()) {
			this.notes[0].getEffect().setArticulation(articulation, true);
			// mixed selection: set everywhere
			this.run(new TGToggleArticulationAction(this.context, articulation));
			assertTrue(this.notes[0].getEffect().hasArticulation(articulation));
			assertTrue(this.notes[1].getEffect().hasArticulation(articulation));
			assertFalse(this.notes[2].getEffect().hasArticulation(articulation));
			this.run(new TGToggleArticulationAction(this.context, articulation));
			assertFalse(this.notes[0].getEffect().hasArticulation(articulation));
			assertFalse(this.notes[1].getEffect().hasArticulation(articulation));
		}
	}

	@Test
	public void testEveryBeatMark() {
		for (TGBeatMark mark : TGBeatMark.values()) {
			this.run(new TGToggleBeatMarkAction(this.context, mark));
			assertTrue(this.beats[0].hasMark(mark));
			assertTrue(this.beats[1].hasMark(mark));
			assertFalse(this.beats[2].hasMark(mark));
			this.run(new TGToggleBeatMarkAction(this.context, mark));
			assertFalse(this.beats[0].hasMark(mark));
		}
	}

	@Test
	public void testEverySpan() {
		for (TGSpan span : TGSpan.values()) {
			this.run(new TGToggleSpanAction(this.context, span));
			assertTrue(this.beats[0].isSpanStart(span));
			assertTrue(this.beats[1].isInSpan(span));
			assertFalse(this.beats[1].isSpanStart(span));
			assertFalse(this.beats[2].isInSpan(span));
			this.run(new TGToggleSpanAction(this.context, span));
			assertFalse(this.beats[0].isInSpan(span));
			assertFalse(this.beats[1].isInSpan(span));
		}
	}

	@Test
	public void testEveryFinger() {
		this.select(1);
		for (TGFingering finger : TGFingering.values()) {
			this.run(new TGToggleFingeringAction(this.context, finger));
			assertEquals(finger, this.notes[1].getFinger(finger.isLeftHand()));
			assertNull(this.notes[1].getFinger(!finger.isLeftHand()));
			this.run(new TGToggleFingeringAction(this.context, finger));
			assertNull(this.notes[1].getFinger(finger.isLeftHand()));
		}
	}

	@Test
	public void testEveryDirection() {
		for (TGDirection direction : TGDirection.values()) {
			this.run(new TGToggleDirectionAction(this.context, direction));
			assertTrue(this.measure.getHeader().hasDirection(direction));
			this.run(new TGToggleDirectionAction(this.context, direction));
			assertFalse(this.measure.getHeader().hasDirection(direction));
		}
	}

	@Test
	public void testCautionaryAccidental() {
		this.run(new TGToggleCautionaryAccidentalAction(this.context));
		assertTrue(this.notes[0].isCautionaryAccidental());
		assertFalse(this.notes[2].isCautionaryAccidental());
	}

	@Test
	public void testCapo() {
		this.actionContext.setAttribute(TGChangeTrackTuningAction.ATTRIBUTE_CAPO, 3);
		this.run(new TGChangeTrackTuningAction(this.context));
		assertEquals(3, this.measure.getTrack().getCapo());
		assertEquals(0, this.notes[0].getValue());
	}

	@Test
	public void testEmptySelection() {
		this.select();
		this.run(new TGToggleSpanAction(this.context, TGSpan.SLUR));
		this.run(new TGToggleArticulationAction(this.context, TGArticulation.TURN));
		assertFalse(this.beats[0].isInSpan(TGSpan.SLUR));
		assertTrue(this.notes[0].getEffect().getArticulations().isEmpty());
	}

	private String insert(int beat, int[] pitches, int[] strings) {
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_MEASURE, this.measure);
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_BEAT, this.beats[beat]);
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_VOICE, this.beats[beat].getVoice(0));
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_DURATION, new TGFactory().newDuration());
		this.actionContext.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_VELOCITY, 95);
		this.actionContext.setAttribute(TGInsertPitchesAction.ATTRIBUTE_PITCHES, pitches);
		this.actionContext.setAttribute(TGInsertPitchesAction.ATTRIBUTE_STRINGS, strings);
		this.run(new TGInsertPitchesAction(this.context));
		TreeSet<String> notes = new TreeSet<String>();
		for (TGNote note : this.beats[beat].getVoice(0).getNotes()) {
			notes.add(note.getString() + ":" + note.getValue());
		}
		return notes.toString();
	}

	@Test
	public void testInsertPitches() {
		// open C chord replaces former note
		assertEquals("[1:0, 2:1, 3:0, 4:2, 5:3]", this.insert(0, new int[] {48, 52, 55, 60, 64}, null));
		// two keys which can only be played on the last string: one is lost, the other one is kept
		assertEquals(1, this.insert(0, new int[] {41, 40}, null).split(",").length);
		// nothing can be played: nothing is changed
		String before = this.insert(0, new int[] {64}, null);
		assertEquals(before, this.insert(0, new int[] {12}, null));
	}

	@Test
	public void testInsertPitchesNearPreviousNotes() {
		this.notes[0].setValue(12);
		assertEquals("[2:12]", this.insert(1, new int[] {71}, null));
		this.notes[0].setValue(5);
		assertEquals("[1:7]", this.insert(1, new int[] {71}, null));
	}

	@Test
	public void testInsertPitchesOnKnownStrings() {
		assertEquals("[2:5, 3:9]", this.insert(0, new int[] {64, 64}, new int[] {2, 3}));
		// this string is too high for this note
		assertEquals("[6:0]", this.insert(0, new int[] {40}, new int[] {1}));
	}

	@Test
	public void testInsertPitchesWithCapo() {
		this.measure.getTrack().setCapo(2);
		assertEquals("[1:0]", this.insert(0, new int[] {66}, null));
	}
}
