package app.tuxguitar.io.midi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.midi.base.MidiEvent;
import app.tuxguitar.io.midi.base.MidiMessage;
import app.tuxguitar.io.midi.base.MidiSequence;
import app.tuxguitar.io.midi.base.MidiTrack;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGContext;

public class TestSplitTracks {

	private static final int QUARTER = 480;

	private final TGFactory factory = new TGFactory();
	private final TGSongManager manager = new TGSongManager(factory);

	private TGSong read(byte[] file) throws Exception {
		TGSongReaderHandle handle = new TGSongReaderHandle();
		handle.setContext(new TGSongStreamContext());
		handle.setInputStream(new ByteArrayInputStream(file));
		handle.setFactory(this.factory);
		new MidiSongReader(new TGContext()).read(handle);
		return handle.getSong();
	}

	private byte[] write(TGSong song, boolean articulations, boolean drums) throws Exception {
		MidiSettings settings = new MidiSettings();
		settings.setSplitArticulations(articulations);
		settings.setSplitDrums(drums);
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setContext(new TGSongStreamContext());
		handle.getContext().setAttribute(MidiSettings.class.getName(), settings);
		handle.setFactory(this.factory);
		handle.setSong(song);
		handle.setOutputStream(stream);
		new MidiSongWriter().write(handle);
		return stream.toByteArray();
	}

	private static void note(MidiTrack track, int channel, int key, int quarter) {
		track.add(new MidiEvent(MidiMessageUtils.noteOn(channel, key, 90), quarter * QUARTER));
		track.add(new MidiEvent(MidiMessageUtils.noteOff(channel, key, 0), (quarter + 1) * QUARTER));
	}

	private static List<Integer> pitches(TGTrack track) {
		List<Integer> pitches = new ArrayList<Integer>();
		for (int m = 0; m < track.countMeasures(); m++) {
			for (TGBeat beat : track.getMeasure(m).getBeats()) {
				for (TGNote note : beat.getVoice(0).getNotes()) {
					pitches.add(note.getValue() + track.getString(note.getString()).getValue());
				}
			}
		}
		return pitches;
	}

	@Test
	public void importType0() throws Exception {
		MidiSequence sequence = new MidiSequence(MidiSequence.PPQ, QUARTER);
		MidiTrack track = new MidiTrack();
		sequence.addTrack(track);
		track.add(new MidiEvent(MidiMessageUtils.trackName("My song"), 0));
		track.add(new MidiEvent(MidiMessageUtils.tempoInUSQ(500000), 0));
		track.add(new MidiEvent(MidiMessageUtils.programChange(0, 25), 0));
		track.add(new MidiEvent(MidiMessageUtils.programChange(1, 33), 0));
		note(track, 0, 64, 0);
		note(track, 1, 40, 0);
		note(track, 9, 36, 0);
		note(track, 0, 67, 1);
		note(track, 9, 38, 1);
		note(track, 1, 43, 2);
		sequence.finish();
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		new MidiFileWriter().write(sequence, 0, stream);

		TGSong song = read(stream.toByteArray());
		assertEquals("My song", song.getName());
		assertEquals(3, song.countTracks());
		assertEquals(Arrays.asList(64, 67), pitches(song.getTrack(0)));
		assertEquals(Arrays.asList(40, 43), pitches(song.getTrack(1)));
		assertEquals(Arrays.asList(36, 38), pitches(song.getTrack(2)));
		assertEquals(25, manager.getChannel(song, song.getTrack(0).getChannelId()).getProgram());
		assertEquals(33, manager.getChannel(song, song.getTrack(1).getChannelId()).getProgram());
		assertTrue(manager.isPercussionChannel(song, song.getTrack(2).getChannelId()));
		assertEquals("Drums", song.getTrack(2).getName());
		assertTrue(song.getTrack(0).getName().length() > 0);
	}

	private TGNote add(TGTrack track, int quarter, int string, int fret) {
		TGBeat beat = null;
		long start = track.getMeasure(0).getStart() + quarter * 960;
		for (TGBeat b : track.getMeasure(0).getBeats()) {
			if (b.getStart() == start) beat = b;
		}
		if (beat == null) {
			beat = this.factory.newBeat();
			beat.setPreciseStart(app.tuxguitar.song.models.TGDuration.toPreciseTime(start));
			beat.getVoice(0).setEmpty(false);
			track.getMeasure(0).addBeat(beat);
		}
		TGNote note = this.factory.newNote();
		note.setString(string);
		note.setValue(fret);
		beat.getVoice(0).addNote(note);
		return note;
	}

	private TGSong newSong() {
		TGSong song = this.manager.newSong();
		while (song.getTrack(0).getMeasure(0).countBeats() > 0) {
			song.getTrack(0).getMeasure(0).removeBeat(song.getTrack(0).getMeasure(0).getBeat(0));
		}
		song.getTrack(0).setName("Guitar");
		return song;
	}

	/** name of the track, and played keys */
	private static List<String> tracks(byte[] file) throws Exception {
		List<String> tracks = new ArrayList<String>();
		MidiSequence sequence = new MidiFileReader().getSequence(new ByteArrayInputStream(file));
		for (int t = 0; t < sequence.countTracks(); t++) {
			String name = null;
			List<Integer> keys = new ArrayList<Integer>();
			for (int e = 0; e < sequence.getTrack(t).size(); e++) {
				MidiMessage message = sequence.getTrack(t).get(e).getMessage();
				if (message.getType() == MidiMessage.TYPE_META && message.getCommand() == MidiMessage.TRACK_NAME) name = new String(message.getData());
				if (message.getType() == MidiMessage.TYPE_SHORT && message.getCommand() == MidiMessage.NOTE_ON) keys.add((int) message.getData()[1]);
			}
			if (!keys.isEmpty()) tracks.add(name + " " + keys);
		}
		return tracks;
	}

	@Test
	public void exportArticulations() throws Exception {
		TGSong song = newSong();
		TGTrack track = song.getTrack(0);
		add(track, 0, 1, 0);
		add(track, 0, 2, 1).getEffect().setPalmMute(true);
		add(track, 1, 2, 1).setTiedNote(true);			// goes on with previous note
		add(track, 1, 1, 3).getEffect().setSlide(true);
		add(track, 2, 1, 5).getEffect().setPalmMute(true);	// end of the slide
		add(track, 3, 1, 7).getEffect().setVibrato(true);
		int beats = track.getMeasure(0).countBeats();
		assertEquals(Arrays.asList("Guitar - Normal [64]", "Guitar - Palm Mute [60]", "Guitar - Slide [67, 69]", "Guitar - Vibrato [71]"), tracks(write(song, true, false)));
		assertEquals(1, song.countTracks(), "original song is not modified");
		assertEquals(beats, track.getMeasure(0).countBeats());
		assertEquals(1, tracks(write(song, false, true)).size());
	}

	@Test
	public void exportDrums() throws Exception {
		TGSong song = newSong();
		TGTrack track = song.getTrack(0);
		TGChannel channel = this.manager.addChannel(song);
		channel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
		track.setChannelId(channel.getChannelId());
		track.setStrings(this.manager.createPercussionStrings(6));
		add(track, 0, 1, 36);
		add(track, 0, 2, 42);
		add(track, 1, 1, 38);
		add(track, 2, 1, 35);
		add(track, 3, 1, 56);
		assertEquals(Arrays.asList("Guitar - Kick [36, 35]", "Guitar - Snare [38]", "Guitar - Hi-Hat [42]", "Guitar - Percussion [56]"), tracks(write(song, false, true)));
		assertEquals(1, tracks(write(song, true, false)).size());
	}
}
