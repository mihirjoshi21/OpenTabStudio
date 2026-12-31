package app.tuxguitar.io.gtp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;

/** fingers and slides are written to .gp4 and .gp5 files, then read again */
public class TestNoteUtils {

	private static final TGArticulation[] SLIDES = {TGArticulation.LEGATO_SLIDE, TGArticulation.SLIDE_IN_ABOVE, TGArticulation.SLIDE_IN_BELOW, TGArticulation.SLIDE_OUT_DOWN, TGArticulation.SLIDE_OUT_UP};

	private final TGFactory factory = new TGFactory();

	private TGSong createSong() {
		TGSong song = new TGSongManager(this.factory).newSong();
		TGMeasure measure = song.getTrack(0).getMeasure(0);
		while (measure.countBeats() > 0) {
			measure.removeBeat(measure.getBeat(0));
		}
		for (int i = 0; i < 4; i++) {
			TGBeat beat = this.factory.newBeat();
			beat.setPreciseStart(measure.getPreciseStart() + i * TGDuration.toPreciseTime(TGDuration.QUARTER_TIME));
			beat.getVoice(0).setEmpty(false);
			TGNote note = this.factory.newNote();
			note.setValue(5 + i);
			note.setString(1);
			beat.getVoice(0).addNote(note);
			measure.addBeat(beat);
		}
		return song;
	}

	private static TGNote note(TGSong song, int beat) {
		return song.getTrack(0).getMeasure(0).getBeat(beat).getVoice(0).getNote(0);
	}

	private TGSong writeAndRead(TGSong song, boolean gp5) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		TGSongWriterHandle writerHandle = new TGSongWriterHandle();
		writerHandle.setSong(song);
		writerHandle.setFactory(this.factory);
		writerHandle.setOutputStream(out);
		writerHandle.setContext(new TGSongStreamContext());
		TGSongWriter writer = (gp5 ? new GP5OutputStream(new GTPSettings()) : new GP4OutputStream(new GTPSettings()));
		writer.write(writerHandle);
		TGSongReaderHandle readerHandle = new TGSongReaderHandle();
		readerHandle.setFactory(this.factory);
		readerHandle.setInputStream(new ByteArrayInputStream(out.toByteArray()));
		readerHandle.setContext(new TGSongStreamContext());
		TGSongReader reader = (gp5 ? new GP5InputStream(new GTPSettings()) : new GP4InputStream(new GTPSettings()));
		reader.read(readerHandle);
		return readerHandle.getSong();
	}

	@Test
	public void fingers() throws Exception {
		for (boolean gp5 : new boolean[] {false, true}) {
			for (TGFingering finger : TGFingering.values()) {
				TGSong song = createSong();
				note(song, 1).setFinger(finger.isLeftHand(), finger);
				TGSong read = writeAndRead(song, gp5);
				assertEquals(finger, note(read, 1).getFinger(finger.isLeftHand()));
				assertEquals(null, note(read, 1).getFinger(!finger.isLeftHand()));
				assertEquals(null, note(read, 2).getFinger(true));
				assertEquals(8, note(read, 3).getValue());
			}
		}
	}

	@Test
	public void slides() throws Exception {
		for (boolean gp5 : new boolean[] {false, true}) {
			for (TGArticulation slide : SLIDES) {
				TGSong song = createSong();
				note(song, 0).getEffect().setSlide(true);
				note(song, 1).getEffect().setArticulation(slide, true);
				TGSong read = writeAndRead(song, gp5);
				assertTrue(note(read, 0).getEffect().isSlide());
				assertTrue(note(read, 0).getEffect().getArticulations().isEmpty());
				assertTrue(note(read, 1).getEffect().hasArticulation(slide), slide.getCode());
				assertEquals(1, note(read, 1).getEffect().getArticulations().size());
				assertEquals(slide == TGArticulation.LEGATO_SLIDE, note(read, 1).getEffect().isSlide());
				assertEquals(8, note(read, 3).getValue());
			}
		}
	}

	@Test
	public void palmMuteWithStaccato() throws Exception {
		for (boolean gp5 : new boolean[] {false, true}) {
			TGSong song = createSong();
			note(song, 0).getEffect().setPalmMute(true);
			note(song, 0).getEffect().setStaccato(true);
			TGSong read = writeAndRead(song, gp5);
			assertTrue(note(read, 0).getEffect().isPalmMute());
			assertTrue(note(read, 0).getEffect().isStaccato());
		}
	}
}
