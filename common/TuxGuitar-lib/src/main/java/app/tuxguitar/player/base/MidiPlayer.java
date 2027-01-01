// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.player.base;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import app.tuxguitar.document.TGDocumentManager;
import app.tuxguitar.event.TGEventListener;
import app.tuxguitar.event.TGEventManager;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.thread.TGThreadLoop;
import app.tuxguitar.thread.TGThreadManager;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGLock;
import app.tuxguitar.util.TGMessagesManager;
import app.tuxguitar.util.singleton.TGSingletonFactory;
import app.tuxguitar.util.singleton.TGSingletonUtil;

public class MidiPlayer{

	public static final int MAX_VOLUME = 10;
	public static final int DEFAULT_METRONOME_VOLUME = 75;
	public static final int METRONOME_CHANNEL_ID = 127;	// not used by channels of a song. Sequencers store it in one byte
	public static final String PARAMETER_OUTPUT_PORT = "output-port";
	private static final long TIMER_DELAY = 10;

	private TGContext context;
	private MidiSequencer sequencer;
	private MidiSynthesizerProxy synthesizerProxy;
	private MidiChannelRouter channelRouter;
	private MidiTransmitter outputTransmitter;
	private MidiOutputPort outputPort;
	private MidiPlayerMode mode;
	private MidiPlayerCountDown countDown;
	private String sequencerKey;
	private String outputPortKey;
	private List<MidiOutputPortProvider> outputPortProviders;
	private List<MidiSequencerProvider> sequencerProviders;
	private int volume;
	private int metronomeVolume;	// percent
	private final Map<String, MidiOutputPort> channelPorts = new TreeMap<String, MidiOutputPort>();	// ports used by some channels only
	private final Map<Integer, String> channelPortKeys = new TreeMap<Integer, String>();	// port of these channels
	private TGChannel metronomeChannel;	// only used when the song has no percussion channel
	private final List<int[]> previewNotes = new ArrayList<int[]>();	// notes (channel, key) played while editing
	private boolean running;
	private boolean paused;
	private boolean changeTickPosition;
	private boolean metronomeEnabled;
	private int metronomeTrack;
	private int infoTrack;
	private int loopSHeader;
	private int loopEHeader;
	private TGBeat selectionStartBeat;
	private TGBeat selectionEndBeat;
	private boolean isNewSelection;
	private long startTick = TGDuration.QUARTER_TIME;
	private Long selectionStartTick = null;
	private long loopSPosition;
	private boolean anySolo;
	protected long tickLength;
	protected long tickPosition;
	private boolean tryOpenFistDevice;
	private TreeMap<Long, TGTempo> tempoMap;	// ordered map of ticks where tempo changes
	private TreeMap<Long, Long> timestampMap;	// ordered map of timestamps (ms) where tempo changes, not considering tempo defined by player mode
	private MidiAudioSync audioSync;	// null if there is no audio track
	private TreeMap<Long, int[]> playedMeasures;	// tick, index and occurrence of measures
	protected TGLock lock;

	private MidiPlayer(TGContext context) {
		this.context = context;
		this.lock = new TGLock(context);
		this.volume = MAX_VOLUME;
		this.metronomeVolume = DEFAULT_METRONOME_VOLUME;
		this.outputPortProviders = new ArrayList<MidiOutputPortProvider>();
		this.sequencerProviders = new ArrayList<MidiSequencerProvider>();
		this.tryOpenFistDevice = false;
		this.tempoMap = new TreeMap<Long, TGTempo>();
		this.timestampMap = new TreeMap<Long, Long>();
		this.playedMeasures = new TreeMap<Long, int[]>();
		this.reset();
	}

	public void lock() {
		this.lock.lock();
	}

	public void unlock() {
		this.lock.unlock();
	}

	public void reset(){
		try {
			this.lock();

			this.stop();
			this.tickPosition = this.startTick;
			this.setChangeTickPosition(false);
		} finally {
			this.unlock();
		}
	}

	public void close(){
		try {
			this.lock();

			this.closeSequencer();
			this.closeOutputPort();
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void stopSequencer() {
		try {
			this.lock();

			if( this.getSequencer().isRunning() ){
				this.getSequencer().stop();
			}
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void stop(boolean paused) {
		try {
			this.lock();

			this.setPaused(paused);
			this.stopSequencer();
			this.setRunning(false);
		} finally {
			this.unlock();
		}
	}

	public void stop() {
		try {
			this.lock();

			this.stop(false);
		} finally {
			this.unlock();
		}
	}

	public void pause(){
		try {
			this.lock();

			this.stop(true);
		} finally {
			this.unlock();
		}
	}

	public synchronized void play() throws MidiPlayerException{
		try {
			this.lock();

			final boolean notifyStarted = (!this.isRunning());
			this.setRunning(true);
			this.stopSequencer();
			this.checkDevices();
			this.stopPreview();
			if (this.selectionStartBeat != null && !this.isPaused()) {
				this.isNewSelection = true;
			}
			this.setPaused(false);
			this.updateLoop(true);
			this.addSequence();
			this.updateTracks();
			this.updateChannels();
			this.setMetronomeEnabled(isMetronomeEnabled());
			this.getCountDown().setTempoPercent(getMode().getCurrentPercent());
			this.changeTickPosition();
			if (this.selectionStartBeat==null || this.selectionEndBeat==null) {
				// nothing selected
				this.selectionStartTick = null;
				this.startTick = this.tickPosition;
			} else {
				if (this.selectionStartTick == null) {
					this.selectionStartTick = this.tickPosition;
					this.startTick = this.tickPosition;
				}
			}

			TGThreadManager.getInstance(this.context).start(new Runnable() {
				public void run() {
					runPlayStartWhenReady(notifyStarted);
				}
			});
		}catch (Throwable throwable) {
			this.reset();
			throw new MidiPlayerException(throwable.getMessage(),throwable);
		}finally{
			this.unlock();
		}
	}

	public void runPlayStartWhenReady(final boolean notifyStarted) {
		TGThreadManager.getInstance(this.context).loop(new TGThreadLoop() {
			public Long process() {
				return (runPlayStartWhenReadyProcess(notifyStarted) ? BREAK : 0l);
			}
		});
	}

	public boolean runPlayStartWhenReadyProcess(boolean notifyStarted) {
		try {
			if(!this.getSynthesizerProxy().isBusy()) {
				this.runPlayStartProcess(notifyStarted);

				return true;
			}
		} catch (Throwable throwable) {
			this.reset();

			throwable.printStackTrace();
		}
		return false;
	}

	public void runPlayStartProcess(boolean notifyStarted) {
		try {
			// Start
			if( notifyStarted ){
				this.notifyStarted();
			}

			if( this.getCountDown().isEnabled() ){
				this.notifyCountDownStarted();
				this.getCountDown().start();
				this.notifyCountDownStopped();
			}

			try {
				this.lock();
				if( this.isRunning() ){
					if( this.isChangeTickPosition() ){
						this.changeTickPosition();
					}
					this.getSequencer().start();
				}

				this.tickLength = getSequencer().getTickLength();
				this.tickPosition = getSequencer().getTickPosition();
			} finally {
				this.unlock();
			}

			// Play loop
			runPlayLoop();
		}catch (Throwable throwable) {
			this.reset();

			throwable.printStackTrace();
		}
	}

	public void runPlayLoop() {
		TGThreadManager.getInstance(this.context).loop(new TGThreadLoop() {
			public Long process() {
				return (runPlayLoopProcess() ? TIMER_DELAY : BREAK);
			}
		});
	}

	public boolean runPlayLoopProcess() {
		try {
			// Play loop
			try {
				this.lock();	// sequencer may be restarted by another thread

				if( this.getSequencer().isRunning() && this.isRunning()) {
					if( this.isChangeTickPosition()) {
						this.changeTickPosition();
					}
					this.tickPosition = getSequencer().getTickPosition();
					return true;
				}
			} finally {
				this.unlock();
			}
			runPlayEndProcess();
		}catch (Throwable throwable) {
			this.reset();

			throwable.printStackTrace();
		}
		return false;
	}

	public void runPlayEndProcess() {
		try {
			// Finish
			try {
				this.lock();
				if( this.isRunning()){
					if( this.tickPosition >= (this.tickLength - (TGDuration.QUARTER_TIME / 2) )){
						this.finish();
					} else {
						this.stop(isPaused());
					}
				}

				if(!this.isRunning() ){
					this.notifyStopped();
				}
			} finally {
				this.unlock();
			}
		}catch (Throwable throwable) {
			this.reset();

			throwable.printStackTrace();
		}
	}

	private void finish() throws MidiPlayerException{
		try {
			this.lock();

			if( this.getMode().isLoop() ){
				this.isNewSelection = false;
				this.stopSequencer();
				this.setTickPosition(TGDuration.QUARTER_TIME);
				this.getMode().notifyLoop();
				this.notifyLoop();
				this.play();

				return;
			}
			this.reset();
		} finally {
			this.unlock();
		}
	}

	public void updateLoop( boolean force ){
		try {
			this.lock();

			if( force || !this.isRunning() ){
				this.loopSHeader = -1;
				this.loopEHeader = -1;
				this.loopSPosition = TGDuration.QUARTER_TIME;
				int hCount = this.getSong().countMeasureHeaders();
				if( getMode().isLoop() && (this.selectionStartBeat==null || this.selectionEndBeat==null)){
					this.loopSHeader = ( getMode().getLoopSHeader() <= hCount ? getMode().getLoopSHeader() : -1 ) ;
					this.loopEHeader = ( getMode().getLoopEHeader() <= hCount ? getMode().getLoopEHeader() : -1 ) ;
				} else if (this.selectionStartBeat!=null && this.selectionEndBeat!=null) {
					this.loopSHeader = this.selectionStartBeat.getMeasure().getNumber();
					this.loopEHeader = this.selectionEndBeat.getMeasure().getNumber();
				}
				if( this.loopSHeader > 0 && this.loopSHeader <= hCount ){
					TGMeasureHeader header = this.getSongManager().getMeasureHeader( getSong(), this.loopSHeader );
					if( header != null ){
						this.loopSPosition = header.getStart();
						if (this.selectionStartBeat != null && this.selectionEndBeat != null) {
							this.loopSPosition = this.selectionStartBeat.getStart();
						}
					}
				}
			}
		} finally {
			this.unlock();
		}
	}

	public void checkDevices() throws Throwable {
		try {
			this.lock();

			this.getSequencer().check();
			if( this.getOutputPort() != null ){
				this.getOutputPort().check();
			}
		} finally {
			this.unlock();
		}
	}

	public int getVolume() {
		try {
			this.lock();

			return this.volume;
		} finally {
			this.unlock();
		}
	}

	public void setVolume(int volume) {
		try {
			this.lock();

			this.volume = volume;
			if (this.isRunning()) {
				this.updateChannels();
			}
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void setRunning(boolean running) {
		try {
			this.lock();

			this.running = running;
		} finally {
			this.unlock();
		}
	}

	public boolean isRunning() {
		try {
			this.lock();

			return (this.running || this.getSequencer().isRunning());
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
		return false;
	}

	private boolean isPaused() {
		try {
			this.lock();

			return this.paused;
		} finally {
			this.unlock();
		}
	}

	private void setPaused(boolean paused) {
		try {
			this.lock();

			this.paused = paused;
		} finally {
			this.unlock();
		}
	}

	protected boolean isChangeTickPosition() {
		try {
			this.lock();

			return this.changeTickPosition;
		} finally {
			this.unlock();
		}
	}

	private void setChangeTickPosition(boolean changeTickPosition) {
		try {
			this.lock();

			this.changeTickPosition = changeTickPosition;
		} finally {
			this.unlock();
		}
	}

	public void setTickPosition(long position) {
		try {
			this.lock();

			this.tickPosition = position;
			this.setChangeTickPosition(true);
		} finally {
			this.unlock();
		}
	}

	public long getTickPosition() {
		try {
			this.lock();

			return this.tickPosition;
		} finally {
			this.unlock();
		}
	}

	public TGTempo getCurrentTempo() {
		try {
			this.lock();
			Map.Entry<Long, TGTempo> lastTempo = this.tempoMap.floorEntry(this.tickPosition);

			return lastTempo == null ? null : lastTempo.getValue();
		} finally {
			this.unlock();
		}
	}

	// does not consider tempo alteration defined in player mode
	public Long getCurrentTimestamp() {
		try {
			this.lock();
			Map.Entry<Long, TGTempo> lastTempo = this.tempoMap.floorEntry(this.tickPosition);
			Map.Entry<Long, Long> lastTimestamp = this.timestampMap.floorEntry(this.tickPosition);
			if (lastTimestamp == null) {
				return null;
			}
			long t = lastTimestamp.getValue();
			return t + lastTempo.getValue().getTicksInMillis(this.tickPosition - lastTempo.getKey());
		} finally {
			this.unlock();
		}
	}


	/** time of the audio track at the current position, in ms. Null if it shall not be played */
	public Double getAudioTime() {
		try {
			this.lock();
			if (this.audioSync == null || !this.running || !this.getSequencer().isRunning() || this.isChangeTickPosition()) {
				return null;
			}
			long tick = this.getSequencer().getTickPosition();
			Map.Entry<Long, int[]> measure = this.playedMeasures.floorEntry(tick);
			return (measure == null ? null : this.audioSync.getTime(measure.getValue()[0], measure.getValue()[1], tick - measure.getKey()));
		} catch (MidiPlayerException e) {
			return null;
		} finally {
			this.unlock();
		}
	}

	protected void changeTickPosition(){
		try {
			this.lock();
			if( this.isRunning()){
				if (this.isNewSelection && this.selectionStartBeat!=null && this.selectionEndBeat!=null) {
					this.tickPosition = this.selectionStartBeat.getStart();
					this.isNewSelection = false;
				}
				else if( this.tickPosition < this.getLoopSPosition() ){
					this.tickPosition = this.getLoopSPosition();
				}
				this.getSequencer().setTickPosition(this.tickPosition);
			}
			setChangeTickPosition(false);
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void addSequence() {
		try{
			this.lock();

			MidiSequenceParser midiSequenceParser = new MidiSequenceParser(this.getSong(), this.getSongManager(), MidiSequenceParser.DEFAULT_PLAY_FLAGS);
			midiSequenceParser.setTempoPercent(getMode().getCurrentPercent());
			if (this.selectionEndBeat!=null) {
				midiSequenceParser.setSHeader( selectionStartBeat.getMeasure().getNumber() );
				midiSequenceParser.setEHeader( selectionEndBeat.getMeasure().getNumber() );
				midiSequenceParser.setRange( selectionStartBeat.getStart(), getEnd(selectionEndBeat) );
			} else {
				midiSequenceParser.setSHeader( getLoopSHeader() );
				midiSequenceParser.setEHeader( getLoopEHeader() );
			}
			boolean audioEnabled = (this.getSong().getAudioTrack() != null && this.getSong().getAudioTrack().isEnabled());
			this.audioSync = (audioEnabled ? new MidiAudioSync(this.getSong(), this.getSongManager()) : null);
			midiSequenceParser.setAudioSync(this.audioSync);
			midiSequenceParser.setMetronomeChannelId(getPercussionChannelId());
			midiSequenceParser.setMetronomeVelocity(getMetronomeVelocity());
			midiSequenceParser.parse(getSequencer().createSequence(this.getSong().countTracks() + 2));
			this.playedMeasures.clear();
			int[] occurrences = new int[this.getSong().countMeasureHeaders()];
			for (long[] measure : midiSequenceParser.getPlayedMeasures()) {
				this.playedMeasures.put(measure[1], new int[] {(int) measure[0], occurrences[(int) measure[0]]++});
			}
			this.tempoMap = midiSequenceParser.getTempoMap();
			this.timestampMap = midiSequenceParser.getTimestampMap();
			this.infoTrack = midiSequenceParser.getInfoTrack();
			this.metronomeTrack = midiSequenceParser.getMetronomeTrack();
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void resetChannels() {
		try {
			this.lock();

			this.closeChannels();
			this.updateChannels();
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void closeChannels() throws MidiPlayerException{
		try {
			this.lock();

			// Remove all channels.
			Iterator<Integer> iterator = getChannelRouter().getMidiChannelIds().iterator();
			while( iterator.hasNext() ){
				int channelId = iterator.next().intValue();

				this.getSynthesizerProxy().closeChannel(getChannelRouter().getMidiChannel(channelId));
				this.getChannelRouter().removeMidiChannel(channelId);
			}
		} finally {
			this.unlock();
		}
	}

	public void updateChannels() throws MidiPlayerException {
		try {
			this.lock();

			// channels of the song, and channel of the metronome if there is no percussion
			Map<Integer, TGChannel> channels = new java.util.LinkedHashMap<Integer, TGChannel>();
			Iterator<TGChannel> songChannels = this.getSong().getChannels();
			while( songChannels.hasNext() ){
				TGChannel songChannel = songChannels.next();
				channels.put(songChannel.getChannelId(), songChannel);
			}
			if( this.getPercussionChannelId() == METRONOME_CHANNEL_ID ){
				channels.put(METRONOME_CHANNEL_ID, this.getMetronomeChannel());
			}

			// Remove unused channels.
			List<Integer> oldChannelIds = getChannelRouter().getMidiChannelIds();
			Iterator<Integer> iterator = oldChannelIds.iterator();
			while( iterator.hasNext() ){
				int channelId = iterator.next().intValue();

				boolean removableChannel = !channels.containsKey(channelId);
				if(!removableChannel ){
					MidiChannel midiChannel = getChannelRouter().getMidiChannel(channelId);
					if( midiChannel != null ){
						removableChannel = (!this.getSynthesizerProxy().isChannelOpen(midiChannel));
					}
				}

				if( !removableChannel && !getOutputPortKey(channels.get(channelId)).equals(this.channelPortKeys.getOrDefault(channelId, "")) ){
					removableChannel = true;	// another port was selected
				}

				if( removableChannel ){
					this.getSynthesizerProxy().closeChannel(getChannelRouter().getMidiChannel(channelId));
					this.getChannelRouter().removeMidiChannel(channelId);
				}
			}

			// Add channels
			List<Integer> newChannelIds = getChannelRouter().getMidiChannelIds();
			Iterator<TGChannel> tgChannels = channels.values().iterator();
			while( tgChannels.hasNext() ){
				TGChannel tgChannel = tgChannels.next();
				if(!newChannelIds.contains(Integer.valueOf(tgChannel.getChannelId())) ){
					this.selectOutputPort(tgChannel);
					MidiChannel midiChannel = this.getSynthesizerProxy().openChannel(tgChannel.getChannelId());
					if( midiChannel != null ){
						this.getChannelRouter().addMidiChannel(tgChannel.getChannelId(), midiChannel);
					}
				}
			}

			// Update channels
			tgChannels = channels.values().iterator();
			while( tgChannels.hasNext() ){
				this.updateChannel(tgChannels.next());
			}
		} finally {
			this.unlock();
		}
	}

	/** key of the port chosen for this channel, empty if it is the default one */
	public static String getOutputPortKey(TGChannel channel) {
		Iterator<TGChannelParameter> parameters = channel.getParameters();
		while (parameters.hasNext()) {
			TGChannelParameter parameter = parameters.next();
			if (PARAMETER_OUTPUT_PORT.equals(parameter.getKey()) && parameter.getValue() != null) {
				return parameter.getValue();
			}
		}
		return "";
	}

	/** @param key empty to use the default port */
	public void setOutputPortKey(TGChannel channel, String key) {
		try {
			this.lock();

			TGChannelParameter found = null;
			for (int i = channel.countParameters() - 1; i >= 0; i--) {
				if (PARAMETER_OUTPUT_PORT.equals(channel.getParameter(i).getKey())) {
					found = channel.getParameter(i);
					if (key.isEmpty()) {
						channel.removeParameter(i);
					}
				}
			}
			if (!key.isEmpty()) {
				if (found == null) {
					found = this.getSongManager().getFactory().newChannelParameter();
					found.setKey(PARAMETER_OUTPUT_PORT);
					channel.addParameter(found);
				}
				found.setValue(key);
			}
			this.updateChannels();
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	/** if the port is not available (other computer, device not connected), the default one is used */
	private void selectOutputPort(TGChannel channel) {
		String key = getOutputPortKey(channel);
		MidiSynthesizer synthesizer = null;
		if (!key.isEmpty() && !this.isOutputPortOpen(key)) {
			try {
				MidiOutputPort port = this.channelPorts.get(key);
				if (port == null) {
					for (MidiOutputPort available : this.listOutputPorts()) {
						if (port == null && key.equals(available.getKey())) {
							port = available;
						}
					}
					if (port != null) {
						port.open();
						this.channelPorts.put(key, port);
					}
				}
				synthesizer = (port == null ? null : port.getSynthesizer());
			} catch (Throwable throwable) {
				throwable.printStackTrace();
			}
		}
		this.getSynthesizerProxy().setChannelSynthesizer(channel.getChannelId(), synthesizer);
		this.channelPortKeys.put(channel.getChannelId(), key);
	}

	public void updateChannel(TGChannel channel) {
		try {
			this.lock();

			this.updateParameters(channel);
			this.updateProgram(channel);
			this.updateController(channel);
			this.updateDefaultControllers(channel);
		} finally {
			this.unlock();
		}
	}

	private void updateParameters(TGChannel tgChannel) {
		try {
			this.lock();
			this.updateParameter(tgChannel, MidiParameters.SENDING_PARAMS, Boolean.TRUE.toString());

			Iterator<TGChannelParameter> parameters = tgChannel.getParameters();
			while( parameters.hasNext() ){
				TGChannelParameter tgChannelParameter = parameters.next();
				this.updateParameter(tgChannel, tgChannelParameter.getKey(), tgChannelParameter.getValue());
			}

			this.updateParameter(tgChannel, MidiParameters.SENDING_PARAMS, Boolean.FALSE.toString());
		} finally {
			this.unlock();
		}
	}

	private void updateParameter(TGChannel tgChannel, String key, String value){
		try {
			this.lock();

			getOutputTransmitter().sendParameter(tgChannel.getChannelId(), key, value);
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	private void updateProgram(TGChannel channel) {
		try {
			this.lock();

			this.updateProgram(channel.getChannelId(), channel.getBank(), channel.getProgram());
		} finally {
			this.unlock();
		}
	}

	private void updateProgram(int channelId, int bank, int program) {
		try {
			this.lock();

			if( bank >= 0 && bank <= 128 ){
				getOutputTransmitter().sendControlChange(channelId, MidiControllers.BANK_SELECT, bank);
			}
			if( program >= 0 && program <= 127 ){
				getOutputTransmitter().sendProgramChange(channelId, program);
			}
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	private void updateController(TGChannel channel) {
		try{
			this.lock();

			int volume = (int)((this.getVolume() / 10.00) * channel.getVolume());
			int balance = channel.getBalance();
			int chorus = channel.getChorus();
			int reverb = channel.getReverb();
			int phaser = channel.getPhaser();
			int tremolo = channel.getTremolo();

			updateController(channel.getChannelId(),volume,balance,chorus,reverb,phaser,tremolo,127);
		} finally {
			this.unlock();
		}
	}

	private void updateController(int channelId, int volume, int balance, int chorus, int reverb, int phaser, int tremolo, int expression) {
		try{
			this.lock();

			getOutputTransmitter().sendControlChange(channelId,MidiControllers.VOLUME,volume);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.BALANCE,balance);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.CHORUS,chorus);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.REVERB,reverb);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.PHASER,phaser);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.TREMOLO,tremolo);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.EXPRESSION,expression);
			// playback may have been stopped during a wah
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.FILTER_RESONANCE,64);
			getOutputTransmitter().sendControlChange(channelId,MidiControllers.FILTER_FREQUENCY,64);
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	private void updateDefaultControllers(TGChannel tgChannel){
		try {
			this.lock();

			getOutputTransmitter().sendControlChange(tgChannel.getChannelId(),MidiControllers.RPN_MSB,0);
			getOutputTransmitter().sendControlChange(tgChannel.getChannelId(),MidiControllers.RPN_LSB,0);
			getOutputTransmitter().sendControlChange(tgChannel.getChannelId(),MidiControllers.DATA_ENTRY_MSB,12);
			getOutputTransmitter().sendControlChange(tgChannel.getChannelId(),MidiControllers.DATA_ENTRY_LSB, 0);
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void updateTracks() {
		try{
			this.lock();

			this.anySolo = false;

			Iterator<TGTrack> tracksIt = this.getSong().getTracks();
			while( tracksIt.hasNext() ){
				TGTrack track = tracksIt.next();
				this.updateTrack(track);
				this.anySolo = ((!this.anySolo)?track.isSolo():this.anySolo);
			}

			this.afterUpdate();
		} finally {
			this.unlock();
		}
	}

	private void updateTrack(TGTrack track) {
		try{
			this.lock();

			this.getSequencer().setMute(track.getNumber(),track.isMute());
			this.getSequencer().setSolo(track.getNumber(),track.isSolo());
		}catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	private void afterUpdate(){
		try {
			this.lock();

			this.getSequencer().setSolo(this.infoTrack,this.anySolo);
			this.getSequencer().setSolo(this.metronomeTrack,(isMetronomeEnabled() && this.anySolo));
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public boolean isMetronomeEnabled() {
		return this.metronomeEnabled;
	}

	public void setMetronomeEnabled(boolean metronomeEnabled) {
		try {
			this.lock();

			this.metronomeEnabled = metronomeEnabled;
			this.getSequencer().setMute(this.metronomeTrack,!isMetronomeEnabled());
			this.getSequencer().setSolo(this.metronomeTrack,(isMetronomeEnabled() && this.anySolo));
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void playBeat(TGBeat beat) {
		try {
			this.lock();

			List<TGNote> notes = new ArrayList<TGNote>();
			for( int v = 0; v < beat.countVoices(); v ++){
				notes.addAll( beat.getVoice(v).getNotes() );
			}
			this.playBeat(beat.getMeasure().getTrack(), notes);
		} finally {
			this.unlock();
		}
	}

	public void playBeat(TGTrack track, List<TGNote> notes) {
		try {
			this.lock();

			TGChannel tgChannel = this.getSongManager().getChannel(getSong(), track.getChannelId());
			if( tgChannel != null ){
				final int channelId = tgChannel.getChannelId();
				final int bank = tgChannel.getBank();
				final int program = tgChannel.getProgram();
				final int volume = (int)((this.getVolume() / 10.00) * tgChannel.getVolume());
				final int balance = tgChannel.getBalance();
				final int chorus = tgChannel.getChorus();
				final int reverb = tgChannel.getReverb();
				final int phaser = tgChannel.getPhaser();
				final int tremolo = tgChannel.getTremolo();
				final int size = notes.size();
				final int[][] beat = new int[size][2];
				for(int i = 0; i < size; i ++){
					TGNote note = notes.get(i);
					beat[i][0] = track.getPlayedOffset() + (note.getValue() + track.getStrings().get(note.getString() - 1).getValue());
					beat[i][1] = note.getVelocity();
				}

				TGThreadManager.getInstance(this.context).start(new Runnable() {
					public void run() {
						MidiPlayer.this.playBeat(channelId, bank, program, volume, balance, chorus, reverb, phaser, tremolo, beat);
					}
				});
			}
		} finally {
			this.unlock();
		}
	}

	public void playBeat(int channelId, int bank, int program, int volume, int balance, int chorus, int reverb, int phaser, int tremolo, int[][] beat) {
		this.playBeat(channelId, bank, program, volume, balance, chorus, reverb, phaser, tremolo, beat,500,0);
	}

	public void playBeat(int channelId, int bank, int program, int volume, int balance, int chorus, int reverb, int phaser, int tremolo, int[][] beat, long duration, int interval) {
		try {
			this.updateChannels();

			Object sync = new Object();

			int[][] notes = new int[beat.length][];
			for(int i = 0; i < beat.length; i ++){
				notes[i] = new int[] {channelId, beat[i][0]};
				synchronized (this.previewNotes) {
					this.getOutputTransmitter().sendNoteOn(channelId,beat[i][0], beat[i][1], -1, false);
					this.previewNotes.add(notes[i]);
				}

				if( interval > 0 ){
					synchronized (sync) {
						sync.wait(interval);
					}
				}
			}

			synchronized (sync) {
				sync.wait(duration);
			}

			for(int i = 0; i < beat.length; i ++){
				this.stopPreview(notes[i]);
			}
		} catch (Throwable throwable) {
			throwable.printStackTrace();
		}
	}

	/** stop one note, unless it was already done because the song started: the same note may be playing in the song */
	private void stopPreview(int[] note) throws MidiPlayerException {
		synchronized (this.previewNotes) {
			for (int i = 0; i < this.previewNotes.size(); i++) {
				if (this.previewNotes.get(i) == note) {
					this.previewNotes.remove(i);
					this.getOutputTransmitter().sendNoteOff(note[0], note[1], 0, -1, false);
					return;
				}
			}
		}
	}

	private void stopPreview() throws MidiPlayerException {
		synchronized (this.previewNotes) {
			for (int[] note : new ArrayList<int[]>(this.previewNotes)) {
				this.stopPreview(note);
			}
		}
	}

	/** take changes (speed, loop, volume of metronome) into account while playing */
	public void refresh() {
		try {
			this.lock();

			if (this.running && this.getSequencer().isRunning()) {
				long position = (this.isChangeTickPosition() ? this.tickPosition : this.getSequencer().getTickPosition());
				this.getSequencer().stop();
				this.updateLoop(true);
				this.addSequence();
				this.updateTracks();
				this.setMetronomeEnabled(this.isMetronomeEnabled());
				this.tickPosition = Math.max(position, this.getLoopSPosition());
				this.getSequencer().setTickPosition(this.tickPosition);
				this.setChangeTickPosition(false);
				this.getSequencer().start();
				this.tickLength = this.getSequencer().getTickLength();
			}
		} catch (MidiPlayerException e) {
			e.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	private static long getEnd(TGBeat beat) {
		TGBeat next = null;
		for (TGBeat other : beat.getMeasure().getBeats()) {
			if (other.getStart() > beat.getStart() && (next == null || other.getStart() < next.getStart())) {
				next = other;
			}
		}
		return (next == null ? beat.getMeasure().getStart() + beat.getMeasure().getLength() : next.getStart());
	}

	public int getMetronomeVolume() {
		return this.metronomeVolume;
	}

	/** @param percent 0 to 100 */
	public void setMetronomeVolume(int percent) {
		int volume = Math.max(0, Math.min(100, percent));
		if (volume != this.metronomeVolume) {
			this.metronomeVolume = volume;
			this.refresh();
		}
	}

	public int getMetronomeVelocity() {
		return Math.round(this.metronomeVolume * 127 / 100f);
	}

	private TGChannel getMetronomeChannel() {
		if (this.metronomeChannel == null) {
			this.metronomeChannel = this.getSongManager().getFactory().newChannel();
			this.metronomeChannel.setChannelId(METRONOME_CHANNEL_ID);
			this.metronomeChannel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
			this.metronomeChannel.setProgram(TGChannel.DEFAULT_PERCUSSION_PROGRAM);
			this.metronomeChannel.setVolume(TGChannel.MAX_VOLUME);
		}
		return this.metronomeChannel;
	}

	/** channel of percussions. If there is none, it is a channel which is not part of the song */
	public int getPercussionChannelId(){
		try {
			this.lock();

			Iterator<TGChannel> tgChannels = this.getSong().getChannels();
			while( tgChannels.hasNext() ){
				TGChannel tgChannel = tgChannels.next();
				if( tgChannel.isPercussionChannel() ){
					return tgChannel.getChannelId();
				}
			}
			return METRONOME_CHANNEL_ID;
		} finally {
			this.unlock();
		}
	}

	public boolean loadSequencer(MidiSequencer sequencer){
		try {
			this.lock();

			this.closeSequencer();
			this.sequencer = sequencer;
			this.sequencer.open();
			this.sequencer.setTransmitter( getOutputTransmitter() );
		} catch(Throwable throwable){
			this.sequencer = null;

			return false;
		} finally {
			this.unlock();
		}
		return true;
	}

	public boolean loadOutputPort(MidiOutputPort port){
		try {
			this.lock();

			this.closeOutputPort();
			this.outputPort = port;
			this.outputPort.open();
			this.getSynthesizerProxy().setMidiSynthesizer(this.outputPort.getSynthesizer());
		} catch(Throwable throwable) {
			this.outputPort = null;

			return false;
		} finally {
			this.unlock();
		}
		return true;
	}

	public void openOutputPort(String key) {
		try {
			this.lock();

			this.openOutputPort(key, false);
		} finally {
			this.unlock();
		}
	}

	public void openOutputPort(String key, boolean tryFirst) {
		try {
			this.lock();

			this.outputPortKey = key;
			this.openOutputPort(listOutputPorts(),tryFirst);
		} finally {
			this.unlock();
		}
	}

	public void openOutputPort(List<MidiOutputPort> ports, boolean tryFirst) {
		try {
			this.lock();

			if(this.outputPortKey != null && !this.isOutputPortOpen(this.outputPortKey)){
				this.closeOutputPort();
				for(int i = 0; i < ports.size(); i ++){
					MidiOutputPort port = ports.get(i);
					if(port.getKey().equals(this.outputPortKey)){
						if(this.loadOutputPort(port)){
							return;
						}
					}
				}
			}
			if(getOutputPort() == null && !ports.isEmpty() && tryFirst){
				this.loadOutputPort(ports.get(0));
			}
		} catch(Throwable throwable){
			throwable.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void openSequencer(String key) {
		try {
			this.lock();

			this.openSequencer(key, false);
		} finally {
			this.unlock();
		}
	}

	public void openSequencer(String key, boolean tryFirst) {
		try {
			this.lock();

			this.sequencerKey = key;
			this.openSequencer(listSequencers(),tryFirst);
		} catch(Throwable throwable){
			throwable.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public void openSequencer(List<MidiSequencer> sequencers ,boolean tryFirst) throws MidiPlayerException {
		try {
			this.lock();

			if(this.sequencerKey != null && !this.isSequencerOpen(this.sequencerKey)){
				this.closeSequencer();
				for(int i = 0; i < sequencers.size(); i ++){
					MidiSequencer sequencer = sequencers.get(i);
					if(sequencer.getKey().equals(this.sequencerKey)){
						if(this.loadSequencer(sequencer)){
							return;
						}
					}
				}
			}

			if(getSequencer() instanceof MidiSequencerEmpty && !sequencers.isEmpty() && tryFirst){
				this.loadSequencer(sequencers.get(0));
			}

		} catch(Throwable throwable){
			throw new MidiPlayerException(throwable.getMessage(),throwable);
		} finally {
			this.unlock();
		}
	}

	public List<MidiOutputPort> listOutputPorts() {
		try {
			this.lock();

			List<MidiOutputPort> ports = new ArrayList<MidiOutputPort>();
			Iterator<MidiOutputPortProvider> it = this.outputPortProviders.iterator();
			while(it.hasNext()){
				try{
					MidiOutputPortProvider provider = it.next();
					ports.addAll(provider.listPorts());
				}catch(Throwable throwable){
					throwable.printStackTrace();
				}
			}
			return ports;
		} finally {
			this.unlock();
		}
	}

	public List<MidiSequencer> listSequencers(){
		try {
			this.lock();

			List<MidiSequencer> sequencers = new ArrayList<MidiSequencer>();
			Iterator<MidiSequencerProvider> it = this.sequencerProviders.iterator();
			while(it.hasNext()){
				try{
					MidiSequencerProvider provider = it.next();
					sequencers.addAll(provider.listSequencers());
				}catch(Throwable throwable){
					throwable.printStackTrace();
				}
			}
			return sequencers;
		} finally {
			this.unlock();
		}
	}

	public void closeSequencer() throws MidiPlayerException{
		try{
			this.lock();

			if( this.isRunning()){
				this.stop();
			}
			if( this.sequencer != null) {
				this.sequencer.close();
				this.sequencer = null;
			}
		} catch(Throwable throwable){
			throw new MidiPlayerException(throwable.getMessage(),throwable);
		} finally {
			this.unlock();
		}
	}

	public void closeOutputPort(){
		try {
			this.lock();

			if( this.isRunning()){
				this.stop();
			}
			if( this.outputPort != null) {
				this.closeChannels();
				this.getSynthesizerProxy().setMidiSynthesizer(null);
				this.outputPort.close();
				this.outputPort = null;
				for (MidiOutputPort port : this.channelPorts.values()) {
					port.close();
				}
				this.channelPorts.clear();
			}
		} catch(Throwable throwable){
			throwable.printStackTrace();
		} finally {
			this.unlock();
		}
	}

	public boolean isSequencerOpen(String key){
		try {
			this.lock();

			if( key != null){
				String currentKey = getSequencer().getKey();
				if(currentKey == null){
					return false;
				}
				return currentKey.equals(key);
			}
			return false;
		} finally {
			this.unlock();
		}
	}

	public boolean isOutputPortOpen(String key){
		try {
			this.lock();

			if( key != null && getOutputPort() != null ){
				String currentKey = getOutputPort().getKey();
				if(currentKey == null){
					return false;
				}
				return currentKey.equals(key);
			}
			return false;
		} finally {
			this.unlock();
		}
	}

	public void addOutputPortProvider(MidiOutputPortProvider provider) throws MidiPlayerException {
		try {
			this.lock();

			this.addOutputPortProvider(provider, this.isTryOpenFistDevice());
		} finally {
			this.unlock();
		}
	}

	public void addOutputPortProvider(MidiOutputPortProvider provider, boolean tryFirst) throws MidiPlayerException {
		try {
			this.lock();

			this.outputPortProviders.add(provider);
			this.openOutputPort(provider.listPorts(),tryFirst);
		} finally {
			this.unlock();
		}
	}

	public void addSequencerProvider(MidiSequencerProvider provider) throws MidiPlayerException {
		try {
			this.lock();

			this.addSequencerProvider(provider, this.isTryOpenFistDevice());
		} finally {
			this.unlock();
		}
	}

	public void addSequencerProvider(MidiSequencerProvider provider, boolean tryFirst) throws MidiPlayerException {
		try {
			this.lock();

			this.sequencerProviders.add(provider);
			this.openSequencer(provider.listSequencers(), tryFirst);
		} finally {
			this.unlock();
		}
	}

	public void removeOutputPortProvider(MidiOutputPortProvider provider) throws MidiPlayerException {
		try {
			this.lock();

			this.outputPortProviders.remove(provider);

			MidiOutputPort current = getOutputPort();
			if( current != null ){
				Iterator<MidiOutputPort> it = provider.listPorts().iterator();
				while(it.hasNext()){
					MidiOutputPort port = it.next();
					if(port.getKey().equals(current.getKey())){
						closeOutputPort();
						break;
					}
				}
			}
		} finally {
			this.unlock();
		}
	}

	public void removeSequencerProvider(MidiSequencerProvider provider) throws MidiPlayerException {
		try {
			this.lock();

			this.sequencerProviders.remove(provider);

			MidiSequencer current = getSequencer();
			if(!(current instanceof MidiSequencerEmpty) && current != null){
				Iterator<MidiSequencer> it = provider.listSequencers().iterator();
				while(it.hasNext()){
					MidiSequencer sequencer = it.next();
					if(current.getKey().equals(sequencer.getKey())){
						closeSequencer();
						break;
					}
				}
			}
		} finally {
			this.unlock();
		}
	}

	public void addListener(TGEventListener listener){
		TGEventManager.getInstance(this.context).addListener(MidiPlayerEvent.EVENT_TYPE, listener);
	}

	public void removeListener(TGEventListener listener){
		TGEventManager.getInstance(this.context).removeListener(MidiPlayerEvent.EVENT_TYPE, listener);
	}

	public void notifyStarted(){
		TGEventManager.getInstance(this.context).fireEvent(new MidiPlayerEvent(MidiPlayerEvent.NOTIFY_STARTED));
	}

	public void notifyStopped(){
		TGEventManager.getInstance(this.context).fireEvent(new MidiPlayerEvent(MidiPlayerEvent.NOTIFY_STOPPED));
	}

	public void notifyCountDownStarted(){
		TGEventManager.getInstance(this.context).fireEvent(new MidiPlayerEvent(MidiPlayerEvent.NOTIFY_COUNT_DOWN_STARTED));
	}

	public void notifyCountDownStopped(){
		TGEventManager.getInstance(this.context).fireEvent(new MidiPlayerEvent(MidiPlayerEvent.NOTIFY_COUNT_DOWN_STOPPED));
	}

	public void notifyLoop(){
		TGEventManager.getInstance(this.context).fireEvent(new MidiPlayerEvent(MidiPlayerEvent.NOTIFY_LOOP));
	}

	public MidiInstrument[] getInstruments(){
		return TGMessagesManager.getInstruments();
	}

	public MidiPercussionKey[] getPercussionKeys(){
		return TGMessagesManager.getMidiPercussionKeys();
	}

	public int getLoopSHeader() {
		return this.loopSHeader;
	}

	public int getLoopEHeader() {
		return this.loopEHeader;
	}

	public long getLoopSPosition() {
		return this.loopSPosition;
	}

	public boolean isTryOpenFistDevice() {
		return tryOpenFistDevice;
	}

	public void setTryOpenFistDevice(boolean tryOpenFistDevice) {
		this.tryOpenFistDevice = tryOpenFistDevice;
	}

	public TGSongManager getSongManager(){
		return TGDocumentManager.getInstance(this.context).getSongManager();
	}

	public TGSong getSong(){
		return TGDocumentManager.getInstance(this.context).getSong();
	}

	public MidiPlayerMode getMode(){
		if( this.mode == null){
			this.mode = new MidiPlayerMode();
		}
		return this.mode;
	}

	public MidiPlayerCountDown getCountDown(){
		if( this.countDown == null ){
			this.countDown = new MidiPlayerCountDown(this);
		}
		return this.countDown;
	}

	public MidiTransmitter getOutputTransmitter(){
		if (this.outputTransmitter == null) {
			this.outputTransmitter = new MidiTransmitter();
			this.outputTransmitter.addReceiver(getChannelRouter().getId(), getChannelRouter());
		}
		return this.outputTransmitter;
	}

	public MidiOutputPort getOutputPort(){
		return this.outputPort;
	}

	public MidiChannelRouter getChannelRouter(){
		if (this.channelRouter == null) {
			this.channelRouter = new MidiChannelRouter();
		}
		return this.channelRouter;
	}

	public MidiSynthesizerProxy getSynthesizerProxy(){
		if (this.synthesizerProxy == null) {
			this.synthesizerProxy = new MidiSynthesizerProxy();
		}
		return this.synthesizerProxy;
	}

	public MidiSequencer getSequencer(){
		if (this.sequencer == null) {
			this.sequencer = new MidiSequencerEmpty();
		}
		return this.sequencer;
	}

	public static MidiPlayer getInstance(TGContext context) {
		return TGSingletonUtil.getInstance(context, MidiPlayer.class.getName(), new TGSingletonFactory<MidiPlayer>() {
			public MidiPlayer createInstance(TGContext context) {
				return new MidiPlayer(context);
			}
		});
	}

	public void setSelection(TGBeat start, TGBeat end) {
		this.isNewSelection = (this.selectionStartBeat!=start || this.selectionEndBeat!=end);
		this.selectionStartBeat = start;
		this.selectionEndBeat = end;
	}
}
