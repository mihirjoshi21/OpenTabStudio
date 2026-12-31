// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.graphics.control;

import java.util.Iterator;
import java.util.List;

import app.tuxguitar.graphics.control.painters.TGKeySignaturePainter;
import app.tuxguitar.graphics.control.painters.TGNotePainter;
import app.tuxguitar.graphics.control.painters.TGNumberPainter;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.ui.resource.UIColor;
import app.tuxguitar.ui.resource.UIInset;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.resource.UIRectangle;
import app.tuxguitar.util.TGMusicKeyUtils;
import app.tuxguitar.song.models.effects.TGEffectBend;

public class TGNoteImpl extends TGNote {
	private float tabPosY;

	private float scorePosY;

	private int accidental;
	private boolean accidentalInParentheses;

	public TGNoteImpl(TGFactory factory) {
		super(factory);
	}

	public void update(TGLayout layout) {
		this.accidental = TGMusicKeyUtils.NONE;
		this.accidentalInParentheses = false;
		if(!getMeasureImpl().getTrack().isPercussion() && !this.getEffect().isDeadNote() && !this.getVoice().getBeat().hasMark(TGBeatMark.SLASH)) {
			this.accidental = getMeasureImpl().getNoteAccidental( layout.getScoreNoteValue(this), this.isAltEnharmonic() );
			this.accidentalInParentheses = (this.isCautionaryAccidental() && this.accidental == TGMusicKeyUtils.NONE);
			if (this.accidentalInParentheses) {
				this.accidental = getCurrentAlteration(layout);
			}
		}

		this.tabPosY = layout.getStringPosY(getMeasureImpl().getTrack(), getString());
		this.scorePosY = getVoiceImpl().getBeatGroup().getY1(layout,this);
	}

	// alteration of note, even if it is implicit
	private int getCurrentAlteration(TGLayout layout) {
		int value = layout.getScoreNoteValue(this);
		int keySignature = getMeasureImpl().getKeySignature();
		int alteration = TGMusicKeyUtils.noteAccidental(value, keySignature, this.isAltEnharmonic());
		if (alteration == TGMusicKeyUtils.NONE) {
			alteration = TGMusicKeyUtils.noteIndexAlteration(TGMusicKeyUtils.noteIndex(value, keySignature, this.isAltEnharmonic()), keySignature);
		}
		return alteration;
	}

	public int getDisplayedAccidental() {
		return this.accidental;
	}

	public boolean isAccidentalInParentheses() {
		return this.accidentalInParentheses;
	}

	public void paint(TGLayout layout,UIPainter painter, float fromX, float fromY) {
		float spacing = getBeatImpl().getSpacing(layout);
		// fromX,fromY = top-left corner of drawing zone in current measure
		// this leaves some space on the left (with respect to the measure bar)

		paintScoreNote(layout, painter, fromX, fromY + getPaintPosition(TGTrackSpacing.POSITION_SCORE_MIDDLE_LINES),spacing);
		if(!layout.isPlayModeEnabled()){
			paintOfflineEffects(layout, painter,fromX,fromY, spacing);
		}
		paintTablatureNote(layout, painter, fromX, fromY, spacing);
	}

	private void paintOfflineEffects(TGLayout layout,UIPainter painter,float fromX, float fromY, float spacing){
		TGSpacing bs = getBeatImpl().getBs();
		TGSpacing ts = getMeasureImpl().getTs();
		TGNoteEffect effect = getEffect();

		float scale = layout.getScale();
		float tsY = (fromY + ts.getPosition(TGTrackSpacing.POSITION_EFFECTS));
		// tsY = top level of space to display "offline" effects (effects displayed ABOVE tab)
		float bsY = (tsY + (ts.getSize(TGTrackSpacing.POSITION_EFFECTS) - bs.getSize( )));
		// bsY = top level of 1st empty space for "offline" effects (i.e. y where to draw the next one)

		// in the following "offline effects", x,y = top-left corner of the effect drawing
		layout.setOfflineEffectStyle(painter);
		if(effect.isAccentuatedNote()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_ACCENTUATED_EFFECT ));
			paintAccentuated(layout, painter, x, y);
		}
		if(effect.isHeavyAccentuatedNote()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_HEAVY_ACCENTUATED_EFFECT ));
			paintHeavyAccentuated(layout, painter, x, y);
		}
		if(effect.isFadeIn()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_FADE_IN_EFFECT ));
			paintFadeIn(layout, painter, x, y);
		}
		if(effect.isHarmonic() && (layout.getStyle(getMeasureImpl().getTrack()) & TGLayout.DISPLAY_SCORE) == 0 ){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_HARMONIC_EFFECT ));
			String key = new String();
			key = effect.getHarmonic().isNatural() ? TGEffectHarmonic.KEY_NATURAL : key;
			key = effect.getHarmonic().isArtificial() ? TGEffectHarmonic.KEY_ARTIFICIAL : key;
			key = effect.getHarmonic().isTapped() ? TGEffectHarmonic.KEY_TAPPED : key;
			key = effect.getHarmonic().isPinch() ? TGEffectHarmonic.KEY_PINCH : key;
			key = effect.getHarmonic().isSemi() ? TGEffectHarmonic.KEY_SEMI : key;
			painter.drawString(key, x, (y + painter.getFMTopLine() + (2f * scale)));
		}
		if(effect.isTapping()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_TAPPING_EFFECT ));
			painter.drawString("T", x, (y + painter.getFMTopLine() + (2f * scale)));
		}
		if(effect.isSlapping()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_SLAPPING_EFFECT ));
			painter.drawString("S", x, (y + painter.getFMTopLine() + (2f * scale)));
		}
		if(effect.isPopping()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_POPPING_EFFECT ));
			painter.drawString("P", x, (y + painter.getFMTopLine() + (2f * scale)));
		}
		if(effect.isVibrato()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_VIBRATO_EFFECT ));
			paintVibrato(layout, painter, x, y);
		}
		if(effect.isTrill()){
			float x = fromX + getPosX() + spacing;
			float y = (bsY + bs.getPosition( TGBeatSpacing.POSITION_TRILL_EFFECT ));
			paintTrill(layout, painter, x, y);
		}
	}

	/** null if notes are not displayed with letters */
	private String getDrumLabel(TGLayout layout) {
		boolean enabled = ((layout.getStyle() & TGLayout.DRUM_LABELS) != 0 && getMeasureImpl().getTrack().isPercussion());
		return (enabled ? layout.getDrumMap().getLabel(getValue()) : null);
	}

	public void paintTablatureNoteValue(TGLayout layout, UIPainter painter, UIInset margin, float fromX, float fromY, boolean running) {
		if( layout.isTabNotePathRendererEnabled() && getDrumLabel(layout) == null ) {
			this.paintTablatureNoteValuePathMode(layout, painter, margin, fromX, fromY, running);
		} else {
			this.paintTablatureNoteValueTextMode(layout, painter, margin, fromX, fromY, running);
		}
	}

	public void paintTablatureNoteValuePathMode(TGLayout layout, UIPainter painter, UIInset margin, float fromX, float fromY, boolean running) {
		float noteSize = (layout.getStringSpacing() - 2f);
		float noteWidth = (this.getEffect().isDeadNote() ? 6f * layout.getScale() : TGNumberPainter.getDigitsWidth(getValue(), noteSize));
		float ghostWidth = (this.getEffect().isGhostNote() ? 3f * layout.getScale() : 0f);

		margin.setTop(noteSize / 2f);
		margin.setBottom(noteSize / 2f);
		margin.setLeft((noteWidth / 2f) + ghostWidth);
		margin.setRight((noteWidth / 2f) + ghostWidth);

		this.fillBackground(layout, painter, margin, fromX, fromY);
		layout.setTabNotePathStyle(painter, running);
		this.setNoteColor(layout, painter, running, true);
		if( this.getEffect().isDeadNote() ) {
			painter.initPath(UIPainter.PATH_DRAW);
			painter.moveTo(fromX - (margin.getLeft() - ghostWidth), fromY - margin.getTop());
			painter.lineTo(fromX + (margin.getRight() - ghostWidth), fromY + margin.getBottom());
			painter.moveTo(fromX + (margin.getRight() - ghostWidth), fromY - margin.getTop());
			painter.lineTo(fromX - (margin.getLeft() - ghostWidth), fromY + margin.getBottom());

			painter.closePath();
		} else {
			TGNumberPainter.paintDigits(getValue(), painter, fromX - (margin.getLeft() - ghostWidth), fromY - margin.getTop(), noteSize);
		}

		if( this.getEffect().isGhostNote() ) {
			float ghostLineWidth = (2f * layout.getScale());
			float ghostY1 = fromY - margin.getTop();
			float ghostY2 = fromY + margin.getBottom();
			float ghostLeftX1 = fromX - (margin.getLeft() - ghostWidth);
			float ghostLeftX2 = fromX - margin.getLeft();
			float ghostRightX1 = fromX + (margin.getRight() - ghostWidth);
			float ghostRightX2 = fromX + margin.getRight();

			painter.initPath(UIPainter.PATH_FILL);
			painter.moveTo(ghostLeftX1, ghostY1);
			painter.cubicTo(ghostLeftX2 - ghostLineWidth, ghostY1, ghostLeftX2 - ghostLineWidth, ghostY2, ghostLeftX1, ghostY2);
			painter.cubicTo(ghostLeftX2, ghostY2, ghostLeftX2, ghostY1, ghostLeftX1, ghostY1);
			painter.closePath();

			painter.initPath(UIPainter.PATH_FILL);
			painter.moveTo(ghostRightX1, ghostY1);
			painter.cubicTo(ghostRightX2 + ghostLineWidth, ghostY1, ghostRightX2 + ghostLineWidth, ghostY2, ghostRightX1, ghostY2);
			painter.cubicTo(ghostRightX2, ghostY2, ghostRightX2, ghostY1, ghostRightX1, ghostY1);
			painter.closePath();
		}
	}

	public void paintTablatureNoteValueTextMode(TGLayout layout, UIPainter painter, UIInset margin, float fromX, float fromY, boolean running) {
		layout.setTabNoteFontStyle(painter, running);

		String drumLabel = getDrumLabel(layout);
		String label = (drumLabel == null || isTiedNote() ? this.getNoteLabel(this) : getEffect().isGhostNote() ? "(" + drumLabel + ")" : drumLabel);
		float fmWidth = painter.getFMWidth(label);
		float fmTopLine = painter.getFMTopLine();
		float fmMiddleLine = painter.getFMMiddleLine();
		float fmBaseLine = painter.getFMBaseLine();

		margin.setTop((fmTopLine - fmBaseLine) / 2);
		margin.setBottom((fmTopLine - fmBaseLine) / 2);
		margin.setLeft(fmWidth / 2);
		margin.setRight(fmWidth / 2);

		this.fillBackground(layout, painter, margin, fromX, fromY);
		layout.setTabNoteFontStyle(painter, running);
		this.setNoteColor(layout, painter, running, false);
		painter.drawString(label, fromX - margin.getLeft(), fromY + fmMiddleLine);
	}

	public void paintTablatureNote(TGLayout layout,UIPainter painter, float fromX, float fromY, float spacing) {
		// fromX,fromY = top-left corner of display zone in current measure (not current note!), with some left distance to previous measure bar (or score start)
		float fromXtab  = fromX + 2.0f*layout.getScale();
		float fromYtab = fromY + getPaintPosition(TGTrackSpacing.POSITION_TABLATURE);
		// fromXtab,fromYtab = top-left corner of display zone within current measure, in tablature
		// this includes some spacing on the left (x), and is fully aligned with 1st string (y)

		int style = layout.getStyle(getMeasureImpl().getTrack());
		if((style & TGLayout.DISPLAY_TABLATURE) != 0) {
			UIInset margin = new UIInset();

			float scale = layout.getScale();
			float x = (fromXtab + getPosX() + spacing);
			float y = (fromYtab + getTabPosY());
			// x,y = center of the displayed fret number in the tab (middle of the digits, vertically centered on the string)
			float stringSpacing = layout.getStringSpacing();

			boolean running = (layout.isPlayModeEnabled() && getBeatImpl().isPlaying(layout));

			//-------------ligadura--------------------------------------
			if (isTiedNote() && (style & TGLayout.DISPLAY_SCORE) == 0) {
				float tX = 0;
				float tY = (fromYtab + getTabPosY() + (stringSpacing / 2f));
				// tY = in tab, just under fret digit, the top-right point of "tied to preceding note" drawing

				TGNoteImpl noteForTie = getNoteForTie();
				if (noteForTie != null) {
					tX = (fromXtab + noteForTie.getPosX() + noteForTie.getBeatImpl().getSpacing(layout) + (5.0f * scale));
				}else{
					tX = (fromXtab + this.getPosX() + this.getBeatImpl().getSpacing(layout) - (stringSpacing * 2));
				}
				// tX = left point of the "tied to preceding note" drawing, aligned on the right of the tied note (note n-1 or n-2... n-x) if any
				// if no tied note, fixed distance from current

				float tWidth = (x - tX);
				float tHeight1 = (stringSpacing / 3f);
				float tHeight2 = (tHeight1 + (scale * 2f));

				layout.setTabTiedStyle(painter, running);
				painter.initPath(UIPainter.PATH_FILL);
				painter.moveTo(tX, tY);
				painter.cubicTo(tX, tY + tHeight1, tX + tWidth, tY + tHeight1, tX + tWidth, tY);
				painter.cubicTo(tX + tWidth, tY + tHeight2, tX, tY + tHeight2, tX, tY);
				painter.closePath();

			//-------------nota--------------------------------------
			} else if(!isTiedNote()) {
				this.paintTablatureNoteValue(layout, painter, margin, x, y, running);
			}

			//-------------efectos--------------------------------------
			if(! layout.isPlayModeEnabled() ){

				paintEffects(layout, painter, margin, fromXtab, fromY, spacing);

				if((style & TGLayout.DISPLAY_SCORE) == 0){

					//-------------tremolo picking--------------------------------------
					if(getEffect().isTremoloPicking()){
						float y1 = (fromYtab + getMeasureImpl().getTrackImpl().getTabHeight() + (stringSpacing / 2));
						float y2 = (fromYtab + getMeasureImpl().getTrackImpl().getTabHeight() + ((stringSpacing / 2) * 5));
						// y1 = top-level of "tremolo picking" under tab, displayed only if score is masked
						// y2 = bottom-level

						layout.setTabEffectStyle(painter);
						painter.setLineWidth(layout.getLineWidth(2));
						painter.initPath();
						float posy = (y1 + ((y2 - y1) / 2));
						for(int i = TGDuration.EIGHTH;i <= getEffect().getTremoloPicking().getDuration().getValue(); i += i){
							painter.moveTo(x - (3f * scale), posy - (1f * scale));
							painter.lineTo(x + (4f * scale), posy + (1f * scale));
							posy += (4f * scale);
						}
						painter.closePath();
						painter.setLineWidth(layout.getLineWidth(1));
					}
				}
			}
		}
	}

	private void paintScoreNote(TGLayout layout,UIPainter painter, float fromX, float fromY, float spacing) {
		// fromX,fromY = top left corner of 1st note of measure in score

		if((layout.getStyle(getMeasureImpl().getTrack()) & TGLayout.DISPLAY_SCORE) != 0 ){
			float scale = layout.getScoreLineSpacing();
			float layoutScale = layout.getScale();
			int direction = getVoiceImpl().getBeatGroup().getDirection();

			float x = ( fromX + getPosX() + spacing );
			float y1 = ( fromY + getScorePosY() ) ;



			//-------------foreground--------------------------------------
			boolean playing = (layout.isPlayModeEnabled() && getBeatImpl().isPlaying(layout));

			//----------ligadura---------------------------------------
			if (isTiedNote()) {
				TGNoteImpl noteForTie = getNoteForTie();
				float yDirection = ((direction == TGBeatGroup.DIRECTION_UP ? 1.0f : -1.0f));
				float tX = x - (20.0f * layoutScale);
				float tY = (y1 + (layout.getScoreLineSpacing() / 2f));
				if (noteForTie != null) {
					float tNoteX = (fromX + noteForTie.getPosX() + noteForTie.getBeatImpl().getSpacing(layout));
					float tNoteY = (fromY + getScorePosY());
					tX = tNoteX + (10.0f * layoutScale);
					tY = (tNoteY + (layout.getScoreLineSpacing() / 2f));
					// minimize conflict with preceding dotted/double-dotted note
					if (noteForTie.getVoice().getDuration().isDotted() || noteForTie.getVoice().getDuration().isDoubleDotted()) {
						tY += (yDirection * 1.5f * layoutScale);
					}
				}
				float tWidth = (x - tX) - (3.0f * layoutScale);
				float tHeight1 = (layout.getScoreLineSpacing() / 2f);
				float tHeight2 = (tHeight1 - (layoutScale * 2f));

				layout.setTiedStyle(painter, playing);
				painter.initPath(UIPainter.PATH_FILL);
				painter.moveTo(tX, tY);
				painter.cubicTo(tX, tY + yDirection*tHeight1, tX + tWidth, tY + yDirection*tHeight1, tX + tWidth, tY);
				painter.cubicTo(tX + tWidth, tY + yDirection*tHeight2, tX, tY + yDirection*tHeight2, tX, tY);
				painter.closePath();
			}

			this.setScoreNoteStyle(layout, painter, playing);

			TGSymbolPainter.paintSlides(layout, painter, getEffect(), (this.accidental == TGMusicKeyUtils.NONE ? x : x - scale), x + (scale * 1.3f), y1 + (scale / 2f));
			this.setScoreNoteStyle(layout, painter, playing);

			//----------sostenido--------------------------------------
			if((this.accidental == TGMusicKeyUtils.NATURAL) && !this.getEffect().isDeadNote()){
				painter.initPath(UIPainter.PATH_FILL);
				painter.setLineWidth(layout.getLineWidth(0));
				TGKeySignaturePainter.paintNatural(painter,(x - (scale - (scale / 4)) ),(y1 + (scale / 2)), scale);
				painter.closePath();
			}
			else if((this.accidental == TGMusicKeyUtils.SHARP) && !this.getEffect().isDeadNote()){
				painter.initPath(UIPainter.PATH_FILL);
				painter.setLineWidth(layout.getLineWidth(0));
				TGKeySignaturePainter.paintSharp(painter,(x - (scale - (scale / 4)) ),(y1 + (scale / 2)), scale);
				painter.closePath();
			}
			else if((this.accidental == TGMusicKeyUtils.FLAT) && !this.getEffect().isDeadNote()){
				painter.initPath(UIPainter.PATH_FILL);
				painter.setLineWidth(layout.getLineWidth(0));
				TGKeySignaturePainter.paintFlat(painter,(x - (scale - (scale / 4)) ),(y1 + (scale / 2)), scale);
				painter.closePath();
			}
			//----------fin sostenido--------------------------------------
			if (this.accidentalInParentheses && !this.getEffect().isDeadNote()) {
				float xAccidental = x - (scale - (scale / 4));
				TGSymbolPainter.paintParentheses(layout, painter, xAccidental - (1.5f * layoutScale), xAccidental + (scale * 0.65f), y1 - (scale / 4), y1 + (scale * 1.25f));
				this.setScoreNoteStyle(layout, painter, playing);
			}
			if (getVoice().getBeat().hasMark(TGBeatMark.SLASH)) {
				TGSymbolPainter.paintSlash(layout, painter, x, y1, getVoice().getDuration().getValue() >= TGDuration.QUARTER);
				this.setScoreNoteStyle(layout, painter, playing);
			}
			else if(getEffect().isHarmonic()) {
				boolean fill = (getVoice().getDuration().getValue() >= TGDuration.QUARTER);
				painter.setLineWidth(layout.getLineWidth(1));
				painter.initPath((fill ? (UIPainter.PATH_FILL | UIPainter.PATH_DRAW) : UIPainter.PATH_DRAW));
				TGNotePainter.paintHarmonic(painter, x, y1 + (1f * (scale / 10f)), (layout.getScoreLineSpacing() - ((scale / 10f) * 2f)));
				painter.closePath();
			}
			else if (getMeasureImpl().getTrack().isPercussion()) {
				this.paintPercussionScoreNote(layout, painter, x, y1);
			}
			else {
				boolean isDeadNote = (this.getEffect()!=null && this.getEffect().isDeadNote());
				boolean fill = !isDeadNote && (getVoice().getDuration().getValue() >= TGDuration.QUARTER);
				float noteX = (fill ? (x - (0.60f * (scale / 10f))) : x);
				float noteY = (fill ? (y1 + (0.60f * (scale / 10f))) : (y1 + (1f * (scale / 10f))));
				float noteScale = (fill ? ((layout.getScoreLineSpacing() - ((scale / 10f) * 1f) )) : ((layout.getScoreLineSpacing() - ((scale / 10f) * 2f) )));

				painter.setLineWidth(layout.getLineWidth(1));
				painter.initPath((fill ? UIPainter.PATH_FILL : UIPainter.PATH_DRAW));
				if (isDeadNote) {
					TGNotePainter.paintXNote(painter, noteX, noteY, noteScale);
				} else {
					TGNotePainter.paintNote(painter, noteX, noteY, noteScale);
				}
				painter.closePath();
			}

			if(!layout.isPlayModeEnabled() ){
				float scoreNoteWidth = layout.getScoreNoteWidth();

				paintScoreLinks(layout, painter, fromX, fromY, x);

				if(getEffect().isGrace()){
					paintGrace(layout, painter,x ,y1);
				}

				//PUNTILLO y DOBLE PUNTILLO
				if (getVoice().getDuration().isDotted() || getVoice().getDuration().isDoubleDotted()) {
					getVoiceImpl().paintDot(layout, painter,( x + (12.0f * (scale / 8.0f) ) ), ( y1 + (layout.getScoreLineSpacing()/ 2)), (scale / 10.0f) );
				}

				//dibujo el pie
				if( getVoice().getDuration().getValue() >= TGDuration.HALF ){
					layout.setScoreNoteFooterStyle(painter);
					float xMove = ((direction == TGBeatGroup.DIRECTION_UP ? scoreNoteWidth : 0));
					float y2 = (fromY + getVoiceImpl().getBeatGroup().getY2(layout,getPosX() + spacing));

					//staccato
					if (getEffect().isStaccato()) {
						float size = (3f * layoutScale);
						float sX = x + xMove;
						float sY = (y2 + ((4f * layoutScale) * ((direction == TGBeatGroup.DIRECTION_UP) ? -1 : 1 )));
						layout.setScoreEffectStyle(painter);
						painter.setLineWidth(layout.getLineWidth(1));
						painter.initPath(UIPainter.PATH_FILL);
						painter.moveTo(sX, sY);
						painter.addCircle(sX, sY, size);
						painter.closePath();
					}
					//tremolo picking
					if(getEffect().isTremoloPicking()){
						layout.setScoreEffectStyle(painter);
						painter.setLineWidth(layout.getLineWidth(2));
						painter.initPath();
						float tpY = fromY;
						if((direction == TGBeatGroup.DIRECTION_UP)){
							tpY += (getVoiceImpl().getBeatGroup().getMinNote().getScorePosY() - layout.getScoreLineSpacing() - (4f * layoutScale));
						}else{
							tpY += (getVoiceImpl().getBeatGroup().getMaxNote().getScorePosY() + layout.getScoreLineSpacing() + (4f * layoutScale));
						}
						for(int i = TGDuration.EIGHTH;i <= getEffect().getTremoloPicking().getDuration().getValue(); i += i){
							painter.moveTo(x + xMove - (3f * layoutScale), tpY + (1f * layoutScale));
							painter.lineTo(x + xMove + (4f * layoutScale), tpY - (1f * layoutScale));
							tpY += (4f * layoutScale);
						}
						painter.closePath();
						painter.setLineWidth(layout.getLineWidth(1));
					}
				}else{

					//staccato
					if (getEffect().isStaccato()) {
						float size = (3f * layoutScale);
						float sX = (x + (scoreNoteWidth / 2));
						float sY = (fromY + getVoiceImpl().getBeatGroup().getMaxNote().getScorePosY() + layout.getScoreLineSpacing()) + (2f * layoutScale);
						layout.setScoreEffectStyle(painter);
						painter.setLineWidth(layout.getLineWidth(1));
						painter.initPath(UIPainter.PATH_FILL);
						painter.moveTo(sX, sY);
						painter.addCircle(sX, sY, size);
						painter.closePath();
					}
					//tremolo picking
					if(getEffect().isTremoloPicking()){
						layout.setScoreEffectStyle(painter);
						painter.setLineWidth(layout.getLineWidth(2));
						painter.initPath();
						float tpX = ((x + (scoreNoteWidth / 2)));
						float tpY = (fromY + (getVoiceImpl().getBeatGroup().getMinNote().getScorePosY() - layout.getScoreLineSpacing() - (4f  * layoutScale)));
						for(int i = TGDuration.EIGHTH;i <= getEffect().getTremoloPicking().getDuration().getValue(); i += i){
							painter.moveTo(tpX - (3f * layoutScale), tpY + (1f * layoutScale));
							painter.lineTo(tpX + (4f * layoutScale),tpY - (1f * layoutScale));
							tpY += (4f * layoutScale);
						}
						painter.closePath();
						painter.setLineWidth(layout.getLineWidth(1));
					}
				}
			}
		}
	}

	private void paintPercussionScoreNote(TGLayout layout,UIPainter painter, float fromX, float fromY) {
		float scale = layout.getScoreLineSpacing();

		// drum gets special treatment according to value.
		int renderType = layout.getDrumMap().getRenderType(getValue());

		if ((renderType & TGDrumMap.KIND_CYMBAL) != 0) {
			// paint as X
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_DRAW);
			TGNotePainter.paintXNote(painter, fromX, fromY + 1, layout.getScoreLineSpacing() - 2);
			painter.closePath();
		}

		if ((renderType & TGDrumMap.KIND_NOTE) != 0) {
			// paint normally
			boolean fill = (getVoice().getDuration().getValue() >= TGDuration.QUARTER);
			float noteX = (fill ? (fromX - (0.60f * (scale / 10f))) : fromX);
			float noteY = (fill ? (fromY + (0.60f * (scale / 10f))) : (fromY + (1f * (scale / 10f))));
			float noteScale = (fill ? ((layout.getScoreLineSpacing() - ((scale / 10f) * 1f) )) : ((layout.getScoreLineSpacing() - ((scale / 10f) * 2f) )));

			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath((fill ? UIPainter.PATH_FILL : UIPainter.PATH_DRAW));
			TGNotePainter.paintNote(painter, noteX, noteY, noteScale);
			painter.closePath();
		}

		if ((renderType & TGDrumMap.KIND_SLANTED_DIAMOND) != 0) {
			// paint as harmonic
			boolean fill = (getVoice().getDuration().getValue() >= TGDuration.QUARTER);
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath((fill ? (UIPainter.PATH_FILL | UIPainter.PATH_DRAW) : UIPainter.PATH_DRAW));
			TGNotePainter.paintHarmonic(painter, fromX, fromY + (1f * (scale / 10f)), (layout.getScoreLineSpacing() - ((scale / 10f) * 2f)));
			painter.closePath();
		}

		if ((renderType & TGDrumMap.KIND_TRIANGLE) != 0) {
			// paint as triangle thing
			boolean fill = (getVoice().getDuration().getValue() >= TGDuration.QUARTER);
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath((fill ? (UIPainter.PATH_FILL | UIPainter.PATH_DRAW) : UIPainter.PATH_DRAW));
			TGNotePainter.paintTriangle(painter, fromX, fromY + (1f * (scale / 10f)), (layout.getScoreLineSpacing() - ((scale / 10f) * 2f)));
			painter.closePath();
		}

		if ((renderType & TGDrumMap.KIND_EFFECT_CYMBAL) != 0) {
			// paint as weird X thing
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_DRAW);
			TGNotePainter.paintEffectCymbalXNote(painter, fromX, fromY + 1, layout.getScoreLineSpacing() - 2);
			painter.closePath();
		}

		// other render artifacts
		// draw open hi-hat circle above note
		if ((renderType & TGDrumMap.KIND_OPEN) != 0) {
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_DRAW);
			painter.addCircle(fromX + (0.58f * scale), fromY + (-0.66f * scale), 0.5f * scale);
			painter.closePath();
		}
		// draw plus above note
		if ((renderType & TGDrumMap.KIND_CLOSED) != 0) {
			// override to not draw this for closed hi-hat if previous note had it
			if (this.getValue() == 42) {
				// if last note wasn't closed hi-hat, draw cross
				if (!this.isLastBeatContainingValue(layout, this.getValue())) {
					painter.setLineWidth(layout.getLineWidth(1));
					painter.initPath(UIPainter.PATH_DRAW);
					painter.moveTo(fromX + (0.25f * scale), fromY + (-0.66f * scale));
					painter.lineTo(fromX + (0.91f * scale), fromY + (-0.66f * scale));
					painter.moveTo(fromX + (0.58f * scale), fromY + (-0.33f * scale));
					painter.lineTo(fromX + (0.58f * scale), fromY + (-0.99f * scale));
					painter.closePath();
				}
				// for all other cases, don't do this (e.g. muted triangle)
			} else {
				painter.setLineWidth(layout.getLineWidth(1));
				painter.initPath(UIPainter.PATH_DRAW);
				painter.moveTo(fromX + (0.25f * scale), fromY + (-0.66f * scale));
				painter.lineTo(fromX + (0.91f * scale), fromY + (-0.66f * scale));
				painter.moveTo(fromX + (0.58f * scale), fromY + (-0.33f * scale));
				painter.lineTo(fromX + (0.58f * scale), fromY + (-0.99f * scale));
				painter.closePath();
			}
		}
		// draw circle around note
		if ((renderType & TGDrumMap.KIND_CIRCLE_AROUND) != 0) {
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_DRAW);
			painter.addCircle(fromX + (0.5f * scale), fromY + (0.425f * scale), scale * 1.6f);
			painter.closePath();
		}
	}

	private boolean isLastBeatContainingValue(TGLayout layout, int value) {
		TGBeat lastBeat = this.getBeatImpl().getPreviousBeat();

		// get note from last beat if it exists
		if (lastBeat == null && this.getMeasureImpl().getPreviousMeasure() != null) {
			TGMeasure lastMeasure = this.getMeasureImpl().getPreviousMeasure();

			layout.addUpdateDependant(lastMeasure.getHeader(), this.getMeasureImpl().getHeader());

			// get last beat of measure
			if (lastMeasure.countBeats() > 0 ) {
				lastBeat = lastMeasure.getBeat(lastMeasure.countBeats() - 1);
			}
		}

		// make sure not null
		if (lastBeat != null) {
			for(int v = 0 ; v < lastBeat.countVoices(); v ++){
				TGVoice lastVoice = lastBeat.getVoice(v);

				// loop through last notes until closed hi-hat is found (if it is found)
				for(int n = 0 ; n < lastVoice.countNotes(); n ++){
					TGNote note = lastVoice.getNote(n);
					if (layout.getSongManager().getMeasureManager().getRealNoteValue(note) == value) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private TGNoteImpl getNoteForTie() {
		for (int i = getMeasureImpl().countBeats() - 1; i >= 0; i--) {
			TGBeat beat = getMeasureImpl().getBeat(i);
			TGVoice voice = beat.getVoice( getVoice().getIndex() );
			if (beat.getStart() < getBeatImpl().getStart()) {
				if (voice.isRestVoice()) {
					return null;
				}
				Iterator<TGNote> it = voice.getNotes().iterator();
				while(it.hasNext()){
					TGNoteImpl note = (TGNoteImpl)it.next();
					if (note.getString() == getString()) {
						return note;
					}
				}
			}
		}
		return null;
	}

	// >=2 bent notes on same beat?
	// conflict if there is another bend with different value, or with higher string
	// this way, if all values are identical then one does not raise conflict and is drawn
	private boolean multipleBendConflicts() {
		TGVoice voice = getVoice();
		Iterator<TGNote> it = voice.getNotes().iterator();
		while(it.hasNext()){
			TGNoteImpl note = (TGNoteImpl)it.next();
			if (note.getEffect().isBend() && ((note.getString() < getString())
					|| (note.getEffect().getBend().getMovements().size() !=0 && getEffect().getBend().getMovements().size()!=0
					    && note.getEffect().getBend().getMovements().get(0) != getEffect().getBend().getMovements().get(0)))) return true;
		}
		return false;
	}
	/** is the string still bent by the previous note */
	private boolean isBendContinued(int value) {
		TGMeasure measure = getMeasureImpl();
		int index = measure.getBeats().indexOf(getBeatImpl());
		while (--index >= 0) {
			for (TGNote note : measure.getBeat(index).getVoice(getVoice().getIndex()).getNotes()) {
				if (note.getString() == getString()) {
					List<TGEffectBend.BendPoint> points = (note.getEffect().isBend() ? note.getEffect().getBend().getPoints() : null);
					// a constant bend is played again: arrow is useful for each note, unless it is tied
					boolean moved = (points != null && !note.getEffect().getBend().getMovements().isEmpty());
					return (points != null && !points.isEmpty() && (moved || isTiedNote()) && points.get(points.size() - 1).getValue() == value);
				}
			}
		}
		return isTiedNote();
	}
	// another possible bend conflict: releasing while playing a note on a higher string / releasing from string 1
	private boolean bendReleaseConflicts()  {
		if (getString()==1) return true;
		TGVoice voice = getVoice();
		Iterator<TGNote> it = voice.getNotes().iterator();
		while(it.hasNext()){
			TGNoteImpl note = (TGNoteImpl)it.next();
			if (note.getString() < getString()) return true;
		}
		return false;
	}

	private void paintEffects(TGLayout layout,UIPainter painter, UIInset margin, float fromX, float fromY, float spacing){
		float fromYtab = fromY + getPaintPosition(TGTrackSpacing.POSITION_TABLATURE);
		float x = fromX + getPosX() + spacing;
		float y = fromYtab + getTabPosY();
		// x,y = center of fret number in tab

		TGNoteEffect effect = getEffect();
		if(effect.isGrace()){
			layout.setTabGraceStyle(painter);
			String value = Integer.toString(effect.getGrace().getFret());
			float yGrace = fromYtab + layout.getStringPosY(getMeasureImpl().getTrack(), effect.getGrace().getString(this));
			painter.drawString(value, (x - margin.getLeft() - painter.getFMWidth(value)), yGrace + painter.getFMMiddleLine());
		}
		layout.setTabEffectStyle(painter);
		TGSymbolPainter.paintSlides(layout, painter, effect, x - (4f * layout.getScale()), x + (4f * layout.getScale()), y);
		if(effect.isBend()){
			paintBend(layout, painter, fromX+spacing, fromY, margin, effect.getBend());
		}else if(effect.isTremoloBar()){
			paintTremoloBar(layout, painter, (x + margin.getRight()), y);
		}
		// slide or hammer-on to the next note. It may start in the previous measure, or end in the next one
		TGNoteImpl nextNote = findLinkedNote(layout, 1);
		if (nextNote != null || effect.isSlide() || effect.isHammer()) {
			paintTabLink(layout, painter, this, nextNote, x, (nextNote == null ? 0f : getLinkedX(layout, nextNote, fromX)), y);
		}
		TGNoteImpl previousNote = findLinkedNote(layout, -1);
		if (previousNote != null && previousNote.getMeasureImpl() != getMeasureImpl()) {
			paintTabLink(layout, painter, previousNote, this, getLinkedX(layout, previousNote, fromX), x, y);
		}
	}

	/**
	 * @param offset 1 to get the target of this slide or hammer-on, -1 to get the note where it comes from
	 * @return null if there is no such note on this string, in this measure or in the adjacent one
	 */
	private TGNoteImpl findLinkedNote(TGLayout layout, int offset) {
		TGMeasure measure = getMeasureImpl();
		int voiceIndex = getVoice().getIndex();
		if (offset > 0 && !getEffect().isSlide() && !getEffect().isHammer()) {
			return null;
		}
		int index = measure.getBeats().indexOf(getBeatImpl());
		while (true) {
			index += offset;
			if (index < 0 || index >= measure.countBeats()) {
				if (measure != getMeasureImpl()) {
					return null;
				}
				measure = measure.getTrack().getMeasure(measure.getNumber() - 1 + offset);
				if (measure == null || measure.countBeats() == 0) {
					return null;
				}
				layout.addUpdateDependant(measure.getHeader(), getMeasureImpl().getHeader());
				index = (offset > 0 ? 0 : measure.countBeats() - 1);
			}
			TGVoice voice = measure.getBeat(index).getVoice(voiceIndex);
			for (TGNote note : voice.getNotes()) {
				if (note.getString() == getString()) {
					boolean linked = (offset > 0 || note.getEffect().isSlide() || note.getEffect().isHammer());
					return (linked ? (TGNoteImpl) note : null);
				}
			}
			if (voice.isRestVoice() && !voice.isEmpty()) {
				return null;
			}
		}
	}

	/** position of a note which may be in the previous or in the next measure. fromX is the origin of this measure */
	private float getLinkedX(TGLayout layout, TGNoteImpl note, float fromX) {
		TGMeasureImpl measure = note.getMeasureImpl();
		float x = fromX + note.getPosX() + note.getBeatImpl().getSpacing(layout);
		if (measure == getMeasureImpl()) {
			return x;
		}
		if (measure.getPosY() == getMeasureImpl().getPosY()) {
			return x + measure.getPosX() + measure.getHeaderImpl().getLeftSpacing(layout) - getMeasureImpl().getPosX() - getMeasureImpl().getHeaderImpl().getLeftSpacing(layout);
		}
		// other line: this end is cut
		float left = fromX - getMeasureImpl().getHeaderImpl().getLeftSpacing(layout);
		return (measure.getNumber() < getMeasureImpl().getNumber() ? fromX : left + getMeasureImpl().getWidth(layout) + getMeasureImpl().getSpacing());
	}

	private static void paintTabLink(TGLayout layout, UIPainter painter, TGNoteImpl note, TGNoteImpl nextNote, float x, float nextX, float y) {
		if (note.getEffect().isSlide()) {
			paintSlide(layout, painter, note, nextNote, x, nextX, y);
		} else {
			paintSlur(layout, painter, x + (5f * layout.getScale()), (nextNote == null ? x + (15f * layout.getScale()) : nextX - (5f * layout.getScale())), y, -layout.getStringSpacing() / 2f);
		}
		if (note.getEffect().hasArticulation(TGArticulation.LEGATO_SLIDE) && nextNote != null) {
			paintSlur(layout, painter, x + (5f * layout.getScale()), nextX - (5f * layout.getScale()), y - (3f * layout.getScale()), -layout.getStringSpacing() / 2f);
		}
	}

	/** same lines on the score, for people who do not read the tablature */
	private void paintScoreLinks(TGLayout layout, UIPainter painter, float fromX, float fromY, float x) {
		TGNoteImpl nextNote = findLinkedNote(layout, 1);
		if (nextNote != null) {
			paintScoreLink(layout, painter, this, nextNote, x, getLinkedX(layout, nextNote, fromX), fromY);
		}
		TGNoteImpl previousNote = findLinkedNote(layout, -1);
		if (previousNote != null && previousNote.getMeasureImpl() != getMeasureImpl()) {
			paintScoreLink(layout, painter, previousNote, this, getLinkedX(layout, previousNote, fromX), x, fromY);
		}
	}

	private static void paintScoreLink(TGLayout layout, UIPainter painter, TGNoteImpl note, TGNoteImpl nextNote, float x, float nextX, float fromY) {
		float scale = layout.getScale();
		float middle = layout.getScoreLineSpacing() / 2f;
		float y1 = fromY + note.getScorePosY() + middle;
		float y2 = fromY + nextNote.getScorePosY() + middle;
		boolean slide = note.getEffect().isSlide();
		if (slide) {
			layout.setScoreEffectStyle(painter);
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath();
			painter.moveTo(x + layout.getScoreNoteWidth() + (2f * scale), y1);
			painter.lineTo(nextX - (3f * scale), y2);
			painter.closePath();
		}
		if (!slide || note.getEffect().hasArticulation(TGArticulation.LEGATO_SLIDE)) {
			// on the other side of the stem
			float side = (note.getVoiceImpl().getBeatGroup() != null && note.getVoiceImpl().getBeatGroup().getDirection() == TGBeatGroup.DIRECTION_UP ? 1f : -1f);
			float y = (side > 0 ? Math.max(y1, y2) : Math.min(y1, y2)) + side * (middle + (2f * scale));
			layout.setScoreEffectStyle(painter);
			paintSlur(layout, painter, x + (layout.getScoreNoteWidth() / 2f), nextX + (layout.getScoreNoteWidth() / 2f), y, side * layout.getScoreLineSpacing());
		}
	}

	/** @param height negative to go upwards */
	private static void paintSlur(TGLayout layout, UIPainter painter, float x1, float x2, float y, float height) {
		float height2 = height - Math.signum(height) * 2f * layout.getScale();
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath(UIPainter.PATH_FILL);
		painter.moveTo(x1, y);
		painter.cubicTo(x1, y + height, x2, y + height, x2, y);
		painter.cubicTo(x2, y + height2, x1, y + height2, x1, y);
		painter.closePath();
	}

	public float getEffectWidth(TGLayout layout) {
		if (getEffect().isBend()) return getBendWidth(layout, getEffect().getBend());
		return(0.0f);
	}

	private float getBendWidth(TGLayout layout, TGEffectBend bend) {
		return paintBend(layout, null, 0.0f, 0.0f, new UIInset() , bend);
	}

	private float paintBend(TGLayout layout,UIPainter painter,float fromX,float fromY, UIInset margin, TGEffectBend bend){
		// fromX, fromY: top-left corner of drawing zone in current measure
		float scale = layout.getScale();
		float ARROW_WIDTH = 10.0f * scale;
		String sAmplitude[] = { "", "1/4", "1/2", "3/4", "1", "1\u00BC", "1\u00BD", "1\u00BE", "2", "2\u00BC", "2\u00BD", "2\u00BE", "3" };
		boolean compactMode = getMeasureImpl().getCompactMode();
		boolean canPaint = (painter != null);

		// x
		float bendWidth = 0.0f;
		float width = ( getVoiceImpl().getWidth() - (2.0f * scale) );
		float xLeft   = fromX + getPosX() - margin.getLeft() - (4.0f * scale);	// start of hold
		float xCenter = fromX + getPosX();
		float xRight  = fromX + getPosX() + margin.getRight() + 1.0f * scale;	// start of bend
		float xMax    = fromX + getPosX() + width - (8.0f * scale)	;	// end of hold
		// y
		TGSpacing ts = getMeasureImpl().getTs();
		float yAmplitude = 0.0f;
		float yLow = 0.0f;
		float yMiddle = 0.0f;
		float yHigh = 0.0f;
		if (ts==null || painter==null) {
			// this case can occur when function is called not to paint, but just to compute spacing
			canPaint = false;
		} else {
			yAmplitude = fromY + ts.getPosition(TGTrackSpacing.POSITION_BEND);
			yHigh = yAmplitude  + 8.0f * scale;	// high position of arrows (bend/release), or dashed line (hold)
			yLow = fromY + getPaintPosition(TGTrackSpacing.POSITION_TABLATURE) + getTabPosY();	// start of arrow (bend)
			yMiddle = yLow - 6.0f*scale;
		}

		int prebend = (bend.getPoints().isEmpty() ? 0 : bend.getPoints().get(0).getValue());
		if (bend.getMovements().size() == 0 && prebend > 0 && !isBendContinued(prebend)) {
			// string is already bent when it is played, and stays so: arrow, amplitude, then usual line
			if (canPaint) {
				layout.setTabEffectStyle(painter);
				painter.setLineWidth(layout.getLineWidth(1));
				painter.initPath();
				painter.moveTo(xRight, yLow);
				painter.lineTo(xRight, yHigh);
				painter.moveTo(xRight, yHigh);
				painter.lineTo(xRight - (2.0f * scale), yHigh + 2.0f * scale);
				painter.moveTo(xRight, yHigh);
				painter.lineTo(xRight + (2.0f * scale), yHigh + 2.0f * scale);
				for (float xHold = xRight + 4f * scale; xHold < xMax; xHold += 5f * scale) {
					painter.moveTo(xHold, yHigh);
					painter.lineTo(xHold + 2.5f * scale, yHigh);
				}
				painter.closePath();
				if (!multipleBendConflicts() && prebend < sAmplitude.length) {
					layout.setOfflineEffectStyle(painter);
					painter.drawString(sAmplitude[prebend], xRight - (prebend % 4 != 0 ? 4.0f * scale : 0f), yAmplitude + painter.getFMTopLine());
				}
			}
			return bendWidth;
		}
		if (bend.getMovements().size() == 0) {
			// draw hold
			if (canPaint)  {
				painter.initPath();
				float xHold = xLeft;
				float xStep = 2.5f*scale;
				while (xHold < xMax)  {
					painter.moveTo( xHold, yHigh);
					painter.lineTo( xHold + xStep , yHigh);
					painter.moveTo( xHold + 2*xStep, yHigh);
					painter.lineTo( xHold + 3*xStep, yHigh);
					xHold += 4*xStep;
				}
				painter.closePath();
			}
			return bendWidth;
		}
		// at least one movement (bend or release)
		float x0 = xRight;
		boolean isFirstMovement = true;
		for (int movement : bend.getMovements()) {
			float y0 = yLow;
			float y1 = yHigh;
			float bendDirection = 1.0f;
			float x1 = 0.0f;
			if (movement < 0) {
				// release (warning, possible conflict with note played on higher string)
				if (compactMode && !bendReleaseConflicts())  {
					x0 = xCenter - (3.0f * scale);
					y1 = yMiddle;
				} else {
					y1 = yLow;
				}
				y0 = yHigh;
				bendDirection = -1.0f;
			}
			// draw 1st part of arrow
			if (canPaint)  {
				layout.setTabEffectStyle(painter);
				painter.setLineWidth(layout.getLineWidth(1));
				painter.initPath();
				// pre-bend arrow
				if (!compactMode && isFirstMovement && movement<0)  {
					painter.moveTo( x0, y0 );
					painter.lineTo( x0, y1 );
					painter.moveTo( x0, y0);
					painter.lineTo( x0 - (2.0f * scale), y0 + 2.0f * scale);
					painter.moveTo( x0, y0);
					painter.lineTo( x0 + (2.0f * scale), y0 + 2.0f * scale);
				}
				painter.moveTo( x0, y0 );
				painter.lineTo( x0 + (1.0f * scale), y0 );
			}
			// 2nd part of arrow: different width whether compactMode or not -> update bendSpacing
			if (compactMode) {
				x1 = x0 + (3.0f * scale);
				if (canPaint)  {
					painter.cubicTo(x0 + (1.0f * scale), y0,
									x0 + (3.0f * scale), y0,
									x0 + (3.0f * scale), y0 - 2.0f * bendDirection * scale);
					painter.moveTo( x0 + (3.0f * scale), y0 - 2.0f * bendDirection * scale);
					painter.lineTo( x0 + (3.0f * scale), y1);
				}
			} else {
				x1 = x0 + ARROW_WIDTH;
				bendWidth += ARROW_WIDTH;
				if (canPaint)  {
					painter.cubicTo(x0 + (1.0f * scale), y0,     x1, y0,    x1 , y1);
				}
			}
			// 3rd part of arrow (head) + amplitude
			if (canPaint)  {
				painter.moveTo( x1, y1);
				painter.lineTo( x1 - (2.0f * scale), y1 + 2.0f * bendDirection * scale);
				painter.moveTo( x1, y1);
				painter.lineTo( x1 + (2.0f * scale), y1 + 2.0f * bendDirection * scale);
				painter.closePath();
				// amplitude
				if (!multipleBendConflicts() && (movement>0 || isFirstMovement))  {
					String amplitude = "";
					float xAmplitude = (movement > 0 ? x1 : x0);
					if (movement<0) movement = -movement;
					if (movement % 4 != 0) xAmplitude -= 4.0f * scale;	// left shift except for short strings (n*full)
					if (movement < sAmplitude.length) amplitude = sAmplitude[movement];
					layout.setOfflineEffectStyle(painter);
					painter.drawString(amplitude, xAmplitude, yAmplitude + painter.getFMTopLine());
				}
			}
			if (compactMode) break;
			isFirstMovement = false;
			x0 = x1;
		}
		return(bendWidth);
	}

	private void paintTremoloBar(TGLayout layout,UIPainter painter,float fromX,float fromY){
		float scale = layout.getScale();
		float x1 = fromX + (1.0f * scale);
		float x2 = x1 + (8.0f * scale);
		float y1 = fromY;
		float y2 = y1 + (9.0f * scale);
		layout.setTabEffectStyle(painter);
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath();
		painter.moveTo(x1,y1);
		painter.lineTo(x1 + ( (x2 - x1) / 2 ),y2);
		painter.moveTo(x1 + ( (x2 - x1) / 2 ),y2);
		painter.lineTo(x2,y1);
		painter.closePath();
	}

	private static void paintSlide(TGLayout layout,UIPainter painter,TGNoteImpl note,TGNoteImpl nextNote,float fromX,float nextX,float fromY){
		float xScale = layout.getScale();
		float yScale = (layout.getStringSpacing() / 10.0f);
		float yMove = (3.0f * yScale);
		float x = fromX;
		float y = fromY;
		layout.setTabEffectStyle(painter);
		painter.setLineWidth(layout.getLineWidth(1));
		if(nextNote != null){
			float nextY = y;

			if(nextNote.getValue() < note.getValue()){
				y -= yMove;
				nextY += yMove;
			}else if(nextNote.getValue() > note.getValue()){
				y += yMove;
				nextY -= yMove;
			}else{
				y -= yMove;
				nextY -= yMove;
			}
			painter.initPath();
			painter.moveTo(x + (5f * xScale), y);
			painter.lineTo(nextX - (5f * xScale), nextY);
			painter.closePath();
		}else{
			painter.initPath();
			painter.moveTo(x + (5f * xScale), y - yMove);
			painter.lineTo(x + (18f * xScale), y - yMove);
			painter.closePath();
		}
	}

	private void paintGrace(TGLayout layout, UIPainter painter,float fromX,float fromY){
		float scale = (layout.getScoreLineSpacing() / 2.25f);

		float x = fromX - (2f * scale);
		float y = fromY + (scale / 3);

		layout.setScoreEffectStyle(painter);
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath(UIPainter.PATH_FILL);
		TGNotePainter.paintFooter(painter,x, y , -1 , scale);
		painter.closePath();

		painter.initPath();
		painter.moveTo(x, y - (2f * scale));
		painter.lineTo(x, y + (2f * scale) - (scale / 4f));
		painter.closePath();

		painter.initPath(UIPainter.PATH_DRAW | UIPainter.PATH_FILL);
		TGNotePainter.paintNote(painter, x - scale * 1.33f, y + scale + (scale / 4f),  scale);
		painter.closePath();

		painter.initPath();
		painter.moveTo(x - scale, y );
		painter.lineTo(x + scale, y - scale);
		painter.closePath();
	}

	private void paintVibrato(TGLayout layout, UIPainter painter,float fromX,float fromY){
		float scale = layout.getScale();
		float x = fromX;
		float y = fromY + (2.0f * scale);
		float width = ( getVoiceImpl().getWidth() - (2.0f * scale) );


		int loops = Math.round(width / (6.0f * scale) );
		if( loops > 0 ){
			layout.setTabEffectStyle(painter);
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_FILL);
			painter.moveTo(( x + ((2.0f) * scale) ),( y + (1.0f * scale) ));
			for( int i = 0; i < loops ; i ++ ){
				x = (fromX + ( (6.0f * scale) * i ) );
				painter.lineTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ));
				painter.cubicTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ),( x + (3.0f * scale) ), y ,( x + (4.0f * scale) ),( y + (1.0f * scale) ));
				painter.lineTo(( x + (6.0f * scale) ),( y + (3.0f * scale) ));
			}

			painter.lineTo(( x + (7.0f * scale) ),( y + (2.0f * scale) ));
			painter.cubicTo(( x + (7.0f * scale) ),( y + (2.0f * scale) ),( x + (8.0f * scale) ),( y + (2.0f * scale) ),( x + (7.0f * scale) ),( y + (3.0f * scale) ));

			for( int i = (loops - 1); i >= 0 ; i -- ){
				x = (fromX + ( (6.0f * scale) * i ) );
				painter.lineTo(( x + (6.0f * scale) ),( y + (4.0f * scale) ));
				painter.cubicTo(( x + (6.0f * scale) ),( y + (4.0f * scale) ),( x + (5.0f * scale) ),( y + (5.0f * scale) ),( x + (4.0f * scale) ),( y + (4.0f * scale) ));
				painter.lineTo(( x + (2.0f * scale) ),( y + (2.0f * scale) ));
				painter.lineTo(( x + (1.0f * scale) ),( y + (3.0f * scale) ));
			}
			painter.cubicTo(( x + (1.0f * scale) ),( y + (3.0f * scale) ), x ,( y + (3.0f * scale) ),( x + (1.0f * scale) ),( y + (2.0f * scale) ));
			painter.lineTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ));
			painter.closePath();
		}
	}

	private void paintTrill(TGLayout layout, UIPainter painter,float fromX,float fromY){
		String string = "Tr";
		float fmWidth = painter.getFMWidth( string );
		float scale = layout.getScale();
		float x = fromX + fmWidth;
		float y = fromY + (4.0f * scale);
		float textY = (fromY + (2.0f * scale) + painter.getFMTopLine());
		float width = ( getVoiceImpl().getWidth() - fmWidth - (2.0f * scale) );

		int loops = Math.round(width / (6.0f * scale) );
		if( loops > 0 ){
			painter.drawString(string, fromX, textY);

			layout.setTabEffectStyle(painter);
			painter.setLineWidth(layout.getLineWidth(1));
			painter.initPath(UIPainter.PATH_FILL);
			painter.moveTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ));
			for( int i = 0; i < loops ; i ++ ){
				x = (fromX + fmWidth + ( (6.0f * scale) * i ) );
				painter.lineTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ));
				painter.cubicTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ),( x + (3.0f * scale) ), y ,( x + (4.0f * scale) ),( y + (1.0f * scale) ));
				painter.lineTo(( x + (6.0f * scale) ),( y + (3.0f * scale) ));
			}

			painter.lineTo(( x + (7.0f * scale) ),( y + (2.0f * scale) ));
			painter.cubicTo(( x + (7.0f * scale) ),( y + (2.0f * scale) ),( x + (8.0f * scale) ),( y + (2.0f * scale) ),( x + (7.0f * scale) ),( y + (3.0f * scale) ));

			for( int i = (loops - 1); i >= 0 ; i -- ){
				x = (fromX + fmWidth + ( (6.0f * scale) * i ) );
				painter.lineTo(( x + (6.0f * scale) ),( y + (4.0f * scale) ));
				painter.cubicTo(( x + (6.0f * scale) ),( y + (4.0f * scale) ),( x + (5.0f * scale) ),( y + (5.0f * scale) ),( x + (4.0f * scale) ),( y + (4.0f * scale) ));
				painter.lineTo(( x + (2.0f * scale) ),( y + (2.0f * scale) ));
				painter.lineTo(( x + (1.0f * scale) ),( y + (3.0f * scale) ));
			}
			painter.cubicTo(( x + (1.0f * scale) ),( y + (3.0f * scale) ), x ,( y + (3.0f * scale) ),( x + (1.0f * scale) ),( y + (2.0f * scale) ));
			painter.lineTo(( x + (2.0f * scale) ),( y + (1.0f * scale) ));
			painter.closePath();
		}
	}

	private void paintFadeIn(TGLayout layout, UIPainter painter,float fromX,float fromY){
		float scale = layout.getScale();
		float x = fromX;
		float y = fromY + (4.0f * scale );
		float width = getVoiceImpl().getWidth();
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath();
		painter.moveTo ( x , y );
		painter.cubicTo( x , y , x + width, y,  x + width, y - (4.0f * scale ));
		painter.moveTo ( x , y );
		painter.cubicTo( x , y , x + width, y,  x + width, y + (4.0f * scale ));
		painter.moveTo ( x + width, y + (4.0f * scale ) );
		painter.closePath();
	}

	private void paintAccentuated(TGLayout layout, UIPainter painter,float fromX,float fromY){
		float scale = layout.getScale();
		float x = fromX;
		float y = fromY + (2f * scale );
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath();
		painter.moveTo( x , y );
		painter.lineTo( x + (6.0f * scale ) , y + (2.5f * scale ));
		painter.moveTo( x + (6.0f * scale ) , y + (2.5f * scale ));
		painter.lineTo( x , y + (5.0f * scale ));
		painter.closePath();
	}

	private void paintHeavyAccentuated(TGLayout layout, UIPainter painter,float fromX,float fromY){
		float scale = layout.getScale();
		float x = fromX;
		float y = fromY;
		painter.setLineWidth(layout.getLineWidth(1));
		painter.initPath();
		painter.moveTo( x , y + (5.0f * scale ) );
		painter.lineTo( x + (3.0f * scale ) , y + (1.0f * scale ));
		painter.moveTo( x + (3.0f * scale ) , y + (1.0f * scale ));
		painter.lineTo( x + (6.0f * scale ) , y + (5.0f * scale ) );
		painter.closePath();
	}

	/** color chosen by user, if any */
	private void setNoteColor(TGLayout layout, UIPainter painter, boolean playing, boolean background) {
		UIColor color = (playing || getColor() == null ? null : layout.getSongColor(getColor()));
		if (color != null) {
			painter.setForeground(color);
			if (background) {
				painter.setBackground(color);
			}
		}
	}

	private void setScoreNoteStyle(TGLayout layout, UIPainter painter, boolean playing) {
		layout.setScoreNoteStyle(painter, playing);
		this.setNoteColor(layout, painter, playing, true);
	}

	public void fillBackground(TGLayout layout, UIPainter painter, UIInset margin, float fromX, float fromY) {
		UIRectangle uiRectangle = new UIRectangle();
		uiRectangle.getPosition().setX(fromX - margin.getLeft());
		uiRectangle.getPosition().setY(fromY - margin.getTop());
		uiRectangle.getSize().setWidth(margin.getLeft() + margin.getRight());
		uiRectangle.getSize().setHeight(margin.getTop() + margin.getBottom());

		if (getBeatImpl().getBackgroundColor() != null) {
			layout.fillBackground(painter, uiRectangle, getBeatImpl().getBackgroundColor());
		} else {
			layout.fillBackground(painter, uiRectangle, getMeasureImpl().isPlaying(layout));
		}
	}

	public String getNoteLabel(TGNote note) {
		String label = null;
		if( note.isTiedNote()) {
			label = "L";
		} else if(note.getEffect().isDeadNote()) {
			label = "X";
		} else {
			label = Integer.toString(note.getValue());
		}
		return (note.getEffect().isGhostNote() ? "(" + label + ")" : label);
	}

	public float getScorePosY() {
		return this.scorePosY;
	}

	public float getTabPosY() {
		return this.tabPosY;
	}

	public TGMeasureImpl getMeasureImpl(){
		return getBeatImpl().getMeasureImpl();
	}

	public float getPaintPosition(int index){
		return getMeasureImpl().getTs().getPosition(index);
	}

	public TGBeatImpl getBeatImpl() {
		return getVoiceImpl().getBeatImpl();
	}

	public TGVoiceImpl getVoiceImpl() {
		return (TGVoiceImpl)super.getVoice();
	}

	public float getPosX() {
		return getBeatImpl().getPosX();
	}
}
