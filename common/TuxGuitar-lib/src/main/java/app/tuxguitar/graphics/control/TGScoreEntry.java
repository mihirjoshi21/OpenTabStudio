package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.util.TGMusicKeyUtils;

/** finds what is at a position of the score, to edit notes there */
public class TGScoreEntry {

	// TODO: move these clef-specific attributes in a dedicated class representing Clef object
	// first line note: treble -> F4, bass -> A2, tenor -> E3, alto -> G3
	private static final int FIRST_LINE_NOTE_INDEX[] = new int[] {3,5,2,4};
	private static final int FIRST_LINE_NOTE_OCTAVE[] = new int[] {4,2,3,3};

	private TGScoreEntry() {
		super();
	}

	/** note on the first line, it depends on the clef and on its position */
	public static int getFirstLineNoteIndex(TGMeasure measure) {
		return TGMusicKeyUtils.noteIndexAddInterval(FIRST_LINE_NOTE_INDEX[measure.getClef() - 1], -measure.getClefShift());
	}

	public static int getFirstLineNoteOctave(TGMeasure measure) {
		int clef = measure.getClef() - 1;
		return TGMusicKeyUtils.noteOctaveAddInterval(FIRST_LINE_NOTE_INDEX[clef], FIRST_LINE_NOTE_OCTAVE[clef], -measure.getClefShift());
	}

	/** same as getWrittenNoteValue, but score may show the real pitch */
	public static int getNoteValue(TGLayout layout, TGMeasure measure, int noteIndexOffset, boolean natural) {
		return getWrittenNoteValue(measure, noteIndexOffset, natural) - layout.getScoreOffset(measure.getTrack());
	}

	/**
	 * @param noteIndexOffset distance to the first line of the score, in number of notes. Key signature is considered
	 * @param natural false to get the altered note
	 */
	public static int getWrittenNoteValue(TGMeasure measure, int noteIndexOffset, boolean natural) {
		int keySignature = measure.getKeySignature();
		// find note pitch, by comparison with first line note
		int noteIndexFirstLine = getFirstLineNoteIndex(measure);
		int octaveFirstLine = getFirstLineNoteOctave(measure);
		// get selected note index and octave
		int noteIndex = TGMusicKeyUtils.noteIndexAddInterval(noteIndexFirstLine, noteIndexOffset);
		int noteOctave = TGMusicKeyUtils.noteOctaveAddInterval(noteIndexFirstLine, octaveFirstLine, noteIndexOffset);
		// get selected note value, considering alteration and edition mode
		int noteValue = TGMusicKeyUtils.midiNote(noteIndex, noteOctave);
		int noteAlteration = TGMusicKeyUtils.noteIndexAlteration(noteIndex, keySignature);
		if (natural) {
			// normal edition mode, keep note alteration
			if (noteAlteration == TGMusicKeyUtils.SHARP) {
				noteValue++;
			} else if (noteAlteration == TGMusicKeyUtils.FLAT) {
				noteValue--;
			}
		// sharp/flat edition mode: don't consider alteration if present, and add one if absent
		} else if (noteAlteration == TGMusicKeyUtils.NATURAL) {
			if (keySignature <= 7) {
				noteValue++;
			} else {
				noteValue--;
			}
		}
		return noteValue;
	}

	public static boolean isPlayable(TGTrack track, int value) {
		return (value >= track.getString(track.stringCount()).getValue() && value <= track.getString(1).getValue() + track.getMaxFret());
	}

	/** @return value of the note at this position, null if it is out of the score or if the track can't play it */
	public static Integer findNoteValue(TGLayout layout, TGMeasureImpl measure, float y, boolean natural) {
		TGLayout.TrackPosition pos = layout.getTrackPositionAt(y);
		if (pos == null || measure.getTs() == null) {
			return null;
		}
		float lineSpacing = layout.getScoreLineSpacing();
		float topHeight = measure.getTs().getPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES);
		float bottomHeight = (measure.getTs().getPosition(TGTrackSpacing.POSITION_TABLATURE) - measure.getTs().getPosition(TGTrackSpacing.POSITION_SCORE_DOWN_LINES));
		float yFirstLine = (pos.getPosY() + topHeight);
		float yLastLine = (yFirstLine + (lineSpacing * 4));
		if (y < (yFirstLine - topHeight) || y >= (yLastLine + bottomHeight)) {
			return null;
		}
		// distance of selected note to first line note, in number of notes (1 note = lineSpacing/2)
		int value = getNoteValue(layout, measure, Math.round(2 * (yFirstLine - y) / lineSpacing), natural);
		return (isPlayable(measure.getTrack(), value) ? value : null);
	}

	/** @return note of this voice with this value, null if there is not any */
	public static TGNote findNote(TGLayout layout, TGVoice voice, int value) {
		for (TGNote note : voice.getNotes()) {
			if (layout.getSongManager().getMeasureManager().getRealNoteValue(note) == value) {
				return note;
			}
		}
		return null;
	}

	/** @return free string where this note is the nearest to the nut, null if there is not any */
	public static TGString findBestString(TGTrack track, TGVoice voice, int value) {
		int minFret = -1;
		TGString stringForValue = null;
		for (int number = 1; number <= track.stringCount(); number++) {
			TGString string = track.getString(number);
			boolean used = false;
			for (TGNote note : voice.getNotes()) {
				used |= (note.getString() == string.getNumber());
			}
			int fret = value - string.getValue();
			if (!used && fret >= 0 && (minFret < 0 || fret < minFret)) {
				stringForValue = string;
				minFret = fret;
			}
		}
		return stringForValue;
	}

	/** @param duration duration of the notes to add: a rest can be shared */
	public static TGVoiceImpl findBestVoice(TGLayout layout, TGMeasureImpl measure, float x, int voiceIndex, TGDuration duration) {
		float posX = measure.getHeaderImpl().getLeftSpacing(layout) + measure.getPosX();
		float bestDiff = -1;
		TGVoiceImpl bestVoice = null;
		for (TGBeat measureBeat : measure.getBeats()) {
			TGBeatImpl beat = (TGBeatImpl) measureBeat;
			TGVoiceImpl voice = beat.getVoiceImpl(voiceIndex);
			if (!voice.isEmpty()) {
				float x1 = (beat.getPosX() + beat.getSpacing(layout));
				float x2 = (x1 + voice.getWidth());
				float increment = voice.getWidth();
				if (voice.isRestVoice()) {
					increment = (duration.getTime() * voice.getWidth() / voice.getDuration().getTime());
				}
				for (float beatX = x1; beatX < x2; beatX += increment) {
					float diff = Math.abs(x - (posX + beatX));
					if (bestDiff == -1 || diff < bestDiff) {
						bestVoice = voice;
						bestDiff = diff;
					}
				}
			}
		}
		if (bestVoice == null) {
			TGBeat beat = layout.getSongManager().getMeasureManager().getFirstBeat(measure.getBeats());
			if (beat != null) {
				bestVoice = (TGVoiceImpl) beat.getVoice(voiceIndex);
			}
		}
		return bestVoice;
	}

	/** @return tick of this position, it may be inside of the beat */
	public static long findStart(TGLayout layout, TGVoiceImpl voice, float x) {
		if (voice.isEmpty()) {
			return voice.getBeat().getStart();
		}
		TGMeasureImpl measure = voice.getBeatImpl().getMeasureImpl();

		long beatStart = voice.getBeat().getStart();
		float beatX = (measure.getHeaderImpl().getLeftSpacing(layout) + measure.getPosX() + voice.getBeatImpl().getPosX() + voice.getBeatImpl().getSpacing(layout));
		if (x > beatX) {
			long beatLength = voice.getDuration().getTime();
			long beatEnd = (beatStart + beatLength);

			return Math.min((beatStart + (Math.round(x - beatX) * beatLength / Math.round(voice.getWidth()))), (beatEnd - 1));
		}
		return beatStart;
	}
}
