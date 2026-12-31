package app.tuxguitar.io.gpx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.gpx.v7.GPXInputStream;
import app.tuxguitar.io.gpx.v7.GPXOutputStream;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;

/** songs are written to a .gp file, then read again */
public class TestGuitarPro7 {

	private static final String SCORE = "Content/score.gpif";

	private final TGFactory factory = new TGFactory();
	private final TGSongManager manager = new TGSongManager(this.factory);
	private TGSong song;

	/** 2 measures, 4 quarters in each one: frets 1 to 8 on first string */
	@BeforeEach
	public void createSong() {
		this.song = this.manager.newSong();
		while (this.song.countMeasureHeaders() < 2) {
			this.manager.addNewMeasureBeforeEnd(this.song);
		}
		for (int m = 0; m < 2; m++) {
			fill(this.song.getTrack(0).getMeasure(m), m * 4 + 1);
		}
	}

	private void fill(TGMeasure measure, int fret) {
		while (measure.countBeats() > 0) {
			measure.removeBeat(measure.getBeat(0));
		}
		for (int i = 0; i < 4; i++) {
			TGBeat beat = this.factory.newBeat();
			beat.setPreciseStart(measure.getPreciseStart() + i * TGDuration.toPreciseTime(TGDuration.QUARTER_TIME));
			beat.getVoice(0).setEmpty(false);
			beat.getVoice(0).getDuration().setValue(TGDuration.QUARTER);
			TGNote note = this.factory.newNote();
			note.setValue(fret + i);
			note.setString(1);
			beat.getVoice(0).addNote(note);
			measure.addBeat(beat);
		}
	}

	private static TGBeat beat(TGSong song, int measure, int beat) {
		return song.getTrack(0).getMeasure(measure - 1).getBeat(beat - 1);
	}

	private static TGNote note(TGSong song, int measure, int beat) {
		return beat(song, measure, beat).getVoice(0).getNote(0);
	}

	private byte[] write() {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setSong(this.song);
		handle.setFactory(this.factory);
		handle.setOutputStream(out);
		handle.setContext(new TGSongStreamContext());
		new GPXOutputStream().write(handle);
		return out.toByteArray();
	}

	private TGSong read(byte[] content) {
		TGSongReaderHandle handle = new TGSongReaderHandle();
		handle.setFactory(this.factory);
		handle.setInputStream(new ByteArrayInputStream(content));
		handle.setContext(new TGSongStreamContext());
		new GPXInputStream().read(handle);
		this.manager.updatePreciseStart(handle.getSong());
		return handle.getSong();
	}

	private TGSong writeAndRead() {
		return read(write());
	}

	private static Map<String, byte[]> unzip(byte[] content) throws IOException {
		Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
		ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content));
		for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
			files.put(entry.getName(), zip.readAllBytes());
		}
		return files;
	}

	/** reads the song after a modification of its xml document */
	private TGSong readModified(Function<String, String> modification) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ZipOutputStream zip = new ZipOutputStream(out);
		for (Map.Entry<String, byte[]> file : unzip(write()).entrySet()) {
			zip.putNextEntry(new ZipEntry(file.getKey()));
			if (file.getKey().equals(SCORE)) {
				String xml = new String(file.getValue(), StandardCharsets.UTF_8);
				String modified = modification.apply(xml);
				assertFalse(xml.equals(modified), "nothing was modified");
				zip.write(modified.getBytes(StandardCharsets.UTF_8));
			} else {
				zip.write(file.getValue());
			}
		}
		zip.close();
		return read(out.toByteArray());
	}

	@Test
	public void archiveContent() throws IOException {
		Map<String, byte[]> files = unzip(write());
		assertEquals("7.0", new String(files.get("VERSION"), StandardCharsets.US_ASCII));
		assertTrue(files.containsKey(SCORE));
		// 2 views with 1 track, then index of current view
		assertEquals(4 + 2 * (1 + 4 + 1) + 4, files.get("Content/PartConfiguration").length);
		assertEquals(4 + 1 + 1 + 2 + 4, files.get("Content/LayoutConfiguration").length);
	}

	@Test
	public void notesAndInformation() {
		this.song.setName("A <title> & ]]> more");
		this.song.setArtist("\u00c9lodie");
		this.song.getTrack(0).setName("Lead");
		this.song.getTrack(0).setCapo(3);
		TGSong read = writeAndRead();
		assertEquals(this.song.getName(), read.getName());
		assertEquals(this.song.getArtist(), read.getArtist());
		assertEquals("Lead", read.getTrack(0).getName());
		assertEquals(3, read.getTrack(0).getCapo());
		assertEquals(2, read.countMeasureHeaders());
		for (int i = 0; i < 8; i++) {
			TGNote note = note(read, i / 4 + 1, i % 4 + 1);
			assertEquals(i + 1, note.getValue());
			assertEquals(1, note.getString());
			assertEquals(TGDuration.QUARTER, note.getVoice().getDuration().getValue());
		}
		for (int s = 1; s <= 6; s++) {
			assertEquals(this.song.getTrack(0).getString(s).getValue(), read.getTrack(0).getString(s).getValue());
		}
	}

	@Test
	public void allArticulations() {
		for (TGArticulation articulation : TGArticulation.values()) {
			if (articulation == TGArticulation.PALM_MUTE_MEDIUM || articulation == TGArticulation.PALM_MUTE_LIGHT) {
				continue;	// does not exist in this format: saved as usual palm mute
			}
			createSong();
			note(this.song, 1, 2).getEffect().setArticulation(articulation, true);
			TGSong read = writeAndRead();
			assertTrue(note(read, 1, 2).getEffect().hasArticulation(articulation), articulation.getCode());
			assertEquals(articulation == TGArticulation.LEGATO_SLIDE, note(read, 1, 2).getEffect().isSlide(), articulation.getCode());
			assertTrue(note(read, 1, 3).getEffect().getArticulations().isEmpty(), articulation.getCode());
		}
	}

	@Test
	public void allBeatMarks() {
		for (TGBeatMark mark : TGBeatMark.values()) {
			createSong();
			beat(this.song, 2, 3).setMark(mark, true);
			TGSong read = writeAndRead();
			assertTrue(beat(read, 2, 3).hasMark(mark), mark.toString());
			assertFalse(beat(read, 2, 2).hasMark(mark), mark.toString());
		}
	}

	@Test
	public void audioTrack() throws IOException {
		byte[] data = {1, 2, 3, -4};
		this.song.setAudioTrack(new TGAudioTrack("My song.mp3", data, true, 100));
		this.song.getMeasureHeader(0).getSyncPoints().add(new TGSyncPoint(0, 0, 500));
		this.song.getMeasureHeader(1).getSyncPoints().add(new TGSyncPoint(0, 0.5, 3500));
		assertArrayEquals(data, unzip(write()).get("Content/Assets/audio-track.mp3"));
		TGSong read = writeAndRead();
		assertEquals("My song.mp3", read.getAudioTrack().getName());
		assertArrayEquals(data, read.getAudioTrack().getData());
		assertTrue(read.getAudioTrack().isEnabled());
		assertEquals(500, read.getMeasureHeader(0).getSyncPoints().get(0).getTime(), 0.05);
		assertEquals(3500, read.getMeasureHeader(1).getSyncPoints().get(0).getTime(), 0.05);
		assertEquals(0.5, read.getMeasureHeader(1).getSyncPoints().get(0).getPosition(), 0.0001);
	}

	@Test
	public void nestedTuplet() {
		TGDuration duration = beat(this.song, 1, 2).getVoice(0).getDuration();
		duration.getDivision().copyFrom(TGDivisionType.DIVISION_TYPES[1]);
		duration.setNestedDivision(5, 4);
		TGSong read = writeAndRead();
		assertTrue(beat(read, 1, 2).getVoice(0).getDuration().isEqual(duration));
		assertFalse(beat(read, 1, 1).getVoice(0).getDuration().isNested());
	}

	@Test
	public void allDirections() {
		for (TGDirection direction : TGDirection.values()) {
			createSong();
			this.song.getMeasureHeader(1).setDirection(direction, true);
			TGSong read = writeAndRead();
			assertTrue(read.getMeasureHeader(0).getDirections().isEmpty());
			assertTrue(read.getMeasureHeader(1).getDirections().contains(direction), direction.toString());
		}
	}

	@Test
	public void allSpansAcrossMeasures() {
		for (TGSpan span : TGSpan.values()) {
			createSong();
			beat(this.song, 1, 3).addSpan(span, true);
			beat(this.song, 1, 4).addSpan(span, false);
			beat(this.song, 2, 1).addSpan(span, false);
			TGSong read = writeAndRead();
			assertFalse(beat(read, 1, 2).isInSpan(span), span.getCode());
			assertTrue(beat(read, 1, 3).isSpanStart(span), span.getCode());
			assertTrue(beat(read, 1, 4).isInSpan(span) && !beat(read, 1, 4).isSpanStart(span), span.getCode());
			assertTrue(beat(read, 2, 1).isInSpan(span) && !beat(read, 2, 1).isSpanStart(span), span.getCode());
			assertFalse(beat(read, 2, 2).isInSpan(span), span.getCode());
		}
	}

	@Test
	public void adjacentSlurs() {
		for (int i = 1; i <= 4; i++) {
			beat(this.song, 1, i).addSpan(TGSpan.SLUR, i % 2 == 1);
		}
		TGSong read = writeAndRead();
		for (int i = 1; i <= 4; i++) {
			assertEquals(i % 2 == 1, beat(read, 1, i).isSpanStart(TGSpan.SLUR));
		}
	}

	@Test
	public void pedalHeldUntilTheEnd() {
		beat(this.song, 2, 3).addSpan(TGSpan.SUSTAIN_PEDAL, true);
		beat(this.song, 2, 4).addSpan(TGSpan.SUSTAIN_PEDAL, true);
		TGSong read = writeAndRead();
		assertFalse(beat(read, 2, 2).isInSpan(TGSpan.SUSTAIN_PEDAL));
		assertTrue(beat(read, 2, 3).isSpanStart(TGSpan.SUSTAIN_PEDAL));
		assertTrue(beat(read, 2, 4).isSpanStart(TGSpan.SUSTAIN_PEDAL));
	}

	@Test
	public void fingering() {
		for (TGFingering finger : TGFingering.values()) {
			createSong();
			note(this.song, 1, 1).setFinger(finger.isLeftHand(), finger);
			TGSong read = writeAndRead();
			assertEquals(finger, note(read, 1, 1).getFinger(finger.isLeftHand()));
			assertNull(note(read, 1, 1).getFinger(!finger.isLeftHand()));
		}
	}

	@Test
	public void tempoChanges() {
		this.song.getMeasureHeader(0).getTempo().setQuarterValue(92.5);
		this.song.getMeasureHeader(0).getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, 1920, 100.25, true));
		this.song.getMeasureHeader(1).getTempo().setQuarterValue(60);
		TGSong read = writeAndRead();
		assertEquals(92.5, read.getMeasureHeader(0).getTempo().getPreciseQuarterValue(), 0.001);
		TGAutomation change = read.getMeasureHeader(0).getAutomations().get(TGAutomationType.TEMPO, 1920);
		assertEquals(100.25, change.getValue(), 0.001);
		assertTrue(change.isGradual());
		assertEquals(60, read.getMeasureHeader(1).getTempo().getPreciseQuarterValue(), 0.001);
	}

	@Test
	public void volumeAndPan() {
		TGMeasure measure = this.song.getTrack(0).getMeasure(1);
		measure.getAutomations().add(new TGAutomation(TGAutomationType.VOLUME, 960, 40, true));
		measure.getAutomations().add(new TGAutomation(TGAutomationType.PAN, 0, 100, false));
		TGMeasure read = writeAndRead().getTrack(0).getMeasure(1);
		assertEquals(40, read.getAutomations().get(TGAutomationType.VOLUME, 960).getValue(), 0.001);
		assertTrue(read.getAutomations().get(TGAutomationType.VOLUME, 960).isGradual());
		assertEquals(100, read.getAutomations().get(TGAutomationType.PAN, 0).getValue(), 0.001);
	}

	@Test
	public void harmonics() {
		for (int type = TGEffectHarmonic.TYPE_NATURAL; type <= TGEffectHarmonic.TYPE_SEMI; type++) {
			createSong();
			TGEffectHarmonic harmonic = this.factory.newEffectHarmonic();
			harmonic.setType(type);
			note(this.song, 1, 1).getEffect().setHarmonic(harmonic);
			assertEquals(type, note(writeAndRead(), 1, 1).getEffect().getHarmonic().getType());
		}
	}

	/** duration of the note before a grace note was replaced with the one of the grace note */
	@Test
	public void graceNoteKeepsRhythm() {
		TGEffectGrace grace = this.factory.newEffectGrace();
		grace.setFret(9);
		grace.setDuration(TGEffectGrace.DURATION_THIRTY_SECOND);
		grace.setTransition(TGEffectGrace.TRANSITION_HAMMER);
		note(this.song, 1, 3).getEffect().setGrace(grace);
		TGSong read = writeAndRead();
		assertEquals(4, read.getTrack(0).getMeasure(0).countBeats());
		for (int i = 1; i <= 4; i++) {
			assertEquals(TGDuration.QUARTER, beat(read, 1, i).getVoice(0).getDuration().getValue());
			assertEquals(beat(this.song, 1, i).getStart(), beat(read, 1, i).getStart());
		}
		TGEffectGrace readGrace = note(read, 1, 3).getEffect().getGrace();
		assertEquals(9, readGrace.getFret());
		assertEquals(TGEffectGrace.DURATION_THIRTY_SECOND, readGrace.getDuration());
		assertEquals(TGEffectGrace.TRANSITION_HAMMER, readGrace.getTransition());
	}

	private void makePercussion() {
		TGTrack track = this.song.getTrack(0);
		for (int i = 0; i < this.song.countChannels(); i++) {
			TGChannel channel = this.song.getChannel(i);
			if (channel.getChannelId() == track.getChannelId()) channel.setBank(TGChannel.DEFAULT_PERCUSSION_BANK);
		}
		for (int s = 1; s <= track.stringCount(); s++) {
			track.getString(s).setValue(0);
		}
		int[] keys = {36, 38, 42, 38};
		for (int i = 0; i < 8; i++) {
			note(this.song, i / 4 + 1, i % 4 + 1).setValue(keys[i % 4]);
		}
	}

	@Test
	public void percussion() {
		makePercussion();
		TGSong read = writeAndRead();
		assertTrue(read.getTrack(0).isPercussion());
		assertEquals(36, note(read, 1, 1).getValue());
		assertEquals(38, note(read, 1, 2).getValue());
		assertEquals(42, note(read, 1, 3).getValue());
	}

	/** Guitar Pro can refer to a string which does not exist: these notes were lost. Key is defined by articulation, not by fret */
	@Test
	public void percussionWithoutValidString() throws IOException {
		makePercussion();
		TGSong read = readModified(xml -> xml.replaceAll("<String>\\d+</String>", "<String>6</String>").replaceAll("<Fret>\\d+</Fret></Property><Property name=\"Midi\">", "<Fret>99</Fret></Property><Property name=\"Midi\">"));
		assertEquals(1, beat(read, 1, 1).getVoice(0).countNotes());
		assertEquals(36, note(read, 1, 1).getValue());
		assertEquals(42, note(read, 1, 3).getValue());
	}

	@Test
	public void restsFillGaps() {
		TGMeasure measure = this.song.getTrack(0).getMeasure(0);
		measure.removeBeat(measure.getBeat(1));
		TGSong read = writeAndRead();
		assertEquals(4, read.getTrack(0).getMeasure(0).countBeats());
		assertTrue(beat(read, 1, 2).isRestBeat());
		assertEquals(3, note(read, 1, 3).getValue());
	}

	@Test
	public void tupletsDotsAndSecondVoice() {
		TGMeasure measure = this.song.getTrack(0).getMeasure(0);
		TGDuration duration = beat(this.song, 1, 1).getVoice(1).getDuration();
		beat(this.song, 1, 1).getVoice(1).setEmpty(false);
		duration.setValue(TGDuration.HALF);
		duration.setDotted(true);
		TGNote low = this.factory.newNote();
		low.setString(6);
		low.setValue(3);
		beat(this.song, 1, 1).getVoice(1).addNote(low);
		TGBeat last = measure.getBeat(3);
		last.getVoice(0).getDuration().setValue(TGDuration.EIGHTH);
		last.getVoice(0).getDuration().getDivision().setEnters(3);
		last.getVoice(0).getDuration().getDivision().setTimes(2);
		TGSong read = writeAndRead();
		assertEquals(3, beat(read, 1, 1).getVoice(1).getNote(0).getValue());
		assertTrue(beat(read, 1, 1).getVoice(1).getDuration().isDotted());
		assertEquals(3, beat(read, 1, 4).getVoice(0).getDuration().getDivision().getEnters());
	}

	@Test
	public void fourVoices() {
		for (int v = 1; v < 4; v++) {
			TGNote note = this.factory.newNote();
			note.setString(v + 1);
			note.setValue(v);
			beat(this.song, 1, 2).getVoice(v).setEmpty(false);
			beat(this.song, 1, 2).getVoice(v).getDuration().setValue(TGDuration.QUARTER);
			beat(this.song, 1, 2).getVoice(v).addNote(note);
		}
		TGSong read = writeAndRead();
		for (int v = 1; v < 4; v++) {
			assertEquals(v, beat(read, 1, 2).getVoice(v).getNote(0).getValue());
		}
	}
}
