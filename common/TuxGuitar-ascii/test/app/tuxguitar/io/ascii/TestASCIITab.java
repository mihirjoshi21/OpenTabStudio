package app.tuxguitar.io.ascii;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;

public class TestASCIITab {

	private static TGSong read(String... lines) {
		TGFactory factory = new TGFactory();
		TGSongReaderHandle handle = new TGSongReaderHandle();
		handle.setFactory(factory);
		handle.setInputStream(new ByteArrayInputStream(String.join("\n", lines).getBytes(StandardCharsets.UTF_8)));
		handle.setContext(new TGSongStreamContext());
		new ASCIISongReader().read(handle);
		new TGSongManager(factory).updatePreciseStart(handle.getSong());
		return handle.getSong();
	}

	private static String write(TGSong song) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setSong(song);
		handle.setFactory(new TGFactory());
		handle.setOutputStream(out);
		handle.setContext(new TGSongStreamContext());
		new ASCIISongWriter().write(handle);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	/** content of the first string, other ones are empty */
	private static String[] onFirstString(String content) {
		String empty = content.replaceAll("[^|]", "-");
		return new String[] {"e" + content, "B" + empty, "G" + empty, "D" + empty, "A" + empty, "E" + empty};
	}

	/** for each measure: start in 64ths / string : fret */
	private static String describe(TGSong song, int track) {
		StringBuilder text = new StringBuilder();
		for (int m = 0; m < song.countMeasureHeaders(); m++) {
			TGMeasure measure = song.getTrack(track).getMeasure(m);
			text.append(m > 0 ? "| " : "");
			for (TGBeat beat : measure.getBeats()) {
				for (TGNote note : beat.getVoice(0).getNotes()) {
					long start = Math.round((beat.getPreciseStart() - measure.getPreciseStart()) * 64.0 / TGDuration.WHOLE_PRECISE_DURATION);
					text.append(start + "/" + note.getString() + ":" + (note.isTiedNote() ? "~" : "") + note.getValue() + " ");
				}
			}
		}
		return text.toString().trim();
	}

	private static TGNoteEffect effect(String content, int index) {
		return note(content, index).getEffect();
	}

	private static TGNote note(String content, int index) {
		int count = 0;
		for (TGBeat beat : read(onFirstString(content)).getTrack(0).getMeasure(0).getBeats()) {
			for (TGNote note : beat.getVoice(0).getNotes()) {
				if (++count == index) {
					return note;
				}
			}
		}
		throw new AssertionError("no note " + index);
	}

	@Test
	public void rhythmIsDeducedFromSpaces() {
		assertEquals("0/1:0 8/1:2 16/1:3 24/1:5 32/1:0 40/1:2 48/1:3 56/1:5", describe(read(onFirstString("|-0-2-3-5-0-2-3-5-|")), 0));
		assertEquals("0/1:0 16/1:2 32/1:3 48/1:5", describe(read(onFirstString("|-0---2---3---5---|")), 0));
		assertEquals("0/1:0 32/1:2 | 32/1:7", describe(read(onFirstString("|-0-------2-------|---------7-------|")), 0));
		assertEquals("0/1:12 16/1:10 32/1:12 48/1:15", describe(read(onFirstString("|-12--10--12--15--|")), 0));
	}

	@Test
	public void triplets() {
		TGSong song = read(onFirstString("|-0-1-3-0-1-3-0-1-3-0-1-3-|"));
		assertEquals(12, song.getTrack(0).getMeasure(0).countBeats());
		assertEquals(3, song.getTrack(0).getMeasure(0).getBeat(0).getVoice(0).getDuration().getDivision().getEnters());
	}

	@Test
	public void chordsAndTuning() {
		TGSong song = read(
				"  Em              G/B",
				"e|-0---------------3---------------|",
				"B|-0---------------0---------------|",
				"G|-0---------------0---------------|",
				"D|-2---------------0---------------|",
				"A|-2---------------2---------------|",
				"D|-0-------------------------------|");
		assertEquals("0/1:0 0/2:0 0/3:0 0/4:2 0/5:2 0/6:0 32/1:3 32/2:0 32/3:0 32/4:0 32/5:2", describe(song, 0));
		assertEquals(38, song.getTrack(0).getString(6).getValue());
		assertEquals(64, song.getTrack(0).getString(1).getValue());
		assertEquals("Em", song.getTrack(0).getMeasure(0).getBeat(0).getChord().getName());
		assertEquals("G/B", song.getTrack(0).getMeasure(0).getBeat(1).getChord().getName());
	}

	@Test
	public void numbersWithDifferentWidths() {
		assertEquals("0/1:10 0/2:9 32/1:8 32/2:8", describe(read(
				"e|-10------8-------|",
				"B|--9------8-------|",
				"G|-----------------|",
				"D|-----------------|",
				"A|-----------------|",
				"E|-----------------|"), 0));
	}

	@Test
	public void otherInstruments() {
		TGSong bass = read("G|-----------------|", "D|-----------------|", "A|-----------------|", "E|-0---3---5---3---|");
		assertEquals("0/4:0 16/4:3 32/4:5 48/4:3", describe(bass, 0));
		assertEquals(28, bass.getTrack(0).getString(4).getValue());
		assertEquals(TGMeasure.CLEF_BASS, bass.getTrack(0).getMeasure(0).getClef());
		TGSong ukulele = read("A|-0-------|", "E|-0-------|", "C|-0-------|", "G|-0-------|");
		assertArrayEquals(new int[] {69, 64, 60, 67}, ukulele.getTrack(0).getStrings().stream().mapToInt(TGString::getValue).toArray());
		TGSong flat = read("Eb|-0-------|", "Bb|---------|", "Gb|---------|", "Db|---------|", "Ab|---------|", "Eb|---------|");
		assertArrayEquals(new int[] {63, 58, 54, 49, 44, 39}, flat.getTrack(0).getStrings().stream().mapToInt(TGString::getValue).toArray());
	}

	@Test
	public void legato() {
		assertTrue(effect("|-5h7-------|", 1).isHammer());
		assertFalse(effect("|-5h7-------|", 2).isHammer());
		assertTrue(effect("|-7p5-------|", 1).isHammer());
		assertTrue(effect("|-5/7-------|", 1).isSlide());
		assertTrue(effect("|-7\\5-------|", 1).isSlide());
		assertTrue(effect("|-5s7-------|", 1).isSlide());
		assertTrue(effect("|-5--/7-------|", 1).isSlide());
		assertFalse(effect("|-5/7-------|", 2).hasArticulation(TGArticulation.SLIDE_IN_BELOW));
	}

	@Test
	public void slidesFromAndToNowhere() {
		assertTrue(effect("|-/7--------|", 1).hasArticulation(TGArticulation.SLIDE_IN_BELOW));
		assertTrue(effect("|-\\7--------|", 1).hasArticulation(TGArticulation.SLIDE_IN_ABOVE));
		assertTrue(effect("|-7\\--------|", 1).hasArticulation(TGArticulation.SLIDE_OUT_DOWN));
		assertTrue(effect("|-7/--------|", 1).hasArticulation(TGArticulation.SLIDE_OUT_UP));
	}

	@Test
	public void bends() {
		assertEquals(4, effect("|-7b9-------|", 1).getBend().getPoints().get(1).getValue());
		assertEquals(2, effect("|-7b8-------|", 1).getBend().getPoints().get(1).getValue());
		assertEquals(4, effect("|-7b--------|", 1).getBend().getPoints().get(1).getValue());
		assertEquals(4, effect("|-7b(9)-----|", 1).getBend().getPoints().get(1).getValue());
		TGNoteEffect released = effect("|-7b9r7---5-|", 1);
		assertEquals(0, released.getBend().getPoints().get(released.getBend().getPoints().size() - 1).getValue());
		assertEquals("0/1:7 32/1:5", describe(read(onFirstString("|-7b9r7---5-------|")), 0).replaceAll("\\d+/1:~\\d ?", ""));
		assertEquals(7, note("|-9r7-------|", 1).getValue());
		assertEquals(4, effect("|-9r7-------|", 1).getBend().getPoints().get(0).getValue());
	}

	@Test
	public void otherSymbols() {
		assertTrue(effect("|-7~~~------|", 1).isVibrato());
		assertTrue(effect("|-x---------|", 1).isDeadNote());
		assertTrue(effect("|-<12>------|", 1).isHarmonic());
		assertEquals(12, note("|-<12>------|", 1).getValue());
		assertTrue(effect("|-(5)-------|", 1).isGhostNote());
		assertEquals("0/1:5 32/1:~5", describe(read(onFirstString("|-5---(5)--|")), 0));
		assertTrue(effect("|-t12p5-----|", 1).isTapping());
	}

	@Test
	public void palmMute() {
		TGSong song = read(
				"   PM------|",
				"e|-----------------|",
				"B|-----------------|",
				"G|-----------------|",
				"D|-----------------|",
				"A|-2-2-2-2-5-5-5-5-|",
				"E|-0-0-0-0---------|");
		TGMeasure measure = song.getTrack(0).getMeasure(0);
		assertTrue(measure.getBeat(3).getVoice(0).getNote(0).getEffect().isPalmMute());
		assertFalse(measure.getBeat(4).getVoice(0).getNote(0).getEffect().isPalmMute());
	}

	@Test
	public void repeats() {
		TGSong song = read(
				"e||-----------------|-----------------||-----------------|",
				"B||-----------------|-----------------||-----------------|",
				"G||*----------------|----------------*||-----------------|",
				"D||*----------------|----------------*||-----------------|",
				"A||-0---0---0---0---|-3---3---3---3---||-----------------|",
				"E||-----------------|-----------------||-----------------|");
		assertEquals(3, song.countMeasureHeaders());
		assertTrue(song.getMeasureHeader(0).isRepeatOpen());
		assertEquals(1, song.getMeasureHeader(1).getRepeatClose());
		assertEquals("0/5:0 16/5:0 32/5:0 48/5:0 | 0/5:3 16/5:3 32/5:3 48/5:3 |", describe(song, 0));

		String[] lines = onFirstString("|-0---0---0---0---|");
		lines[2] += "  x4";
		song = read(lines);
		assertTrue(song.getMeasureHeader(0).isRepeatOpen());
		assertEquals(3, song.getMeasureHeader(0).getRepeatClose());
	}

	@Test
	public void informationAndSections() {
		TGSong song = read("Title: A song", "Artist: Somebody", "Tempo: 96 bpm", "Capo: 2nd fret", "Time: 3/4", "", "[Chorus]",
				"e|-0---2---3---|", "B|-------------|", "G|-------------|", "D|-------------|", "A|-------------|", "E|-------------|", "some words", "",
				"e|-0---2---3---|", "B|-------------|", "G|-------------|", "D|-------------|", "A|-------------|", "E|-------------|");
		assertEquals("A song", song.getName());
		assertEquals("Somebody", song.getArtist());
		assertEquals(96, song.getMeasureHeader(0).getTempo().getQuarterValue());
		assertEquals(2, song.getTrack(0).getCapo());
		assertEquals(3, song.getMeasureHeader(1).getTimeSignature().getNumerator());
		assertEquals("Chorus", song.getMeasureHeader(0).getMarker().getTitle());
		assertNull(song.getMeasureHeader(1).getMarker());
		assertEquals("0/1:0 16/1:2 32/1:3 | 0/1:0 16/1:2 32/1:3", describe(song, 0));
	}

	@Test
	public void lettersGiveTheRhythm() {
		String[] tab = onFirstString("|-0---2--3--5---|");
		String[] lines = new String[tab.length + 1];
		System.arraycopy(tab, 0, lines, 1, tab.length);
		lines[0] = "  Q.  E  Q  Q";
		TGSong song = read(lines);
		assertEquals("0/1:0 24/1:2 32/1:3 48/1:5", describe(song, 0));
		assertTrue(song.getTrack(0).getMeasure(0).getBeat(0).getVoice(0).getDuration().isDotted());
	}

	@Test
	public void noBarLines() {
		StringBuilder content = new StringBuilder("|");
		for (int i = 0; i < 40; i++) {
			content.append("-" + i % 10);
		}
		TGSong song = read(onFirstString(content + "-|"));
		assertEquals(5, song.countMeasureHeaders());
		assertTrue(describe(song, 0).startsWith("0/1:0 8/1:1 16/1:2 24/1:3 32/1:4 40/1:5 48/1:6 56/1:7 | 0/1:8"));
	}

	@Test
	public void otherTextsAreRejected() {
		ASCIIFileFormatDetector detector = new ASCIIFileFormatDetector();
		for (String text : new String[] {"", "hello\nworld", "-----\n-----\n", "|a|b|\n|---|---|\n|1|2|\n|3|4|\n", "e|-----|\nB|-----|\n"}) {
			assertNull(detector.getFileFormat(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))), text);
			assertThrows(TGFileFormatException.class, () -> read(text));
		}
		assertNull(detector.getFileFormat(new ByteArrayInputStream(new byte[] {0, 1, 2, (byte) 200})));
		assertNotNull(detector.getFileFormat(new ByteArrayInputStream(String.join("\r\n", onFirstString("|-0---|")).getBytes(StandardCharsets.UTF_8))));
	}

	/** what is exported can be opened again, with the same notes and the same rhythm */
	@Test
	public void writeAndRead() {
		TGSong song = read("Title: A song", "Tempo: 132", "Track 1: Lead",
				"  q.  e  h      e3 e3  e3 q    s   s   e  q  ",
				"e|-0--1h-3------|-0--1/--3--5b7----------(8)--12-|",
				"B|--------------|-0------------------------------|",
				"G|--------------|--------------------------------|",
				"D|--------------|--------------------------------|",
				"A|--------------|--------------------------------|",
				"E|--------------|--------------------------------|", "",
				"Track 2: Bass", "G|--------|", "D|--------|", "A|-3------|", "E|--------|");
		assertEquals(2, song.countTracks());
		TGSong again = read(write(song).split("\n"));
		assertEquals("A song", again.getName());
		assertEquals(132, again.getMeasureHeader(0).getTempo().getQuarterValue());
		assertEquals(2, again.countTracks());
		assertEquals("Bass", again.getTrack(1).getName());
		for (int t = 0; t < 2; t++) {
			assertEquals(describe(song, t), describe(again, t));
		}
		assertTrue(again.getTrack(0).getMeasure(0).getBeat(1).getVoice(0).getNote(0).getEffect().isHammer());
		assertTrue(again.getTrack(0).getMeasure(1).getBeat(3).getVoice(0).getNote(0).getEffect().isBend());
	}
}
