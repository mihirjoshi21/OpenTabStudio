package app.tuxguitar.app.tools.input;

import java.util.ArrayList;
import java.util.List;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;

import app.tuxguitar.app.action.impl.caret.TGGoRightAction;
import app.tuxguitar.app.system.config.TGConfigKeys;
import app.tuxguitar.app.system.config.TGConfigManager;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.note.TGInsertPitchesAction;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.TGException;
import app.tuxguitar.util.TGSynchronizer;
import app.tuxguitar.util.singleton.TGSingletonFactory;
import app.tuxguitar.util.singleton.TGSingletonUtil;

/** Notes played on a midi keyboard, or a midi guitar, are written at the position of the caret, with the selected duration */
public class TGMidiInput {

	private static final long CHORD_DELAY = 50;

	private final TGContext context;
	private MidiDevice device;
	private String deviceName;
	private TGChordCollector collector;
	private boolean stringPerChannel;

	private TGMidiInput(TGContext context) {
		this.context = context;
		this.stringPerChannel = TGConfigManager.getInstance(context).getBooleanValue(TGConfigKeys.MIDI_INPUT_STRING_PER_CHANNEL, false);
	}

	/** @return names of the devices which are connected now */
	public List<String> getDeviceNames() {
		List<String> names = new ArrayList<String>();
		for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
			if (!names.contains(getName(info)) && findDevice(info) != null) {
				names.add(getName(info));
			}
		}
		return names;
	}

	private static String getName(MidiDevice.Info info) {
		String name = (info.getName() != null ? info.getName() : "");
		// with macOS, name is often the one of the port only
		boolean complete = (info.getDescription() == null || info.getDescription().isEmpty() || info.getDescription().contains(name));
		return (complete && info.getDescription() != null && !info.getDescription().isEmpty() ? info.getDescription() : name);
	}

	/** @return null if this device does not send anything */
	private static MidiDevice findDevice(MidiDevice.Info info) {
		try {
			MidiDevice device = MidiSystem.getMidiDevice(info);
			boolean software = (device instanceof Sequencer || device instanceof Synthesizer);
			return (!software && device.getMaxTransmitters() != 0 ? device : null);
		} catch (MidiUnavailableException | IllegalArgumentException e) {
			return null;
		}
	}

	public synchronized boolean isOpen() {
		return (this.collector != null);
	}

	/** null if closed */
	public synchronized String getDeviceName() {
		return this.deviceName;
	}

	public boolean isStringPerChannel() {
		return this.stringPerChannel;
	}

	/** midi guitars can send each string on its own channel: 1 for the highest string */
	public void setStringPerChannel(boolean stringPerChannel) {
		this.stringPerChannel = stringPerChannel;
	}

	public synchronized void open(String name) {
		this.close();
		for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
			MidiDevice found = (getName(info).equals(name) ? findDevice(info) : null);
			if (found != null) {
				try {
					found.open();
					found.getTransmitter().setReceiver(this.createReceiver());
					this.device = found;
					this.deviceName = name;
					return;
				} catch (MidiUnavailableException e) {
					found.close();
					this.close();
					throw new TGException(e);
				}
			}
		}
		throw new TGException("midi device not found: " + name);
	}

	/** what is sent to this receiver is written in the song */
	public synchronized Receiver createReceiver() {
		final TGChordCollector newCollector = new TGChordCollector(new TGChordCollector.Listener() {
			public void onChord(int[] pitches, int[] channels) {
				TGMidiInput.this.insert(pitches, channels);
			}
		}, CHORD_DELAY);
		this.collector = newCollector;
		return new Receiver() {
			public void send(MidiMessage message, long timeStamp) {
				if (message instanceof ShortMessage) {
					ShortMessage note = (ShortMessage) message;
					// velocity 0 is the end of a note
					if (note.getCommand() == ShortMessage.NOTE_ON && note.getData2() > 0) {
						newCollector.addNote(note.getData1(), note.getChannel());
					}
				}
			}
			public void close() {
				newCollector.close();
			}
		};
	}

	public synchronized void close() {
		if (this.collector != null) {
			this.collector.close();
			this.collector = null;
		}
		if (this.device != null) {
			this.device.close();
			this.device = null;
		}
		this.deviceName = null;
	}

	private void insert(final int[] pitches, int[] channels) {
		final int[] strings = new int[channels.length];
		for (int i = 0; i < strings.length && this.stringPerChannel; i++) {
			strings[i] = channels[i] + 1;
		}
		TGSynchronizer.getInstance(this.context).executeLater(new Runnable() {
			public void run() {
				if (TGMidiInput.this.isOpen() && !MidiPlayer.getInstance(TGMidiInput.this.context).isRunning()) {
					TGActionProcessor insert = new TGActionProcessor(TGMidiInput.this.context, TGInsertPitchesAction.NAME);
					insert.setAttribute(TGInsertPitchesAction.ATTRIBUTE_PITCHES, pitches);
					insert.setAttribute(TGInsertPitchesAction.ATTRIBUTE_STRINGS, strings);
					insert.setOnFinish(new Runnable() {
						public void run() {
							new TGActionProcessor(TGMidiInput.this.context, TGGoRightAction.NAME).process();
						}
					});
					insert.process();
				}
			}
		});
	}

	public static TGMidiInput getInstance(TGContext context) {
		return TGSingletonUtil.getInstance(context, TGMidiInput.class.getName(), new TGSingletonFactory<TGMidiInput>() {
			public TGMidiInput createInstance(TGContext context) {
				return new TGMidiInput(context);
			}
		});
	}
}
