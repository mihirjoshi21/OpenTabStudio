// Modified for OpenTabStudio on 2027-01-01. The original file is part of TuxGuitar.
package app.tuxguitar.midi.synth;

import app.tuxguitar.player.base.MidiPlayerException;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.base.MidiSequencer;
import app.tuxguitar.player.impl.sequencer.MidiSequencerImpl;
import app.tuxguitar.util.TGContext;

public class TGSynthesizer extends TGSynthModel {

	private TGSynthThread synthesizerThread;
	private TGSynthSettings settings;

	public TGSynthesizer(TGContext context) {
		super(context);

		this.settings = new TGSynthSettings(context);
		this.synthesizerThread = new TGSynthThread(this);
	}

	public boolean isOpen(){
		return this.synthesizerThread.isRunning();
	}

	public void open() throws MidiPlayerException{
		this.settings.loadPrograms(this);
		this.synthesizerThread.start();
	}

	public void close() throws MidiPlayerException{
		if( this.isOpen() ){
			this.synthesizerThread.stop();
			this.closeChannels();
		}
	}

	/** tempo of the sequencer: it also follows the speed chosen by the user */
	public double getTempo() {
		MidiSequencer sequencer = MidiPlayer.getInstance(this.getContext()).getSequencer();
		if( sequencer instanceof MidiSequencerImpl && ((MidiSequencerImpl) sequencer).getTempo() > 0 ) {
			this.setTempo(((MidiSequencerImpl) sequencer).getTempo());
		}
		return super.getTempo();
	}

	public TGSynthSettings getSettings() {
		return settings;
	}
}
