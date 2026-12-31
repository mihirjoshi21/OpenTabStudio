// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.graphics.control;

import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGBeatMark;


public class TGBeatSpacing extends TGSpacing {

	/***     POSITIONS ARRAY INDICES     ***/
	public static final int POSITION_ACCENTUATED_EFFECT = 0;
	public static final int POSITION_HEAVY_ACCENTUATED_EFFECT = 1;
	public static final int POSITION_HARMONIC_EFFECT = 2;
	public static final int POSITION_TAPPING_EFFECT = 3;
	public static final int POSITION_SLAPPING_EFFECT = 4;
	public static final int POSITION_POPPING_EFFECT = 5;
	public static final int POSITION_PALM_MUTE_EFFECT = 6;
	public static final int POSITION_LET_RING_EFFECT = 7;
	public static final int POSITION_VIBRATO_EFFECT = 8;
	public static final int POSITION_TRILL_EFFECT = 9;
	public static final int POSITION_FADE_IN_EFFECT = 10;

	private static final int POSITION_FIRST_ARTICULATION = 11;
	private static final int POSITION_FIRST_MARK = POSITION_FIRST_ARTICULATION + TGArticulation.values().length;
	private static final int POSITION_COUNT = POSITION_FIRST_MARK + TGBeatMark.values().length;

	private static final int[] EFFECT_POSITIONS = new int[POSITION_COUNT];
	static {
		for (int i = 0; i < POSITION_COUNT; i++) {
			EFFECT_POSITIONS[i] = i;
		}
	}

	public static int getPosition(TGArticulation articulation) {
		return POSITION_FIRST_ARTICULATION + articulation.ordinal();
	}

	public static int getPosition(TGBeatMark mark) {
		return POSITION_FIRST_MARK + mark.ordinal();
	}

	private static final int[][] POSITIONS = new int[][]{
		/** SCORE **/
		EFFECT_POSITIONS ,
		/** TABLATURE **/
		EFFECT_POSITIONS ,
		/** SCORE | TABLATURE **/
		EFFECT_POSITIONS ,
	};

	public TGBeatSpacing(TGLayout layout, TGTrack track) {
		super(layout, track, POSITIONS, EFFECT_POSITIONS.length );
	}
}
