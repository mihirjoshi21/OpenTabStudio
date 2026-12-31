package app.tuxguitar;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.tg.TGSongReaderImpl;
import app.tuxguitar.io.tg.TGSongWriterImpl;
import app.tuxguitar.player.base.MidiSequenceParser;
import app.tuxguitar.player.impl.sequencer.MidiEvent;
import app.tuxguitar.player.impl.sequencer.MidiSequenceHandlerImpl;
import app.tuxguitar.player.impl.sequencer.MidiSequencerImpl;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

/** Creates small 4/4 songs for tests: one track, quarters on first string (E4 = 64). */
public class SongBuilder {

	public static final long QUARTER = TGDuration.QUARTER_TIME;

	private final TGSongManager manager;
	private final TGSong song;

	public SongBuilder(int measures) {
		this(new TGFactory(), measures);
	}

	public SongBuilder(TGFactory factory, int measures) {
		this.manager = new TGSongManager(factory);
		this.song = this.manager.newSong();
		while (this.song.countMeasureHeaders() < measures) {
			this.manager.addNewMeasureBeforeEnd(this.song);
		}
	}

	public TGSong getSong() {
		return this.song;
	}

	public TGSongManager getManager() {
		return this.manager;
	}

	public TGMeasure measure(int number) {
		return this.song.getTrack(0).getMeasure(number - 1);
	}

	/** one quarter per fret, a negative value is a rest */
	public SongBuilder quarters(int measureNumber, int... frets) {
		TGMeasure measure = measure(measureNumber);
		while (measure.countBeats() > 0) {
			measure.removeBeat(measure.getBeat(0));
		}
		for (int i = 0; i < frets.length; i++) {
			TGBeat beat = this.manager.getFactory().newBeat();
			beat.setPreciseStart(measure.getPreciseStart() + i * TGDuration.toPreciseTime(QUARTER));
			beat.getVoice(0).setEmpty(false);
			beat.getVoice(0).getDuration().setValue(TGDuration.QUARTER);
			if (frets[i] >= 0) {
				TGNote note = this.manager.getFactory().newNote();
				note.setValue(frets[i]);
				note.setString(1);
				beat.getVoice(0).addNote(note);
			}
			measure.addBeat(beat);
		}
		return this;
	}

	public TGBeat beat(int measureNumber, int beatNumber) {
		return measure(measureNumber).getBeat(beatNumber - 1);
	}

	public TGNote note(int measureNumber, int beatNumber) {
		return beat(measureNumber, beatNumber).getVoice(0).getNote(0);
	}

	/** position in sequence, in ticks */
	public static long tick(int playedMeasure, int beatNumber) {
		return QUARTER * (4 * (playedMeasure - 1) + beatNumber);
	}

	public List<MidiEvent> play() {
		return play(MidiSequenceParser.DEFAULT_PLAY_FLAGS);
	}

	public List<MidiEvent> play(int flags) {
		final List<MidiEvent> events = new ArrayList<MidiEvent>();
		MidiSequencerImpl sequencer = new MidiSequencerImpl(new TGContext()) {
			@Override
			public void addEvent(MidiEvent event) {
				events.add(event);
			}
		};
		MidiSequenceParser parser = new MidiSequenceParser(this.song, this.manager, flags);
		parser.setMetronomeChannelId(-1);
		parser.parse(new MidiSequenceHandlerImpl(sequencer, this.song.countTracks() + 2));
		return events;
	}

	/** played pitches, in sequence order */
	public List<Integer> playedPitches() {
		List<Integer> pitches = new ArrayList<Integer>();
		for (MidiEvent event : play()) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEON) {
				pitches.add((int) event.getData()[1]);
			}
		}
		return pitches;
	}

	public List<Integer> playedVelocities() {
		List<Integer> velocities = new ArrayList<Integer>();
		for (MidiEvent event : play()) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEON) {
				velocities.add((int) event.getData()[2]);
			}
		}
		return velocities;
	}

	/** "tick:value" for each event of this controller */
	public List<String> controlChanges(int controller, int flags) {
		List<String> list = new ArrayList<String>();
		for (MidiEvent event : play(flags)) {
			if (event.getType() == MidiEvent.MIDI_EVENT_CONTROL_CHANGE && event.getData()[1] == controller) {
				list.add(event.getTick() + ":" + event.getData()[2]);
			}
		}
		return list;
	}

	/** saves then loads a song with .tg format */
	public static TGSong saveAndLoad(TGSong song) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		TGSongWriterHandle writer = new TGSongWriterHandle();
		writer.setSong(song);
		writer.setFactory(new TGFactory());
		writer.setOutputStream(out);
		writer.setContext(new TGSongStreamContext());
		new TGSongWriterImpl().write(writer);
		TGSongReaderHandle reader = new TGSongReaderHandle();
		reader.setFactory(new TGFactory());
		reader.setInputStream(new ByteArrayInputStream(out.toByteArray()));
		reader.setContext(new TGSongStreamContext());
		new TGSongReaderImpl().read(reader);
		return reader.getSong();
	}
}
