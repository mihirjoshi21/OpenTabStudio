// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.player.base;

import java.util.HashSet;
import java.util.Set;

import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;

public class MidiRepeatController {

	private TGSong song;
	private int count;
	private int index;
	private int lastIndex;
	private boolean shouldPlay;
	private boolean repeatOpen;
	private long repeatStart;
	private long repeatEnd;
	private long repeatMove;
	private int repeatStartIndex;
	private int repeatNumber;
	private int repeatAlternative;
	private int sHeader;
	private int eHeader;
	// navigation (Da Capo, Dal Segno...), ignored when playing a range of measures
	private boolean navigationEnabled;
	private boolean ended;
	private TGDirection currentJump;	// last executed jump
	private Set<Integer> executedJumps;	// indexes of measures

	public MidiRepeatController(TGSong song, int sHeader , int eHeader){
		this.song = song;
		this.sHeader = sHeader;
		this.eHeader = eHeader;
		this.count = song.countMeasureHeaders();
		this.index = 0;
		this.lastIndex = -1;		// index of last played measure
		this.shouldPlay = true;
		this.repeatOpen = true;
		this.repeatAlternative = 0;
		this.repeatStart = TGDuration.QUARTER_TIME;
		this.repeatEnd = 0;
		this.repeatMove = 0;	// offset (nb of ticks) to add to beat start because of repeats (right shift)
		this.repeatStartIndex = 0;
		this.repeatNumber = 0;
		this.navigationEnabled = (sHeader < 0 && eHeader < 0);
		this.ended = false;
		this.currentJump = null;
		this.executedJumps = new HashSet<Integer>();
	}

	public void process(){
		if (this.currentJump != null) {
			this.processAfterJump();
			return;
		}
		int processedIndex = this.index;
		this.processRepeats();
		if (this.navigationEnabled && this.shouldPlay && this.index == processedIndex + 1) {
			// all repeats are done
			this.processJump(processedIndex);
		}
	}

	/** after a jump, repeats are ignored and only last endings are played */
	private void processAfterJump() {
		int processedIndex = this.index;
		TGMeasureHeader header = this.song.getMeasureHeader(processedIndex);
		this.index ++;
		this.shouldPlay = isLastEnding(processedIndex);
		if (!this.shouldPlay) {
			this.repeatMove -= header.getLength();
			return;
		}
		if (this.currentJump.isAlFine() && header.hasDirection(TGDirection.FINE)) {
			this.ended = true;
			return;
		}
		TGDirection coda = this.currentJump.getCoda();
		if (coda != null && header.hasDirection(coda == TGDirection.CODA ? TGDirection.TO_CODA : TGDirection.TO_DOUBLE_CODA)) {
			int target = findDirection(coda);
			if (target > processedIndex) {
				this.moveTo(target);
				return;
			}
		}
		this.processJump(processedIndex);
	}

	private void processJump(int processedIndex) {
		for (TGDirection direction : this.song.getMeasureHeader(processedIndex).getDirections()) {
			if (direction.isJump() && !this.executedJumps.contains(processedIndex)) {
				int target = (direction.getTarget() == null ? 0 : findDirection(direction.getTarget()));
				if (target >= 0) {
					this.executedJumps.add(processedIndex);
					this.currentJump = direction;
					this.moveTo(target);
					return;
				}
			}
		}
	}

	// this.index is the measure following the last played one
	private void moveTo(int target) {
		TGMeasureHeader last = this.song.getMeasureHeader(this.index - 1);
		this.repeatMove += (last.getStart() + last.getLength()) - this.song.getMeasureHeader(target).getStart();
		this.index = target;
	}

	private int findDirection(TGDirection direction) {
		for (int i = 0; i < this.count; i++) {
			if (this.song.getMeasureHeader(i).hasDirection(direction)) {
				return i;
			}
		}
		return -1;
	}

	private boolean isLastEnding(int measureIndex) {
		// an ending goes on until next ending, or until its repeat close
		int start = measureIndex;
		while (this.song.getMeasureHeader(start).getRepeatAlternative() == 0) {
			if (start == 0 || this.song.getMeasureHeader(start).isRepeatOpen() || this.song.getMeasureHeader(start - 1).getRepeatClose() > 0) {
				return true;
			}
			start --;
		}
		// there is another ending later if this one is closed, and is directly followed by another one
		for (int i = start; i < this.count; i++) {
			if (this.song.getMeasureHeader(i).getRepeatClose() > 0) {
				return (i + 1 >= this.count || this.song.getMeasureHeader(i + 1).getRepeatAlternative() == 0);
			}
			if (i > start && this.song.getMeasureHeader(i).getRepeatAlternative() > 0) {
				return false;
			}
		}
		return true;
	}

	private void processRepeats(){
		TGMeasureHeader header = this.song.getMeasureHeader(this.index);

		// parsing is already finished if measure is after range
		if( this.eHeader >= 0 && header.getNumber() > this.eHeader ) {
			this.shouldPlay = false;
			this.index ++;
			return;
		}

		//Abro repeticion siempre para el primer compas.
		// first measure is default open repeat
		if( (this.sHeader >= 0 && header.getNumber() == this.sHeader ) || header.getNumber() == 1 ){
			this.repeatStartIndex = this.index;
			this.repeatStart = header.getStart();
			this.repeatOpen = true;
		}

		//Por defecto el compas deberia sonar
		// by default measure shall be played
		this.shouldPlay = true;

		//En caso de existir una repeticion nueva,
		//guardo el indice de el compas donde empieza una repeticion
		// if repeat opens, store where it starts
		if (header.isRepeatOpen()) {
			this.repeatStartIndex = this.index;
			this.repeatStart = header.getStart();
			this.repeatOpen = true;

			//Si es la primer vez que paso por este compas
			//Pongo numero de repeticion y final alternativo en cero
			// reset repeat counter if this is the first time this measure is parsed
			if(this.index > this.lastIndex){
				this.repeatNumber = 0;
				this.repeatAlternative = 0;
			}
		}
		else{
			//verifico si hay un final alternativo abierto
			// update current repeat alternative
			if(this.repeatAlternative == 0){
				this.repeatAlternative = header.getRepeatAlternative();
			}
			//Si estoy en un final alternativo.
			//el compas solo puede sonar si el numero de repeticion coincide con el numero de final alternativo.
			// if in an alternative repeat, measure shall only be played if it corresponds to current repeat number
			if (this.repeatOpen && (this.repeatAlternative > 0) && ((this.repeatAlternative & (1 << (this.repeatNumber))) == 0)){
				this.repeatMove -= header.getLength();
				if (header.getRepeatClose() >0){
					this.repeatAlternative = 0;
				}
				this.shouldPlay = false;
			}
		}

		//antes de ejecutar una posible repeticion
		//guardo el indice del ultimo compas tocado
		if (this.shouldPlay) {
			this.lastIndex = Math.max(this.lastIndex,this.index);

			//si hay una repeticion la hago
			// repeat close (ignored if it's the last measure in the loop, UNLESS the repeat open is strictly inside the loop)
			boolean isLastMeasureOfLoop = (this.eHeader >= 0 && header.getNumber() == this.eHeader);
			boolean repeatOpenInsideLoop = (this.song.getMeasureHeader(this.repeatStartIndex).getNumber() > this.sHeader);
			boolean ignoreRepeatClose = (isLastMeasureOfLoop && !repeatOpenInsideLoop);

			if (this.repeatOpen && (header.getRepeatClose() > 0) && !ignoreRepeatClose) {
				if (this.repeatNumber < header.getRepeatClose() || (this.repeatAlternative > 0)) {
					this.repeatEnd = header.getStart() + header.getLength();
					this.repeatMove += this.repeatEnd - this.repeatStart;
					this.index = this.repeatStartIndex - 1;
					this.repeatNumber++;
				} else{
					this.repeatStart = 0;
					this.repeatNumber = 0;
					this.repeatEnd = 0;
					this.repeatOpen = false;
				}
				this.repeatAlternative = 0;
			}
		}
		this.index ++;

		//Verifica si el compas esta dentro del rango.
		// check measure is in loop range (if any loop defined)
		if( (this.sHeader >= 0 && header.getNumber() < this.sHeader) || ( this.eHeader >= 0 && header.getNumber() > this.eHeader ) ){
			this.shouldPlay = false;
		}
		// no repeat move before starting loop (if any)
		if( this.sHeader >= 0 && header.getNumber() < this.sHeader ) {
			this.repeatMove = 0;
		}
	}

	public boolean finished(){
		return (this.ended || this.index >= this.count);
	}

	public boolean shouldPlay(){
		return this.shouldPlay;
	}

	public int getIndex(){
		return this.index;
	}

	public long getRepeatMove(){
		return this.repeatMove;
	}
}
