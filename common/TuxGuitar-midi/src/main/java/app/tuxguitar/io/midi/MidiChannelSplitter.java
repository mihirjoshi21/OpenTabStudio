package app.tuxguitar.io.midi;

import java.util.Map;
import java.util.TreeMap;

import app.tuxguitar.io.midi.base.MidiEvent;
import app.tuxguitar.io.midi.base.MidiMessage;
import app.tuxguitar.io.midi.base.MidiSequence;
import app.tuxguitar.io.midi.base.MidiTrack;

/** Files of type 0 have only one track, for all instruments: make one track for each channel, as in files of type 1 */
class MidiChannelSplitter {

	/** first track of the result has tempo, time signatures and name of the song. There is no other change if notes use a single channel */
	static MidiSequence split(MidiSequence sequence) {
		if (sequence.countTracks() != 1) {
			return sequence;
		}
		MidiTrack source = sequence.getTrack(0);
		MidiTrack common = new MidiTrack();
		Map<Integer, MidiTrack> channels = new TreeMap<Integer, MidiTrack>();
		for (int i = 0; i < source.size(); i++) {
			MidiEvent event = source.get(i);
			if (isNote(event.getMessage()) && !channels.containsKey(getChannel(event.getMessage()))) {
				channels.put(getChannel(event.getMessage()), new MidiTrack());
			}
		}
		if (channels.size() < 2) {
			return sequence;
		}
		for (int i = 0; i < source.size(); i++) {
			MidiEvent event = source.get(i);
			MidiTrack track = (event.getMessage().getType() == MidiMessage.TYPE_SHORT ? channels.get(getChannel(event.getMessage())) : null);
			(track == null ? common : track).add(event);
		}
		MidiSequence result = new MidiSequence(sequence.getDivisionType(), sequence.getResolution());
		result.addTrack(common);
		for (MidiTrack track : channels.values()) {
			result.addTrack(track);
		}
		return result;
	}

	private static boolean isNote(MidiMessage message) {
		return (message.getType() == MidiMessage.TYPE_SHORT && message.getCommand() == MidiMessage.NOTE_ON);
	}

	private static int getChannel(MidiMessage message) {
		return (message.getData().length > 0 ? message.getData()[0] & 0x0F : -1);
	}
}
