// Modified for OpenTabStudio on 2027-01-01. The original file is part of TuxGuitar.
package app.tuxguitar.midi.synth;

import java.io.IOException;

import app.tuxguitar.player.base.MidiChannel;
import app.tuxguitar.player.base.MidiControllers;
import app.tuxguitar.player.base.MidiParameters;
import app.tuxguitar.player.base.MidiPlayerException;
import app.tuxguitar.player.effects.TGAmpCapture;
import app.tuxguitar.player.effects.TGAmpCaptureAmplifier;
import app.tuxguitar.player.effects.TGEffectChain;
import app.tuxguitar.player.effects.TGEffectFiles;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.player.effects.TGImpulseResponse;
import app.tuxguitar.song.models.TGChannel;

public class TGSynthChannel implements MidiChannel {

	public static final String CUSTOM_PROGRAM_PREFIX = "synth.program";

	private int id;
	private int midiBank;
	private int midiProgram;
	private int volume;
	private int balance;
	private TGSynthModel synthesizer;
	private TGSynthChannelProcessor processor;
	private TGSynthChannelProperties parameters;
	private TGSynthChannelPendingQueue pendingEvents;
	private TGProgram program;
	private boolean customProgram;
	private volatile TGEffectChain effects;	// only created when a song needs it
	private String effectSettings;
	private TGImpulseResponse effectCabinet;
	private TGAmpCapture effectCapture;
	private TGAmpCaptureAmplifier effectAmplifier;

	public TGSynthChannel(TGSynthModel synthesizer, int id){
		this.synthesizer = synthesizer;
		this.id = id;
		this.midiBank = 0;
		this.midiProgram = -1;
		this.volume = TGChannel.DEFAULT_VOLUME;
		this.balance = TGChannel.DEFAULT_BALANCE;
		this.program = new TGProgram();
		this.parameters = new TGSynthChannelProperties();
		this.pendingEvents = new TGSynthChannelPendingQueue(this);
	}

	public int getId(){
		return this.id;
	}

	public TGProgram getProgram() {
		return this.program;
	}

	public void loadProgram(TGProgram program) throws MidiPlayerException {
		this.program.copyFrom(program);
		this.openProcessor();
		this.pendingEvents.dispatch();
	}

	public void updateProgram() {
		this.openProcessor();
	}

	public TGSynthChannelProcessor getProcessor() {
		return this.processor;
	}

	public void openProcessor() {
		if( this.program.getReceiver() != null ) {
			if( this.processor == null ) {
				this.processor = new TGSynthChannelProcessor();
			}
			this.processor.open(this.synthesizer.getContext(), this.program);
		}
	}

	public void closeProcessor(){
		if( this.processor != null ){
			this.processor.close();
			this.processor = null;
			this.pendingEvents.clear();
		}
	}

	public void fillBuffer(TGAudioBuffer buffer){
		if( this.processor != null){
			TGEffectChain effects = this.effects;
			if( effects != null ) {
				effects.setTempo(this.synthesizer.getTempo());
			}
			this.processor.fillBuffer(buffer, effects, this.volume, this.balance);
		}
	}

	public void sendNoteOn(int key, int velocity, int voice, boolean bendMode) throws MidiPlayerException {
		if( this.processor != null && this.processor.getProcessor() != null ) {
			this.processor.getProcessor().sendNoteOn(key, velocity, voice, bendMode);
		}
	}

	public void sendNoteOff(int key, int velocity, int voice, boolean bendMode) throws MidiPlayerException {
		if( this.processor != null && this.processor.getProcessor() != null ) {
			this.processor.getProcessor().sendNoteOff(key, velocity, voice, bendMode);
		}
	}

	public void sendPitchBend(int value, int voice, boolean bendMode) throws MidiPlayerException {
		if( this.processor != null && this.processor.getProcessor() != null ) {
			this.processor.getProcessor().sendPitchBend(value, voice, bendMode);
		} else {
			this.pendingEvents.addPitchBend(value, voice, bendMode);
		}
	}

	public void sendControlChange(int controller, int value) throws MidiPlayerException {
		try{
			if( controller == MidiControllers.BANK_SELECT ){
				if( this.midiBank != value ){
					this.midiBank = value;
					if(!this.customProgram) {
						this.closeProcessor();
					}
				}
			} else if( controller == MidiControllers.VOLUME ){
				this.volume = value;
			} else if( controller == MidiControllers.BALANCE ){
				this.balance = value;
			} else if( this.processor != null && this.processor.getProcessor() != null ) {
				this.processor.getProcessor().sendControlChange(controller, value);
			} else {
				this.pendingEvents.addControlChange(controller, value);
			}
		}catch(Throwable throwable){
			throw new MidiPlayerException(throwable.getMessage(), throwable);
		}
	}

	public void sendProgramChange(int value) throws MidiPlayerException {
		try{
			if( this.midiProgram != value || this.processor == null ){
				this.midiProgram = value;
				if(!this.customProgram) {
					this.loadProgram(this.synthesizer.getProgram(this.midiBank, this.midiProgram));
				}
			}
		}catch(Throwable throwable){
			throw new MidiPlayerException(throwable.getMessage(), throwable);
		}
	}

	public void sendAllNotesOff() throws MidiPlayerException {
		if( this.processor != null && this.processor.getProcessor() != null ) {
			this.processor.getProcessor().sendControlChange(MidiControllers.ALL_NOTES_OFF, 0);
		}
	}

	public void sendParameter(String key, String value) throws MidiPlayerException {
		if( MidiParameters.SENDING_PARAMS.equals(key) ) {
			if( Boolean.valueOf(value)) {
				this.parameters.clear();
			} else {
				this.updateEffects(this.parameters.getValue(TGEffectSettings.PARAMETER));

				TGProgram program = TGProgramPropertiesUtil.getProgram(this.parameters, CUSTOM_PROGRAM_PREFIX);

				this.customProgram = (program != null);
				if( this.customProgram ) {
					this.loadProgram(program);
				} else if(this.midiProgram >= 0){
					this.loadProgram(this.synthesizer.getProgram(this.midiBank, this.midiProgram));
				} else {
					this.closeProcessor();
				}
			}
		} else {
			this.parameters.setValue(key, value);
		}
	}

	private void updateCapture(TGAmpCapture capture) {
		if( capture != this.effectCapture ) {
			try {
				this.effectAmplifier = (capture != null ? new TGAmpCaptureAmplifier(capture, TGAudioBuffer.SAMPLE_RATE) : null);
			} catch (IOException e) {
				this.effectAmplifier = null;	// the usual distortion is used
			}
			this.effectCapture = capture;
		}
	}

	/** amplifier and pedals. They work with any program, also when it is changed in the song */
	private void updateEffects(String text) {
		if( text != null || this.effects != null ) {
			TGEffectSettings settings = TGEffectSettings.parse(text);
			TGImpulseResponse cabinet = TGEffectFiles.getInstance(this.synthesizer.getContext()).findCabinet(settings.getNeededFile());
			TGAmpCapture capture = TGEffectFiles.getInstance(this.synthesizer.getContext()).findCapture(settings.getNeededCapture());
			if( !String.valueOf(text).equals(this.effectSettings) || cabinet != this.effectCabinet || capture != this.effectCapture ) {
				this.updateCapture(capture);
				TGEffectChain effects = (this.effects != null ? this.effects : new TGEffectChain(TGAudioBuffer.SAMPLE_RATE));
				effects.set(settings, cabinet, this.effectAmplifier);
				this.effects = effects;
				this.effectSettings = String.valueOf(text);
				this.effectCabinet = cabinet;
			}
		}
	}

	public boolean isRinging() {
		TGEffectChain effects = this.effects;
		return (this.processor != null && effects != null && effects.isRinging());
	}

	public boolean isBusy() {
		return (this.processor != null && this.processor.isBusy());
	}
}
