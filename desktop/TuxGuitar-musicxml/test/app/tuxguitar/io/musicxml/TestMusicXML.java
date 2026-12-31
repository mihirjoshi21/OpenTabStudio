package app.tuxguitar.io.musicxml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGFingering;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectGrace;

public class TestMusicXML {

	private static final String HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 4.0 Partwise//EN\" \"http://www.musicxml.org/dtds/partwise.dtd\">";
	private static final String ATTRIBUTES = "<attributes><divisions>2</divisions><key><fifths>-3</fifths></key><time><beats>4</beats><beat-type>4</beat-type></time><clef><sign>G</sign><line>2</line></clef></attributes>";

	private static TGSong read(byte[] content) {
		TGFactory factory = new TGFactory();
		TGSongReaderHandle handle = new TGSongReaderHandle();
		handle.setFactory(factory);
		handle.setInputStream(new ByteArrayInputStream(content));
		handle.setContext(new TGSongStreamContext());
		new MusicXMLSongReader().read(handle);
		new TGSongManager(factory).updatePreciseStart(handle.getSong());
		return handle.getSong();
	}

	private static String score(String... measures) {
		StringBuilder xml = new StringBuilder(HEADER + "<score-partwise version=\"4.0\"><work><work-title>Title</work-title></work><part-list><score-part id=\"P1\"><part-name>Lead</part-name></score-part></part-list><part id=\"P1\">");
		for (int i = 0; i < measures.length; i++) {
			xml.append("<measure number=\"" + (i + 1) + "\">" + measures[i] + "</measure>");
		}
		return xml + "</part></score-partwise>";
	}

	private static TGSong readMeasures(String... measures) {
		return read(score(measures).getBytes(StandardCharsets.UTF_8));
	}

	/** duration is in eighths */
	private static String note(String step, int octave, int duration, String type, String more) {
		return "<note><pitch><step>" + step + "</step><octave>" + octave + "</octave></pitch><duration>" + duration + "</duration><voice>1</voice><type>" + type + "</type>" + more + "</note>";
	}

	private static String quarters(int count) {
		String notes = "";
		for (int i = 0; i < count; i++) notes += note("E", 4, 2, "quarter", "");
		return notes;
	}

	private static TGBeat beat(TGSong song, int measure, int beat) {
		return song.getTrack(0).getMeasure(measure - 1).getBeat(beat - 1);
	}

	private static TGNote firstNote(TGSong song, int measure, int beat) {
		return beat(song, measure, beat).getVoice(0).getNote(0);
	}

	private static int pitch(TGNote note) {
		TGTrack track = note.getVoice().getBeat().getMeasure().getTrack();
		return track.getString(note.getString()).getValue() + note.getValue();
	}

	// ---- files of other applications

	@Test
	public void notesAndAttributes() {
		TGSong song = readMeasures(ATTRIBUTES + note("C", 4, 2, "quarter", "") + note("E", 4, 1, "eighth", "") + note("G", 4, 1, "eighth", "") + note("C", 5, 4, "half", ""), quarters(4));
		assertEquals("Title", song.getName());
		assertEquals("Lead", song.getTrack(0).getName());
		assertEquals(2, song.countMeasureHeaders());
		assertEquals(10, song.getTrack(0).getMeasure(0).getKeySignature());
		assertEquals(10, song.getTrack(0).getMeasure(1).getKeySignature());
		assertEquals(60, pitch(firstNote(song, 1, 1)));
		assertEquals(64, pitch(firstNote(song, 1, 2)));
		assertEquals(72, pitch(firstNote(song, 1, 4)));
		assertEquals(TGDuration.EIGHTH, beat(song, 1, 3).getVoice(0).getDuration().getValue());
		assertEquals(TGDuration.HALF, beat(song, 1, 4).getVoice(0).getDuration().getValue());
	}

	@Test
	public void compressedFile() throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ZipOutputStream zip = new ZipOutputStream(out);
		zip.putNextEntry(new ZipEntry("other.xml"));
		zip.write("<other/>".getBytes(StandardCharsets.UTF_8));
		zip.putNextEntry(new ZipEntry("META-INF/container.xml"));
		zip.write("<container><rootfiles><rootfile full-path=\"music/score.xml\"/></rootfiles></container>".getBytes(StandardCharsets.UTF_8));
		zip.putNextEntry(new ZipEntry("music/score.xml"));
		zip.write(score(ATTRIBUTES + quarters(4)).getBytes(StandardCharsets.UTF_8));
		zip.close();
		assertEquals(4, read(out.toByteArray()).getTrack(0).getMeasure(0).countBeats());
		assertEquals(MusicXMLSongReader.FILE_FORMAT, new MusicXMLFileFormatDetector().getFileFormat(new ByteArrayInputStream(out.toByteArray())));
	}

	@Test
	public void timewise() {
		String xml = HEADER.replace("partwise", "timewise") + "<score-timewise><part-list><score-part id=\"A\"><part-name>A</part-name></score-part><score-part id=\"B\"><part-name>B</part-name></score-part></part-list>"
				+ "<measure number=\"1\"><part id=\"A\">" + ATTRIBUTES + quarters(4) + "</part><part id=\"B\">" + ATTRIBUTES + quarters(4) + "</part></measure></score-timewise>";
		TGSong song = read(xml.getBytes(StandardCharsets.UTF_8));
		assertEquals(2, song.countTracks());
		assertEquals("B", song.getTrack(1).getName());
		assertEquals(4, song.getTrack(1).getMeasure(0).countBeats());
	}

	@Test
	public void otherFilesAreRejected() {
		assertNull(new MusicXMLFileFormatDetector().getFileFormat(new ByteArrayInputStream("<html/>".getBytes(StandardCharsets.UTF_8))));
		assertNull(new MusicXMLFileFormatDetector().getFileFormat(new ByteArrayInputStream(new byte[] {1, 2, 3})));
		assertThrows(TGFileFormatException.class, () -> read("<score-partwise/>".getBytes(StandardCharsets.UTF_8)));
	}

	/** content of the disk shall never be read because of a score */
	@Test
	public void externalEntitiesAreNotLoaded() throws IOException {
		File secret = File.createTempFile("secret", ".txt");
		try {
			Files.write(secret.toPath(), "secret".getBytes(StandardCharsets.UTF_8));
			String xml = score(ATTRIBUTES + quarters(4)).replaceFirst("<!DOCTYPE[^>]*>", "<!DOCTYPE score-partwise [<!ENTITY x SYSTEM \"" + secret.toURI() + "\">]>").replace("Title", "Title&x;");
			String title = "";
			try {
				title = read(xml.getBytes(StandardCharsets.UTF_8)).getName();
			} catch (TGFileFormatException e) {
				// refused: that is fine
			}
			assertFalse(title.contains("secret"));
		} finally {
			secret.delete();
		}
	}

	@Test
	public void tiedNoteAcrossMeasures() {
		TGSong song = readMeasures(ATTRIBUTES + note("A", 4, 8, "whole", "<tie type=\"start\"/>"), note("A", 4, 8, "whole", "<tie type=\"stop\"/>"));
		assertFalse(firstNote(song, 1, 1).isTiedNote());
		assertTrue(firstNote(song, 2, 1).isTiedNote());
		assertEquals(firstNote(song, 1, 1).getString(), firstNote(song, 2, 1).getString());
	}

	/** there is no symbol for 5 eighths */
	@Test
	public void durationWithoutSymbolIsSplit() {
		TGSong song = readMeasures(ATTRIBUTES + note("A", 4, 5, "", "") + note("A", 4, 3, "quarter", "<dot/>"));
		int length = 0;
		for (TGBeat beat : song.getTrack(0).getMeasure(0).getBeats()) {
			length += beat.getVoice(0).getDuration().getTime();
		}
		assertEquals(4 * TGDuration.QUARTER_TIME, length);
		assertFalse(firstNote(song, 1, 1).isTiedNote());
		assertTrue(firstNote(song, 1, 2).isTiedNote());
	}

	@Test
	public void missingTimeIsFilledWithRests() {
		TGSong song = readMeasures(ATTRIBUTES + "<forward><duration>4</duration></forward>" + note("A", 4, 2, "quarter", ""));
		TGMeasure measure = song.getTrack(0).getMeasure(0);
		assertTrue(measure.getBeat(0).isRestBeat());
		assertEquals(3 * TGDuration.QUARTER_TIME, measure.getBeats().stream().filter(beat -> !beat.isRestBeat()).findFirst().get().getStart());
		assertTrue(measure.getBeat(measure.countBeats() - 1).isRestBeat());
	}

	@Test
	public void pickupIsAtTheEndOfTheMeasure() {
		TGSong song = read(score(ATTRIBUTES + note("A", 4, 2, "quarter", ""), quarters(4)).replace("measure number=\"1\"", "measure number=\"0\" implicit=\"yes\"").getBytes(StandardCharsets.UTF_8));
		TGMeasure measure = song.getTrack(0).getMeasure(0);
		TGBeat last = measure.getBeat(measure.countBeats() - 1);
		assertFalse(last.isRestBeat());
		assertEquals(4 * TGDuration.QUARTER_TIME, last.getStart());
	}

	@Test
	public void measureWithoutTimeSignatureIsExtended() {
		TGSong song = readMeasures(ATTRIBUTES + quarters(7), quarters(4));
		assertEquals(7, song.getMeasureHeader(0).getTimeSignature().getNumerator());
		assertEquals(7, song.getTrack(0).getMeasure(0).countBeats());
		assertEquals(4, song.getMeasureHeader(1).getTimeSignature().getNumerator());
	}

	@Test
	public void chordsAreGivenDifferentStrings() {
		String chord = note("E", 2, 8, "whole", "") + note("B", 2, 8, "whole", "").replace("<note>", "<note><chord/>") + note("E", 3, 8, "whole", "").replace("<note>", "<note><chord/>") + note("G", 3, 8, "whole", "").replace("<note>", "<note><chord/>");
		TGBeat beat = beat(readMeasures(ATTRIBUTES + chord), 1, 1);
		assertEquals(4, beat.getVoice(0).countNotes());
		assertEquals(4, beat.getVoice(0).getNotes().stream().map(TGNote::getString).distinct().count());
		assertTrue(beat.getVoice(0).getNotes().stream().allMatch(note -> note.getValue() <= 4), "open position");
	}

	@Test
	public void nestedTuplet() {
		// 3 sixteenths in the time of 2, in a triplet of eighths
		String nested = "<time-modification><actual-notes>9</actual-notes><normal-notes>4</normal-notes></time-modification>";
		String triplet = "<time-modification><actual-notes>3</actual-notes><normal-notes>2</normal-notes></time-modification>";
		String attributes = ATTRIBUTES.replaceAll("<divisions>[0-9]+</divisions>", "<divisions>9</divisions>");
		TGSong song = readMeasures(attributes + note("C", 4, 3, "eighth", triplet) + note("D", 4, 1, "16th", nested) + note("E", 4, 1, "16th", nested) + note("F", 4, 1, "16th", nested)
				+ note("G", 4, 3, "eighth", triplet) + note("C", 5, 27, "half", "<dot/>"));
		TGSong copy = read(write(song));
		for (TGSong s : new TGSong[] {song, copy}) {
			assertEquals(6, s.getTrack(0).getMeasure(0).countBeats());
			for (int i = 1; i <= 6; i++) {
				assertEquals(i >= 2 && i <= 4, beat(s, 1, i).getVoice(0).getDuration().isNested());
			}
		}
	}

	@Test
	public void voices() {
		String xml = ATTRIBUTES + quarters(4);
		for (int voice = 2; voice <= 5; voice++) {
			xml += "<backup><duration>8</duration></backup>" + note("A", 2 + (voice % 2), 8, "whole", "").replace("<voice>1", "<voice>" + voice);
		}
		TGBeat beat = beat(readMeasures(xml), 1, 1);
		for (int v = 0; v < TGBeat.MAX_VOICES; v++) {
			assertFalse(beat.getVoice(v).isRestVoice());
		}
		// a fifth one does not exist: its note is moved to another voice
		assertEquals(5, beat.getVoice(0).countNotes() + beat.getVoice(1).countNotes() + beat.getVoice(2).countNotes() + beat.getVoice(3).countNotes());
	}

	@Test
	public void eachStaffIsATrack() {
		String staves = ATTRIBUTES.replace("<clef>", "<staves>2</staves><clef number=\"2\"><sign>F</sign><line>4</line></clef><clef number=\"1\">");
		TGSong song = readMeasures(staves + quarters(4).replace("</note>", "<staff>1</staff></note>") + "<backup><duration>8</duration></backup>" + note("C", 2, 8, "whole", "<staff>2</staff>"));
		assertEquals(2, song.countTracks());
		assertEquals(4, song.getTrack(0).getMeasure(0).countBeats());
		assertEquals(TGMeasure.CLEF_BASS, song.getTrack(1).getMeasure(0).getClef());
		assertEquals(36, pitch(song.getTrack(1).getMeasure(0).getBeat(0).getVoice(0).getNote(0)));
	}

	@Test
	public void percussion() {
		String xml = score(ATTRIBUTES + quarters(4).replaceFirst("<pitch>.*?</pitch>", "<unpitched/>").replaceFirst("<voice>1", "<instrument id=\"P1-X\"/><voice>1"));
		xml = xml.replace("</part-name>", "</part-name><score-instrument id=\"P1-X\"><instrument-name>Snare</instrument-name></score-instrument><midi-instrument id=\"P1-X\"><midi-channel>10</midi-channel><midi-unpitched>39</midi-unpitched></midi-instrument>");
		TGSong song = read(xml.getBytes(StandardCharsets.UTF_8));
		assertTrue(song.getTrack(0).isPercussion());
		assertEquals(38, firstNote(song, 1, 1).getValue());
	}

	@Test
	public void repeatsAndEndings() {
		TGSong song = readMeasures(ATTRIBUTES + "<barline location=\"left\"><repeat direction=\"forward\"/></barline>" + quarters(4),
				"<barline location=\"left\"><ending number=\"1, 2\" type=\"start\"/></barline>" + quarters(4),
				quarters(4) + "<barline location=\"right\"><ending number=\"1, 2\" type=\"stop\"/><repeat direction=\"backward\" times=\"3\"/></barline>", quarters(4));
		assertTrue(song.getMeasureHeader(0).isRepeatOpen());
		assertEquals(3, song.getMeasureHeader(1).getRepeatAlternative());
		assertEquals(3, song.getMeasureHeader(2).getRepeatAlternative());
		assertEquals(2, song.getMeasureHeader(2).getRepeatClose());
		assertEquals(0, song.getMeasureHeader(3).getRepeatAlternative());
	}

	@Test
	public void tempoChanges() {
		String direction = "<direction><direction-type><metronome><beat-unit>quarter</beat-unit><beat-unit-dot/><per-minute>60</per-minute></metronome></direction-type></direction>";
		TGSong song = readMeasures(ATTRIBUTES + direction + quarters(2) + "<direction><direction-type><words>faster</words></direction-type><sound tempo=\"132.5\"/></direction>" + quarters(2), quarters(4));
		TGMeasureHeader header = song.getMeasureHeader(0);
		assertEquals(90, header.getTempo().getPreciseQuarterValue(), 0.001);
		assertEquals(132.5, header.getAutomations().get(TGAutomationType.TEMPO, 2 * TGDuration.QUARTER_TIME).getValue(), 0.001);
		assertEquals(132.5, song.getMeasureHeader(1).getTempo().getPreciseQuarterValue(), 0.001);
		assertEquals("faster", beat(song, 1, 3).getText().getValue());
	}

	@Test
	public void dynamicsLyricsAndChordNames() {
		String dynamics = "<direction><direction-type><dynamics><pp/></dynamics></direction-type></direction>";
		String harmony = "<harmony><root><root-step>B</root-step><root-alter>-1</root-alter></root><kind>minor-seventh</kind><bass><bass-step>F</bass-step></bass></harmony>";
		TGSong song = readMeasures(ATTRIBUTES + quarters(1) + dynamics + harmony + note("E", 4, 2, "quarter", "<lyric><syllabic>begin</syllabic><text>Hel</text></lyric>") + note("E", 4, 2, "quarter", "") + note("E", 4, 2, "quarter", "<lyric><syllabic>end</syllabic><text>lo</text></lyric>"));
		assertEquals(TGVelocities.DEFAULT, firstNote(song, 1, 1).getVelocity());
		assertEquals(TGVelocities.PIANISSIMO, firstNote(song, 1, 2).getVelocity());
		assertEquals("Bbm7/F", beat(song, 1, 2).getChord().getName());
		assertEquals(4, song.getTrack(0).getLyrics().getLyricBeats().length);
		assertEquals("Hel-", song.getTrack(0).getLyrics().getLyricBeats()[1]);
		assertEquals("lo", song.getTrack(0).getLyrics().getLyricBeats()[3]);
	}

	// ---- files of this application: written, then read again

	private final TGFactory factory = new TGFactory();

	private static byte[] write(TGSong song) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setSong(song);
		handle.setFactory(new TGFactory());
		handle.setOutputStream(out);
		handle.setContext(new TGSongStreamContext());
		new MusicXMLSongWriter().write(handle);
		return out.toByteArray();
	}

	private static TGSong song() {
		return readMeasures(ATTRIBUTES + quarters(4), quarters(4));
	}

	@Test
	public void writeAndReadArticulations() {
		for (TGArticulation articulation : new TGArticulation[] {TGArticulation.LEFT_HAND_TAPPING, TGArticulation.UPPER_MORDENT, TGArticulation.LOWER_MORDENT, TGArticulation.TURN, TGArticulation.INVERTED_TURN,
				TGArticulation.TENUTO, TGArticulation.SLIDE_IN_BELOW, TGArticulation.SLIDE_IN_ABOVE, TGArticulation.SLIDE_OUT_DOWN, TGArticulation.SLIDE_OUT_UP}) {
			TGSong song = song();
			firstNote(song, 1, 2).getEffect().setArticulation(articulation, true);
			TGSong read = read(write(song));
			assertTrue(firstNote(read, 1, 2).getEffect().hasArticulation(articulation), articulation.getCode());
			assertTrue(firstNote(read, 1, 3).getEffect().getArticulations().isEmpty(), articulation.getCode());
		}
	}

	@Test
	public void writeAndReadDirections() {
		for (TGDirection direction : TGDirection.values()) {
			if (direction != TGDirection.SEGNO_SEGNO && direction != TGDirection.DOUBLE_CODA) {	// these signs do not exist in MusicXML
				TGSong song = song();
				song.getMeasureHeader(1).setDirection(direction, true);
				assertTrue(read(write(song)).getMeasureHeader(1).hasDirection(direction), direction.getCode());
			}
		}
	}

	@Test
	public void writeAndReadSpans() {
		for (TGSpan span : TGSpan.values()) {
			TGSong song = song();
			beat(song, 1, 3).addSpan(span, true);
			beat(song, 1, 4).addSpan(span, false);
			beat(song, 2, 1).addSpan(span, false);
			TGSong read = read(write(song));
			assertFalse(beat(read, 1, 2).isInSpan(span), span.getCode());
			assertTrue(beat(read, 1, 3).isSpanStart(span), span.getCode());
			assertTrue(beat(read, 1, 4).isInSpan(span) && !beat(read, 1, 4).isSpanStart(span), span.getCode());
			assertTrue(beat(read, 2, 1).isInSpan(span), span.getCode());
			assertFalse(beat(read, 2, 2).isInSpan(span), span.getCode());
		}
	}

	@Test
	public void writeAndReadNoteSymbols() {
		TGSong song = song();
		song.getTrack(0).setCapo(2);
		beat(song, 1, 1).setMark(TGBeatMark.FERMATA_LONG, true);
		beat(song, 1, 2).setMark(TGBeatMark.SLASH, true);
		firstNote(song, 1, 2).setFinger(true, TGFingering.LEFT_RING);
		firstNote(song, 1, 2).setFinger(false, TGFingering.RIGHT_INDEX);
		firstNote(song, 1, 3).getEffect().setVibrato(true);
		firstNote(song, 1, 4).getEffect().setLetRing(true);
		TGEffectGrace grace = this.factory.newEffectGrace();
		grace.setFret(3);
		grace.setTransition(TGEffectGrace.TRANSITION_HAMMER);
		firstNote(song, 2, 1).getEffect().setGrace(grace);
		TGEffectBend bend = this.factory.newEffectBend();
		bend.addPoint(0, 0);
		bend.addPoint(6, 4);
		bend.addPoint(12, 4);
		firstNote(song, 2, 2).getEffect().setBend(bend);
		TGSong read = read(write(song));
		assertEquals(2, read.getTrack(0).getCapo());
		assertTrue(beat(read, 1, 1).hasMark(TGBeatMark.FERMATA_LONG));
		assertTrue(beat(read, 1, 2).hasMark(TGBeatMark.SLASH));
		assertFalse(beat(read, 1, 3).hasMark(TGBeatMark.SLASH));
		assertEquals(TGFingering.LEFT_RING, firstNote(read, 1, 2).getFinger(true));
		assertEquals(TGFingering.RIGHT_INDEX, firstNote(read, 1, 2).getFinger(false));
		assertTrue(firstNote(read, 1, 3).getEffect().isVibrato());
		assertTrue(firstNote(read, 1, 4).getEffect().isLetRing());
		TGEffectGrace readGrace = firstNote(read, 2, 1).getEffect().getGrace();
		assertNotNull(readGrace);
		assertEquals(3, readGrace.getFret());
		assertEquals(TGEffectGrace.TRANSITION_HAMMER, readGrace.getTransition());
		TGEffectBend readBend = firstNote(read, 2, 2).getEffect().getBend();
		assertEquals(4, readBend.getPoints().get(readBend.getPoints().size() - 1).getValue());
	}

	/** strings have to be the ones of the tablature, not the ones that would be chosen for these pitches */
	@Test
	public void writeAndReadStrings() {
		TGSong song = song();
		firstNote(song, 1, 1).setString(5);
		firstNote(song, 1, 1).setValue(19);
		TGSong read = read(write(song));
		assertEquals(5, firstNote(read, 1, 1).getString());
		assertEquals(19, firstNote(read, 1, 1).getValue());
		assertEquals(1, read.countTracks());
	}

	/** second staff was shifted when content of a measure did not match its time signature */
	@Test
	public void writeAndReadIncompleteMeasure() {
		TGSong song = song();
		TGMeasure measure = song.getTrack(0).getMeasure(0);
		measure.removeBeat(measure.getBeat(3));
		TGSong read = read(write(song));
		for (int i = 1; i <= 3; i++) {
			assertFalse(beat(read, 1, i).isRestBeat());
			assertEquals(i * TGDuration.QUARTER_TIME, beat(read, 1, i).getStart());
		}
	}

	@Test
	public void writeLineBreak() {
		TGSong song = song();
		song.getMeasureHeader(1).setLineBreak(true);
		String xml = new String(write(song), StandardCharsets.UTF_8);
		assertEquals(2, xml.split("new-system=\"yes\"").length);
		assertTrue(xml.indexOf("new-system") > xml.indexOf("<measure number=\"2\""));
	}

	@Test
	public void clefOnAnotherLine() {
		TGSong song = song();
		song.getTrack(0).getMeasure(1).setClefShift(-2);
		TGSong read = read(write(song));
		assertEquals(0, read.getTrack(0).getMeasure(0).getClefShift());
		assertEquals(-2, read.getTrack(0).getMeasure(1).getClefShift());
	}
}
