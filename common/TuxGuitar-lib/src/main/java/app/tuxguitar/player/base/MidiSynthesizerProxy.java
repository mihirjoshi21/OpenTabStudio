// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.player.base;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Default synthesizer, and other ones which are only used by some channels */
public class MidiSynthesizerProxy implements MidiSynthesizer{

	private MidiSynthesizer midiSynthesizer;
	private final Map<Integer, MidiSynthesizer> channelSynthesizers = new HashMap<Integer, MidiSynthesizer>();	// not default ones
	private final Map<MidiChannel, MidiSynthesizer> openChannels = new IdentityHashMap<MidiChannel, MidiSynthesizer>();

	public MidiSynthesizerProxy(){
		super();
	}

	/** @param midiSynthesizer null to use the default one. Channel has to be opened again */
	public void setChannelSynthesizer(int channelId, MidiSynthesizer midiSynthesizer) {
		if (midiSynthesizer == null) {
			this.channelSynthesizers.remove(channelId);
		} else {
			this.channelSynthesizers.put(channelId, midiSynthesizer);
		}
	}

	private MidiSynthesizer getSynthesizer(MidiChannel midiChannel) {
		MidiSynthesizer owner = this.openChannels.get(midiChannel);
		return (owner != null ? owner : this.midiSynthesizer);
	}

	public MidiChannel openChannel(int channelId) throws MidiPlayerException {
		MidiSynthesizer synthesizer = this.channelSynthesizers.get(channelId);
		if (synthesizer == null) {
			synthesizer = this.midiSynthesizer;
		}
		if( synthesizer != null ){
			MidiChannel midiChannel = synthesizer.openChannel(channelId);
			if (midiChannel != null) {
				this.openChannels.put(midiChannel, synthesizer);
			}
			return midiChannel;
		}
		return null;
	}

	public void closeChannel(MidiChannel midiChannel) throws MidiPlayerException {
		MidiSynthesizer synthesizer = this.getSynthesizer(midiChannel);
		if( synthesizer != null ){
			synthesizer.closeChannel(midiChannel);
		}
		this.openChannels.remove(midiChannel);
	}

	public boolean isChannelOpen(MidiChannel midiChannel) throws MidiPlayerException {
		MidiSynthesizer synthesizer = this.getSynthesizer(midiChannel);
		if( synthesizer != null ){
			return synthesizer.isChannelOpen(midiChannel);
		}
		return false;
	}

	public boolean isBusy() throws MidiPlayerException {
		for (MidiSynthesizer synthesizer : this.channelSynthesizers.values()) {
			if (synthesizer.isBusy()) {
				return true;
			}
		}
		if( this.midiSynthesizer != null ){
			return this.midiSynthesizer.isBusy();
		}
		return false;
	}

	public MidiSynthesizer getMidiSynthesizer() {
		return this.midiSynthesizer;
	}

	public void setMidiSynthesizer(MidiSynthesizer midiSynthesizer) {
		this.midiSynthesizer = midiSynthesizer;
	}
}
