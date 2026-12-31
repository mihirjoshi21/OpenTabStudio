package app.tuxguitar.graphics.control;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.ui.resource.UIPainter;

/**
 * Paints one measure with numbered notation (Jianpu). Notes of all voices are shown together, with the rhythm of the first voice.
 */
public class TGNumberedNotationPainter {

	private static final float LABEL_HEIGHT = 11f;
	private static final float LABEL_MARGIN = 12f;
	private static final float NOTE_HEIGHT = 16f;
	private static final float RHYTHM_HEIGHT = 14f;
	private static final float UNDERLINE_SPACING = 2.5f;

	private final TGLayout layout;
	private final TGMeasureImpl measure;
	private final float scale;

	public TGNumberedNotationPainter(TGLayout layout, TGMeasureImpl measure) {
		this.layout = layout;
		this.measure = measure;
		this.scale = layout.getScale();
	}

	public static boolean isEnabled(TGLayout layout) {
		return ((layout.getStyle() & TGLayout.DISPLAY_NUMBERED) != 0);
	}

	public float getHeight() {
		int count = 1;
		for (TGBeat beat : this.measure.getBeats()) {
			count = Math.max(count, getNotes(beat).size());
		}
		return (LABEL_HEIGHT + count * NOTE_HEIGHT + RHYTHM_HEIGHT) * this.scale;
	}

	/** highest note first */
	private List<TGNote> getNotes(TGBeat beat) {
		List<TGNote> notes = new ArrayList<TGNote>();
		for (int v = 0; v < beat.countVoices(); v++) {
			notes.addAll(beat.getVoice(v).getNotes());
		}
		Collections.sort(notes, new Comparator<TGNote>() {
			public int compare(TGNote note1, TGNote note2) {
				return Integer.compare(getPitch(note2), getPitch(note1));
			}
		});
		return notes;
	}

	private int getPitch(TGNote note) {
		return this.layout.getSongManager().getMeasureManager().getRealNoteValue(note);
	}

	/** voice which gives the rhythm */
	private static TGVoiceImpl getVoice(TGBeat beat) {
		for (int v = 0; v < beat.countVoices(); v++) {
			if (!beat.getVoice(v).isEmpty()) {
				return (TGVoiceImpl) beat.getVoice(v);
			}
		}
		return null;
	}

	/** @param x left of the first beat. measureX, measureEnd: position of bar lines. y: top of the row. height: size of the row, which can be larger than the one of this measure */
	public void paint(UIPainter painter, float x, float measureX, float measureEnd, float y, float height) {
		this.setStyle(painter);
		TGMeasureImpl previous = (this.layout.isFirstMeasure(this.measure) ? null : (TGMeasureImpl) this.layout.getSongManager().getTrackManager().getPrevMeasure(this.measure));
		boolean percussion = this.measure.getTrack().isPercussion();
		if (!percussion && (previous == null || previous.getKeySignature() != this.measure.getKeySignature())) {
			painter.setFont(this.layout.getResources().getDefaultFont());
			painter.drawString(TGNumberedNote.getKeyLabel(this.measure.getKeySignature()), measureX + LABEL_MARGIN * this.scale, y + LABEL_HEIGHT / 2f * this.scale + painter.getFMMiddleLine());
			this.setStyle(painter);
		}
		float bottom = y + height - RHYTHM_HEIGHT * this.scale;	// bottom of the lowest note
		int count = this.measure.countBeats();
		for (int i = 0; i < count; i++) {
			TGBeatImpl beat = (TGBeatImpl) this.measure.getBeat(i);
			TGVoiceImpl voice = getVoice(beat);
			if (voice != null) {
				TGBeatImpl next = this.findNext(i, voice.getIndex());
				float beatX = x + beat.getPosX() + beat.getSpacing(this.layout) + 4f * this.scale;
				float nextX = (next != null ? x + next.getPosX() + next.getSpacing(this.layout) + 4f * this.scale : measureEnd);
				this.paintBeat(painter, beat, voice, next, beatX, nextX, bottom, percussion);
			}
		}
		painter.setLineWidth(this.layout.getLineWidth(0));
		painter.initPath();
		painter.setAntialias(false);
		painter.moveTo(measureEnd, bottom - NOTE_HEIGHT * this.scale);
		painter.lineTo(measureEnd, bottom);
		painter.closePath();
		painter.setAntialias(true);
	}

	private TGBeatImpl findNext(int index, int voice) {
		for (int i = index + 1; i < this.measure.countBeats(); i++) {
			if (!this.measure.getBeat(i).getVoice(voice).isEmpty()) {
				return (TGBeatImpl) this.measure.getBeat(i);
			}
		}
		return null;
	}

	private void setStyle(UIPainter painter) {
		this.layout.setTextStyle(painter);
		painter.setBackground(this.layout.getDarkColor(this.layout.getResources().getForegroundColor()));
	}

	private void paintBeat(UIPainter painter, TGBeatImpl beat, TGVoiceImpl voice, TGBeatImpl next, float x, float nextX, float bottom, boolean percussion) {
		List<TGNote> notes = this.getNotes(beat);
		int dashes = TGNumberedNote.countDashes(voice.getDuration());
		if (notes.isEmpty()) {
			for (int i = 0; i <= dashes; i++) {
				this.paintText(painter, "0", x + i * (nextX - x) / (dashes + 1), bottom - NOTE_HEIGHT / 2f * this.scale);
			}
		} else {
			for (int i = 0; i < notes.size(); i++) {
				float y = bottom - (notes.size() - i - 0.5f) * NOTE_HEIGHT * this.scale;
				this.paintNote(painter, (TGNoteImpl) notes.get(i), x, y, percussion);
				if (i == 0 && notes.get(i).isTiedNote()) {
					this.paintTie(painter, x, y - 9f * this.scale);
				}
			}
			for (int i = 1; i <= dashes; i++) {
				float dashX = x + i * (nextX - x) / (dashes + 1);
				this.paintLine(painter, dashX - 3f * this.scale, dashX + 3f * this.scale, bottom - NOTE_HEIGHT / 2f * this.scale);
			}
		}
		for (int i = 0; i < TGNumberedNote.countDots(voice.getDuration()); i++) {
			this.paintDot(painter, x + (dashes > 0 ? dashes * (nextX - x) / (dashes + 1) : 0) + (6f + 3f * i) * this.scale, bottom - NOTE_HEIGHT / 2f * this.scale);
		}

		// beamed notes have a common line
		int lines = TGNumberedNote.countUnderlines(voice.getDuration());
		TGVoiceImpl nextVoice = (next != null ? next.getVoiceImpl(voice.getIndex()) : null);
		boolean joined = (nextVoice != null && this.measure.canJoin(this.layout.getSongManager(), voice, nextVoice));
		for (int i = 0; i < lines; i++) {
			float right = (joined && i < TGNumberedNote.countUnderlines(nextVoice.getDuration()) ? nextX : x) + 3.5f * this.scale;
			this.paintLine(painter, x - 3.5f * this.scale, right, bottom + i * UNDERLINE_SPACING * this.scale);
		}
		if (!voice.getDuration().getDivision().isEqual(TGDivisionType.NORMAL)) {
			painter.setFont(this.layout.getResources().getGraceFont());
			this.paintText(painter, voice.getDuration().getDivision().getEnters() + (voice.getDuration().isNested() ? ":" + voice.getDuration().getNestedDivision().getEnters() : ""), x, bottom + 11f * this.scale);
			this.setStyle(painter);
		}
	}

	private void paintNote(UIPainter painter, TGNoteImpl note, float x, float y, boolean percussion) {
		if (percussion || note.getEffect().isDeadNote()) {
			this.paintText(painter, "X", x, y);
			return;
		}
		TGNumberedNote number = new TGNumberedNote(this.getPitch(note), this.measure.getKeySignature(), this.measure.getClef(), note.isAltEnharmonic());
		String label = String.valueOf(number.getDegree());
		this.paintText(painter, label, x, y);
		if (number.getAccidental() != 0) {
			String accidental = (number.getAccidental() > 0 ? "#" : "b");
			float width = painter.getFMWidth(label);
			painter.setFont(this.layout.getResources().getGraceFont());
			painter.drawString(accidental, x - width / 2f - painter.getFMWidth(accidental), y - 3f * this.scale + painter.getFMMiddleLine());
			this.setStyle(painter);
		}
		for (int i = 0; i < Math.min(2, Math.abs(number.getOctave())); i++) {
			this.paintDot(painter, x, y + (number.getOctave() > 0 ? -1 : 1) * (5.5f + 2f * i) * this.scale);
		}
	}

	private void paintText(UIPainter painter, String text, float x, float y) {
		painter.drawString(text, x - painter.getFMWidth(text) / 2f, y + painter.getFMMiddleLine());
	}

	private void paintDot(UIPainter painter, float x, float y) {
		painter.initPath(UIPainter.PATH_FILL);
		painter.addCircle(x, y, 1.8f * this.scale);
		painter.closePath();
	}

	private void paintLine(UIPainter painter, float x1, float x2, float y) {
		painter.initPath(UIPainter.PATH_FILL);
		painter.addRectangle(x1, y, x2 - x1, Math.max(1f, 0.8f * this.scale));
		painter.closePath();
	}

	private void paintTie(UIPainter painter, float x, float y) {
		painter.setLineWidth(this.layout.getLineWidth(0));
		painter.initPath();
		painter.moveTo(x - 14f * this.scale, y + 2f * this.scale);
		painter.cubicTo(x - 11f * this.scale, y - 1f * this.scale, x - 3f * this.scale, y - 1f * this.scale, x, y + 2f * this.scale);
		painter.closePath();
	}
}
