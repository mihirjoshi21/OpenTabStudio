// Modified for OpenTabStudio on 2027-01-01. The original file is part of TuxGuitar.
package app.tuxguitar.io.synth;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import app.tuxguitar.midi.synth.TGAudioBuffer;
import app.tuxguitar.midi.synth.TGAudioBufferProcessor;
import app.tuxguitar.midi.synth.TGSynthModel;
import app.tuxguitar.midi.synth.TGSynthSettings;
import app.tuxguitar.player.base.MidiChannel;
import app.tuxguitar.player.base.MidiControllers;
import app.tuxguitar.player.base.MidiParameters;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.base.MidiPlayerException;
import app.tuxguitar.player.base.MidiSequenceParser;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

/** Plays a song in memory */
public class TGSynthRenderer {

	private TGContext context;
	private TGSong song;
	private TGSynthAudioSettings settings;
	private MidiSequenceParser parser;
	private byte[] audio;
	private List<Long> ticks;

	public TGSynthRenderer(TGContext context, TGSong song, TGSynthAudioSettings settings) {
		this.context = context;
		this.song = song;
		this.settings = settings;
		this.ticks = new ArrayList<Long>();
	}

	/** @return sound, with TGAudioLine.AUDIO_FORMAT. null if there is nothing to play */
	public byte[] getAudio() {
		return this.audio;
	}

	/** @return tick of the sequence for each audio buffer: all buffers have the same length */
	public List<Long> getTicks() {
		return this.ticks;
	}

	public MidiSequenceParser getParser() {
		return this.parser;
	}

	public void render() throws Exception {
		TGSongManager tgSongManager = new TGSongManager();
		int flags = (MidiSequenceParser.DEFAULT_EXPORT_FLAGS | MidiSequenceParser.ADD_BANK_SELECT | MidiSequenceParser.ADD_GUITAR_NOISES);
		if (this.settings.isMetronome()) {
			flags |= MidiSequenceParser.ADD_METRONOME;
		}
		this.parser = new MidiSequenceParser(this.song, tgSongManager, flags);
		TGSynthSequenceHandler midiSequenceHandler = new TGSynthSequenceHandler(this.song.countTracks() + 2);
		TGChannel metronomeChannel = null;
		if (this.settings.isMetronome() || this.settings.isCountIn()) {
			metronomeChannel = this.createMetronomeChannel(tgSongManager);
			midiSequenceHandler.addControlChange(0, 0, metronomeChannel.getChannelId(), MidiControllers.VOLUME, metronomeChannel.getVolume());
			midiSequenceHandler.addControlChange(0, 0, metronomeChannel.getChannelId(), MidiControllers.EXPRESSION, 127);
			midiSequenceHandler.addControlChange(0, 0, metronomeChannel.getChannelId(), MidiControllers.BANK_SELECT, metronomeChannel.getBank());
			midiSequenceHandler.addProgramChange(0, 0, metronomeChannel.getChannelId(), metronomeChannel.getProgram());
			this.parser.setMetronomeChannelId(metronomeChannel.getChannelId());
			this.parser.setMetronomeVelocity(MidiPlayer.getInstance(this.context).getMetronomeVelocity());
			this.parser.setCountIn(this.settings.isCountIn());
		}
		this.parser.parse(midiSequenceHandler);
		if (midiSequenceHandler.getEvents().isEmpty()) {
			return;
		}
		TGSynthModel synthModel = new TGSynthModel(this.context);
		TGAudioBufferProcessor audioProcessor = new TGAudioBufferProcessor(synthModel);
		ByteArrayOutputStream audioBuffer = new ByteArrayOutputStream();
		TGSynthSequencer sequence = new TGSynthSequencer(synthModel, midiSequenceHandler.getEvents());

		this.loadSynthPrograms(synthModel, this.song);
		if (metronomeChannel != null) {
			synthModel.openChannel(metronomeChannel.getChannelId());
		}

		sequence.start();
		while(!sequence.isEnded()) {
			sequence.dispatchEvents();

			audioProcessor.process();
			audioBuffer.write(audioProcessor.getBuffer().getBuffer(), 0, audioProcessor.getBuffer().getLength());
			this.ticks.add(sequence.getTick());
			sequence.forward();
		}
		this.renderTail(synthModel, audioProcessor, audioBuffer, sequence);
		this.audio = audioBuffer.toByteArray();
	}

	/** repetitions of a delay and a room are heard after the last note. Without effects nothing is added */
	private void renderTail(TGSynthModel synthModel, TGAudioBufferProcessor audioProcessor, ByteArrayOutputStream audioBuffer, TGSynthSequencer sequence) throws MidiPlayerException {
		if (synthModel.isRinging()) {
			sequence.dispatchEvents();	// the last notes end
		}
		int maximum = (int) (TGEffectSettings.MAXIMUM_TAIL * TGAudioBuffer.SAMPLE_RATE / (TGAudioBuffer.BUFFER_SIZE / 2));
		for (int i = 0; i < maximum && synthModel.isRinging(); i++) {
			audioProcessor.process();
			// a delay which does not end by itself fades
			audioProcessor.getBuffer().balance(new float[] { Math.min(1f, 4f * (maximum - i) / maximum), Math.min(1f, 4f * (maximum - i) / maximum) });
			audioBuffer.write(audioProcessor.getBuffer().getBuffer(), 0, audioProcessor.getBuffer().getLength());
			this.ticks.add(sequence.getTick());
		}
	}

	/** metronome has its own channel, volume of percussions has no effect on it */
	private TGChannel createMetronomeChannel(TGSongManager songManager) {
		TGChannel channel = songManager.getFactory().newChannel();
		channel.setChannelId(MidiPlayer.METRONOME_CHANNEL_ID);
		channel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
		channel.setProgram(TGChannel.DEFAULT_PERCUSSION_PROGRAM);
		return channel;
	}

	private void loadSynthPrograms(TGSynthModel tgSynthModel, TGSong tgSong) throws MidiPlayerException {
		TGSynthSettings tgSynthSettings = new TGSynthSettings(this.context);
		tgSynthSettings.loadPrograms(tgSynthModel);

		// Add channels
		Iterator<TGChannel> tgChannels = tgSong.getChannels();
		while( tgChannels.hasNext() ){
			TGChannel tgChannel = tgChannels.next();
			if( tgChannel.getChannelId() > 0 ) {
				MidiChannel midiChannel = tgSynthModel.openChannel(tgChannel.getChannelId());
				// send parameters
				midiChannel.sendParameter(MidiParameters.SENDING_PARAMS, Boolean.TRUE.toString());

				Iterator<TGChannelParameter> parameters = tgChannel.getParameters();
				while( parameters.hasNext() ){
					TGChannelParameter parameter = parameters.next();
					midiChannel.sendParameter(parameter.getKey(), parameter.getValue());
				}

				midiChannel.sendParameter(MidiParameters.SENDING_PARAMS, Boolean.FALSE.toString());
			}
		}
	}
}
