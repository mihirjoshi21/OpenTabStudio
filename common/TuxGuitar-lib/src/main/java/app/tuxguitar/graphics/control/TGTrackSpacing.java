// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.graphics.control;


import app.tuxguitar.song.models.TGTrack;

public class TGTrackSpacing extends TGSpacing {

	/***     POSITIONS ARRAY INDICES     ***/
	public static final int POSITION_TOP = 0;
	public static final int POSITION_LOOP_MARKER = 1;
	public static final int POSITION_MARKER = 2;
	public static final int POSITION_TEXT = 3;
	public static final int POSITION_BUFFER_SEPARATOR = 4;
	public static final int POSITION_REPEAT_ENDING = 5;
	public static final int POSITION_CHORD = 6;
	public static final int POSITION_SCORE_UP_LINES = 7;
	public static final int POSITION_SCORE_MIDDLE_LINES = 8;
	public static final int POSITION_SCORE_DOWN_LINES = 9;
	public static final int POSITION_DIVISION_TYPE_1 = 10;
	public static final int POSITION_DIVISION_TYPE_2 = 11;
	public static final int POSITION_EFFECTS = 12;
	public static final int POSITION_PICK_STROKES = 13;
	public static final int POSITION_TABLATURE_TOP_SEPARATOR = 14;
	public static final int POSITION_TABLATURE = 15;
	public static final int POSITION_LYRIC = 16;
	public static final int POSITION_BOTTOM = 17;
	public static final int POSITION_BEND = 18;

	public static final int POSITION_DIRECTION = 19;
	public static final int POSITION_OTTAVA = 20;
	public static final int POSITION_SLUR = 21;
	public static final int POSITION_DYNAMIC = 22;
	public static final int POSITION_PEDAL = 23;
	public static final int POSITION_PALM_MUTE = 24;
	public static final int POSITION_LET_RING = 25;
	public static final int POSITION_LEFT_FINGERING = 26;
	public static final int POSITION_RIGHT_FINGERING = 27;
	public static final int POSITION_NUMBERED = 28;

	private static final int POSITION_COUNT = 29;

	/** for each display mode, elements from top to bottom. Elements which are not displayed are not listed **/
	private static final int[][] POSITIONS = new int[][]{
		/** SCORE **/
		indexes(
				POSITION_TOP,
				POSITION_LOOP_MARKER,
				POSITION_MARKER,
				POSITION_DIRECTION,
				POSITION_TEXT,
				POSITION_BUFFER_SEPARATOR,
				POSITION_REPEAT_ENDING,
				POSITION_CHORD,
				POSITION_OTTAVA,
				POSITION_EFFECTS,
				POSITION_PALM_MUTE,
				POSITION_LET_RING,
				POSITION_LEFT_FINGERING,
				POSITION_RIGHT_FINGERING,
				POSITION_PICK_STROKES,
				POSITION_DIVISION_TYPE_1,
				POSITION_BEND,
				POSITION_SLUR,
				POSITION_SCORE_UP_LINES,
				POSITION_SCORE_MIDDLE_LINES,
				POSITION_SCORE_DOWN_LINES,
				POSITION_DIVISION_TYPE_2,
				POSITION_DYNAMIC,
				POSITION_PEDAL,
				POSITION_NUMBERED,
				POSITION_TABLATURE_TOP_SEPARATOR,
				POSITION_TABLATURE,
				POSITION_LYRIC,
				POSITION_BOTTOM
			),

		/** TABLATURE **/
		indexes(
				POSITION_TOP,
				POSITION_LOOP_MARKER,
				POSITION_MARKER,
				POSITION_DIRECTION,
				POSITION_TEXT,
				POSITION_BUFFER_SEPARATOR,
				POSITION_REPEAT_ENDING,
				POSITION_CHORD,
				POSITION_OTTAVA,
				POSITION_EFFECTS,
				POSITION_PALM_MUTE,
				POSITION_LET_RING,
				POSITION_LEFT_FINGERING,
				POSITION_RIGHT_FINGERING,
				POSITION_PICK_STROKES,
				POSITION_DIVISION_TYPE_1,
				POSITION_BEND,
				POSITION_SLUR,
				POSITION_NUMBERED,
				POSITION_TABLATURE_TOP_SEPARATOR,
				POSITION_TABLATURE,
				POSITION_DIVISION_TYPE_2,
				POSITION_DYNAMIC,
				POSITION_PEDAL,
				POSITION_LYRIC,
				POSITION_BOTTOM,
				POSITION_SCORE_UP_LINES,
				POSITION_SCORE_MIDDLE_LINES,
				POSITION_SCORE_DOWN_LINES
			),

		/** SCORE | TABLATURE **/
		indexes(
				POSITION_TOP,
				POSITION_LOOP_MARKER,
				POSITION_MARKER,
				POSITION_DIRECTION,
				POSITION_TEXT,
				POSITION_BUFFER_SEPARATOR,
				POSITION_REPEAT_ENDING,
				POSITION_CHORD,
				POSITION_OTTAVA,
				POSITION_DIVISION_TYPE_1,
				POSITION_SLUR,
				POSITION_SCORE_UP_LINES,
				POSITION_SCORE_MIDDLE_LINES,
				POSITION_SCORE_DOWN_LINES,
				POSITION_DIVISION_TYPE_2,
				POSITION_DYNAMIC,
				POSITION_EFFECTS,
				POSITION_PALM_MUTE,
				POSITION_LET_RING,
				POSITION_LEFT_FINGERING,
				POSITION_RIGHT_FINGERING,
				POSITION_PICK_STROKES,
				POSITION_BEND,
				POSITION_NUMBERED,
				POSITION_TABLATURE_TOP_SEPARATOR,
				POSITION_TABLATURE,
				POSITION_PEDAL,
				POSITION_LYRIC,
				POSITION_BOTTOM
			),
	};

	/** from ordered list of elements, to rank of each element **/
	private static int[] indexes(int... elements) {
		int[] indexes = new int[POSITION_COUNT];
		java.util.Arrays.fill(indexes, -1);
		for (int i = 0; i < elements.length; i++) {
			indexes[elements[i]] = i;
		}
		return indexes;
	}

	public TGTrackSpacing(TGLayout layout, TGTrack track){
		super(layout, track, POSITIONS , POSITION_COUNT);
	}
}
