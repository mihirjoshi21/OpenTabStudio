package app.tuxguitar.io.notation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGVoice;

public class TestNotationFormats {

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static Score read(NotationFormat format, String text) throws Exception {
		return format.read(bytes(text));
	}

	/** for example: C4/4 [C4 E4]/8. ~ is a tie, * a tuplet */
	private static String describe(List<Event> events) {
		StringBuilder text = new StringBuilder();
		for (Event event : events) {
			text.append(text.length() > 0 ? " " : "").append(event.pitches.size() > 1 ? "[" : "");
			boolean first = true;
			boolean tie = false;
			for (Pitch pitch : event.pitches) {
				text.append(first ? "" : " ").append(pitch.step).append(pitch.alter > 0 ? "##".substring(0, pitch.alter) : "bb".substring(0, -pitch.alter)).append(pitch.octave);
				first = false;
				tie |= pitch.tieStart;
			}
			text.append(event.pitches.size() > 1 ? "]" : event.pitches.isEmpty() ? "r" : "");
			text.append(event.grace ? "/grace" : "/" + event.type + "...".substring(0, event.dots) + (event.actual != 1 ? "*" + event.actual : "")).append(tie ? "~" : "");
		}
		return text.toString();
	}

	private static String describe(Score score, int part, int measure) {
		return describe(score.parts.get(part - 1).measures.get(measure - 1).voices.get(0));
	}

	private static String repeats(Part part) {
		StringBuilder text = new StringBuilder();
		for (Measure measure : part.measures) {
			text.append(measure.repeatStart ? "|:" : "|").append(measure.ending > 0 ? "[" + ScoreConverter.getEndingNumbers(measure.ending) : "").append(measure.repeatEnd > 0 ? ":" + measure.repeatEnd : "");
		}
		return text.toString();
	}

	private static Event event(String pitches, int type, int dots) {
		Event event = new Event();
		event.type = type;
		event.dots = dots;
		for (String name : pitches.split(" ")) {
			if (!name.isEmpty()) {
				event.pitches.add(new Pitch(name.charAt(0), name.contains("#") ? 1 : name.contains("b") ? -1 : 0, name.charAt(name.length() - 1) - '0'));
			}
		}
		return event;
	}

	/** a bit of everything, in 2 parts */
	private static Score createScore() {
		Score score = new Score();
		score.title = "Tom & \"Jerry\"";
		score.composer = "Someone <else>";
		Part part = new Part("Lead");
		part.program = 27;
		score.parts.add(part);
		Measure measure = part.addMeasure();
		measure.key = 2;
		measure.beats = 3;
		measure.beatType = 4;
		measure.clef = "G2";
		measure.tempo = 96;
		measure.repeatStart = true;
		List<Event> events = measure.voice(0);
		events.add(event("F#4", 4, 1));
		events.add(event("G4", 8, 0));
		events.add(event("A4 C#5", 4, 0));
		measure = part.addMeasure();
		measure.ending = 1;
		measure.repeatEnd = 2;
		events = measure.voice(0);
		for (String name : new String[] {"C5", "C5", "B4"}) {
			Event triplet = event(name, 8, 0);
			triplet.actual = 3;
			triplet.normal = 2;
			events.add(triplet);
		}
		events.add(event("Bb4", 16, 0));
		events.add(event("A#4", 16, 0));
		events.add(event("G#3", 8, 0));
		Event tied = event("E5", 4, 0);
		tied.pitches.get(0).tieStart = true;
		events.add(tied);
		measure = part.addMeasure();
		measure.ending = 2;
		events = measure.voice(0);
		tied = event("E5", 2, 0);
		tied.pitches.get(0).tieStop = true;
		events.add(tied);
		events.add(event("", 4, 0));
		measure = part.addMeasure();
		measure.key = -3;
		measure.beats = 4;
		measure.beatType = 4;
		measure.voice(0).add(event("Eb6", 1, 0));

		part = new Part("Bass");
		part.program = 33;
		score.parts.add(part);
		for (int m = 0; m < 4; m++) {
			Measure source = score.parts.get(0).measures.get(m);
			measure = part.addMeasure();
			measure.key = source.key;
			measure.beats = source.beats;
			measure.beatType = source.beatType;
			measure.clef = (m == 0 ? "F4" : null);
			measure.repeatStart = source.repeatStart;
			measure.repeatEnd = source.repeatEnd;
			measure.ending = source.ending;
			measure.voice(0).add(m == 3 ? event("Ab2", 1, 0) : event("D2", 2, 1));
		}
		return score;
	}

	private static final String[] NOTES = {"F#4/4. G4/8 [A4 C#5]/4", "C5/8*3 C5/8*3 B4/8*3 Bb4/16 A#4/16 G#3/8 E5/4~", "E5/2 r/4", "Eb6/1"};

	private static Score copy(NotationFormat format, Score score) throws Exception {
		return format.read(format.write(score));
	}

	private static void checkFirstPart(Score score, String... notes) {
		for (int m = 0; m < notes.length; m++) {
			assertEquals(notes[m], describe(score, 1, m + 1), "measure " + (m + 1));
		}
		assertEquals(notes.length, score.parts.get(0).measures.size());
		Measure first = score.parts.get(0).measures.get(0);
		assertEquals(2, first.key);
		assertEquals(3, first.beats);
		assertEquals(4, first.beatType);
		assertEquals(-3, score.parts.get(0).measures.get(3).key);
		assertEquals(4, score.parts.get(0).measures.get(3).beats);
	}

	private static void checkBass(Score score) {
		assertEquals(2, score.parts.size());
		assertEquals("Bass", score.parts.get(1).name);
		assertEquals("D2/2.", describe(score, 2, 1));
		assertEquals("Ab2/1", describe(score, 2, 4));
		assertEquals("F4", score.parts.get(1).measures.get(0).clef);
	}

	private static void checkTexts(Score score) {
		assertEquals("Tom & \"Jerry\"", score.title);
		assertEquals("Someone <else>", score.composer);
	}

	// ---- what is written can be read again

	@Test
	public void copyWithAbc() throws Exception {
		Score score = copy(new AbcFormat(), createScore());
		checkFirstPart(score, NOTES);
		checkBass(score);
		checkTexts(score);
		assertEquals(27, score.parts.get(0).program);
		assertEquals(96, score.parts.get(0).measures.get(0).tempo);
		assertEquals("|:|[1:2|[2|", repeats(score.parts.get(0)));
		assertEquals("|:|[1:2|[2|", repeats(score.parts.get(1)));
	}

	@Test
	public void copyWithMei() throws Exception {
		Score score = copy(new MeiFormat(), createScore());
		checkFirstPart(score, NOTES);
		checkBass(score);
		checkTexts(score);
		assertEquals(27, score.parts.get(0).program);
		assertEquals(96, score.parts.get(0).measures.get(0).tempo);
		assertEquals("|:|[1:2|[2|", repeats(score.parts.get(0)));
	}

	@Test
	public void copyWithMuseScore() throws Exception {
		for (boolean compressed : new boolean[] {true, false}) {
			Score score = copy(new MuseScoreFormat(compressed), createScore());
			checkFirstPart(score, NOTES);
			checkBass(score);
			checkTexts(score);
			assertEquals(27, score.parts.get(0).program);
			assertEquals(96, score.parts.get(0).measures.get(0).tempo);
			assertEquals("|:|[1:2|[2|", repeats(score.parts.get(0)));
			assertEquals("|:|[1:2|[2|", repeats(score.parts.get(1)));
		}
	}

	@Test
	public void copyWithHumdrum() throws Exception {
		Score score = copy(new KernFormat(), createScore());
		checkFirstPart(score, NOTES);
		checkBass(score);
		checkTexts(score);
		assertEquals(96, score.parts.get(0).measures.get(0).tempo);
		// no alternate endings in this format
		assertEquals("|:|:2||", repeats(score.parts.get(0)));
	}

	@Test
	public void copyWithPlaineAndEasie() throws Exception {
		Score score = copy(new PaeFormat(), createScore());
		String[] notes = NOTES.clone();
		notes[0] = "F#4/4. G4/8 [C#5 A4]/4";	// highest note is first
		checkFirstPart(score, notes);
		checkTexts(score);
		assertEquals("|:|:2||", repeats(score.parts.get(0)));
	}

	@Test
	public void copyWithJianpu() throws Exception {
		Score score = copy(new JianpuFormat(), createScore());
		// sharps and flats depend on the degree
		checkFirstPart(score, NOTES);
		assertEquals("Ab2/1", describe(score, 2, 4));
		checkTexts(score);
		assertEquals(96, score.parts.get(0).measures.get(0).tempo);
		assertEquals("|:|[1:2|[2|", repeats(score.parts.get(0)));
	}

	@Test
	public void severalVoices() throws Exception {
		for (NotationFormat format : new NotationFormat[] {new AbcFormat(), new MeiFormat(), new MuseScoreFormat(false), new KernFormat()}) {
			Score source = createScore();
			List<Event> second = source.parts.get(0).measures.get(0).voice(1);
			second.add(event("D4", 2, 0));
			second.add(event("E4", 4, 0));
			Score score = copy(format, source);
			String name = format.getFileFormat().getName();
			assertEquals(NOTES[0], describe(score, 1, 1), name);
			assertEquals("D4/2 E4/4", describe(score.parts.get(0).measures.get(0).voices.get(1)), name);
			assertEquals(NOTES[1], describe(score, 1, 2), name);
			assertEquals("D2/2.", describe(score, 2, 1), name);
			assertEquals(1, score.parts.get(0).measures.get(1).voices.size(), name);
		}
	}

	@Test
	public void graceNotesChordNamesAndLyrics() throws Exception {
		for (NotationFormat format : new NotationFormat[] {new AbcFormat(), new MeiFormat(), new MuseScoreFormat(true)}) {
			Score source = createScore();
			List<Event> events = source.parts.get(0).measures.get(0).voices.get(0);
			events.get(0).chord = "F#m7";
			events.get(0).lyric = "Hel";
			events.get(0).lyricContinues = true;
			events.get(1).lyric = "lo";
			Event grace = event("E4", 8, 0);
			grace.grace = true;
			events.add(0, grace);
			events = copy(format, source).parts.get(0).measures.get(0).voices.get(0);
			String name = format.getFileFormat().getName();
			assertEquals("E4/grace " + NOTES[0], describe(events), name);
			assertEquals("F#m7", events.get(1).chord, name);
			assertEquals("Hel", events.get(1).lyric, name);
			assertTrue(events.get(1).lyricContinues, name);
			assertEquals("lo", events.get(2).lyric, name);
			assertFalse(events.get(2).lyricContinues, name);
		}
	}

	// ---- files of other applications

	@Test
	public void readAbc() throws Exception {
		Score score = read(new AbcFormat(), "X:1\nT:The Test % comment\nC:Trad.\nM:6/8\nL:1/8\nQ:3/8=120\nK:Edor\nD|\"Em\"E2B BAB|d>B A (3ABc d2:|\n[1 [EGB]3- [EGB]3:|[2 z6|]\n\nX:2\nT:Other\nK:C\nCCCC|\n");
		assertEquals("The Test", score.title);
		Part part = score.parts.get(0);
		assertEquals(2, part.measures.get(0).key);
		assertEquals(180, part.measures.get(0).tempo);
		assertTrue(part.measures.get(0).pickup);
		assertEquals("D4/8", describe(score, 1, 1));
		assertEquals("E4/4 B4/8 B4/8 A4/8 B4/8", describe(score, 1, 2));
		assertEquals("Em", part.measures.get(1).voices.get(0).get(0).chord);
		assertEquals("D5/8. B4/16 A4/8 A4/8*3 B4/8*3 C#5/8*3 D5/4", describe(score, 1, 3));
		assertEquals("[E4 G4 B4]/4.~ [E4 G4 B4]/4.", describe(score, 1, 4));
		assertEquals(5, part.measures.size());
	}

	@Test
	public void readAbcAccidentalsAndVoices() throws Exception {
		Score score = read(new AbcFormat(), "X:1\nM:C|\nL:1/4\nV:1 name=\"High\"\nV:2 clef=bass\nK:F\n[V:1] ^F F =B, b'|F B c/2c/2 c/|\n[V:2] F,,4|Z|\n");
		assertEquals("High", score.parts.get(0).name);
		assertEquals("F#4/4 F#4/4 B3/4 Bb6/4", describe(score, 1, 1));
		assertEquals("F4/4 Bb4/4 C5/8 C5/8 C5/8", describe(score, 1, 2));
		assertEquals("F2/1", describe(score, 2, 1));
		assertEquals("r/1", describe(score, 2, 2));
		assertEquals("F4", score.parts.get(1).measures.get(0).clef);
	}

	@Test
	public void readHumdrum() throws Exception {
		String text = "!!!OTL: Piece\n**kern\t**text\t**kern\n*clefF4\t*\t*clefG2\n*k[b-]\t*\t*k[b-]\n*M4/4\t*\t*M4/4\n=1-\t=1-\t=1-\n1FF\tla\t4a\n.\t.\t8.b-L\n.\t.\t16ccJ\n*\t*\t*^\n.\t.\t2f#\t4d\n.\t.\t.\t4r\n*\t*\t*v\t*v\n=2\t=2\t=2\n2C [2E\t.\t6cc\n.\t.\t6dd\n.\t.\t6ee\n2E]\t.\t2f\n==\t==\t==\n*-\t*-\t*-\n";
		assertTrue(new KernFormat().isDetected(bytes(text)));
		Score score = read(new KernFormat(), text);
		assertEquals("Piece", score.title);
		assertEquals("A4/4 Bb4/8. C5/16 F#4/2", describe(score, 1, 1));
		assertEquals("r/2 D4/4 r/4", describe(score.parts.get(0).measures.get(0).voices.get(1)));
		assertEquals("C5/4*3 D5/4*3 E5/4*3 F4/2", describe(score, 1, 2));
		assertEquals("F2/1", describe(score, 2, 1));
		assertEquals("[C3 E3]/2~ E3/2", describe(score, 2, 2));
		assertEquals(-1, score.parts.get(1).measures.get(0).key);
	}

	@Test
	public void readMei() throws Exception {
		Score score = read(new MeiFormat(), "<?xml version=\"1.0\"?><mei xmlns=\"http://www.music-encoding.org/ns/mei\"><meiHead><fileDesc><titleStmt><title>M</title><respStmt><persName role=\"composer\">Me</persName></respStmt></titleStmt></fileDesc></meiHead><music><body><mdiv><score>"
			+ "<scoreDef><keySig sig=\"1f\"/><meterSig count=\"2\" unit=\"4\"/><staffGrp><staffDef n=\"1\" lines=\"5\"><label>Vl</label><clef shape=\"G\" line=\"2\"/></staffDef></staffGrp></scoreDef>"
			+ "<section><measure n=\"1\" right=\"rptend\"><staff n=\"1\"><layer n=\"1\"><beam><note xml:id=\"a\" dur=\"8\" pname=\"b\" oct=\"4\" accid.ges=\"f\"/><note dur=\"8\" pname=\"b\" oct=\"4\"><accid accid=\"n\"/></note></beam><chord xml:id=\"c\" dur=\"4\"><note xml:id=\"n1\" pname=\"c\" oct=\"5\"/><note pname=\"e\" oct=\"5\"/></chord></layer></staff><tie startid=\"#n1\" endid=\"#n2\"/><harm startid=\"#c\">C\u266f7</harm></measure>"
			+ "<measure n=\"2\"><staff n=\"1\"><layer n=\"1\"><note xml:id=\"n2\" dur=\"4\" pname=\"c\" oct=\"5\"/><tuplet num=\"3\" numbase=\"2\"><note dur=\"8\" pname=\"c\" oct=\"5\"/><rest dur=\"8\"/><note dur=\"8\" pname=\"d\" oct=\"5\"/></tuplet></layer></staff></measure><measure n=\"3\"><staff n=\"1\"><layer n=\"1\"><mRest/></layer></staff></measure></section></score></mdiv></body></music></mei>");
		assertEquals("Me", score.composer);
		assertEquals("Vl", score.parts.get(0).name);
		assertEquals(-1, score.parts.get(0).measures.get(0).key);
		assertEquals("Bb4/8 B4/8 [C5 E5]/4~", describe(score, 1, 1));
		assertEquals("C#7", score.parts.get(0).measures.get(0).voices.get(0).get(2).chord);
		assertEquals("C5/4 C5/8*3 r/8*3 D5/8*3", describe(score, 1, 2));
		assertEquals("r/2", describe(score, 1, 3));
		assertEquals("|:2||", repeats(score.parts.get(0)));
	}

	@Test
	public void readMuseScore2() throws Exception {
		Score score = read(new MuseScoreFormat(false), "<museScore version=\"2.06\"><Score><metaTag name=\"workTitle\">Old</metaTag><Part><Staff id=\"1\"/><trackName>Guitar</trackName><Instrument><Channel><program value=\"24\"/></Channel></Instrument></Part><Staff id=\"1\">"
			+ "<Measure number=\"1\"><KeySig><accidental>1</accidental></KeySig><TimeSig><sigN>2</sigN><sigD>4</sigD></TimeSig><Tuplet id=\"1\"><normalNotes>2</normalNotes><actualNotes>3</actualNotes></Tuplet>"
			+ "<Chord><Tuplet>1</Tuplet><durationType>eighth</durationType><Note><pitch>66</pitch><tpc>20</tpc></Note></Chord><Chord><Tuplet>1</Tuplet><durationType>eighth</durationType><Note><pitch>70</pitch><tpc>12</tpc></Note></Chord><Rest><Tuplet>1</Tuplet><durationType>eighth</durationType></Rest>"
			+ "<Chord><dots>1</dots><durationType>eighth</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord><Chord><durationType>16th</durationType><Note><pitch>71</pitch><tpc>19</tpc></Note></Chord></Measure>"
			+ "<Measure number=\"2\"><Rest><durationType>measure</durationType><duration z=\"2\" n=\"4\"/></Rest></Measure></Staff></Score></museScore>");
		assertEquals("Old", score.title);
		assertEquals(24, score.parts.get(0).program);
		assertEquals(1, score.parts.get(0).measures.get(0).key);
		assertEquals("F#4/8*3 Bb4/8*3 r/8*3 C4/8. B4/16", describe(score, 1, 1));
		assertEquals("r/2", describe(score, 1, 2));
	}

	@Test
	public void readPlaineAndEasie() throws Exception {
		String text = "@clef:G-2\n@keysig:xFC\n@timesig:3/4\n@data:'4.F8G4A/''C'B4(8AGF)/4A''nC,A/=2/2.D//";
		assertTrue(new PaeFormat().isDetected(bytes(text)));
		Score score = read(new PaeFormat(), text);
		assertEquals("F#4/4. G4/8 A4/4", describe(score, 1, 1));
		assertEquals("C#5/4 B4/4 A4/8*3 G4/8*3 F#4/8*3", describe(score, 1, 2));
		assertEquals("A4/4 C5/4 A3/4", describe(score, 1, 3));
		assertEquals("r/2.", describe(score, 1, 4));
		assertEquals("r/2.", describe(score, 1, 5));
		assertEquals("D3/2.", describe(score, 1, 6));
		assertEquals("D4/2", describe(read(new PaeFormat(), "{\"clef\":\"G-2\", \"timesig\":\"2/4\", \"data\":\"'2D/\"}"), 1, 1));
	}

	@Test
	public void readJianpu() throws Exception {
		String text = "% jianpu-ly.py\ntitle=Song\n1=G\n4/4,8\n4=100\nq5\n1 q2 q3 4. q5 | 6 - 1' -\n3[ q1 q2 q3 ] #4 0 7, |\nL: la la la\n";
		assertTrue(new JianpuFormat().isDetected(bytes(text)));
		Score score = read(new JianpuFormat(), text);
		assertEquals("Song", score.title);
		assertTrue(score.parts.get(0).measures.get(0).pickup);
		assertEquals(1, score.parts.get(0).measures.get(0).key);
		assertEquals("D5/8", describe(score, 1, 1));
		assertEquals("G4/4 A4/8 B4/8 C5/4. D5/8", describe(score, 1, 2));
		assertEquals("E5/2 G5/2", describe(score, 1, 3));
		assertEquals("G4/8*3 A4/8*3 B4/8*3 C#5/4 r/4 F#4/4", describe(score, 1, 4));
	}

	@Test
	public void readLilypond() throws Exception {
		Score score = read(new LilypondFormat(), "\\version \"2.24.0\"\n\\header { title = \"Lily\" composer = \"Me\" }\n% comment {\n"
			+ "melody = \\relative c' { \\key d \\major \\time 3/4 \\tempo 4 = 90 \\partial 4 a4 | \\repeat volta 2 { d8( e) fis4-. <a cis>8. g16 } \\alternative { { a2. } { \\tuplet 3/2 { b8 c b } bes2~ } } bes2. \\bar \"|.\" }\n"
			+ "bass = { \\clef \"bass\" \\key d \\major r4 | d,2. | R2. | <<{ d2. } \\\\ { a,2. }>> | r2. }\n"
			+ "\\score { << \\new Staff \\with { instrumentName = \"Flute\" } \\melody \\new Staff = \"b\" { \\bass } \\new TabStaff { \\melody } >> \\layout { indent = #0 } \\midi { } }\n");
		assertEquals("Lily", score.title);
		assertEquals("Me", score.composer);
		assertEquals(2, score.parts.size());
		assertEquals("Flute", score.parts.get(0).name);
		Measure first = score.parts.get(0).measures.get(0);
		assertTrue(first.pickup);
		assertEquals(2, first.key);
		assertEquals(90, first.tempo);
		assertEquals("A3/4", describe(score, 1, 1));
		assertEquals("D4/8 E4/8 F#4/4 [A4 C#5]/8. G4/16", describe(score, 1, 2));
		assertEquals("A4/2.", describe(score, 1, 3));
		assertEquals("B4/8*3 C5/8*3 B4/8*3 Bb4/2~", describe(score, 1, 4));
		assertEquals("Bb4/2.", describe(score, 1, 5));
		assertEquals("||:|[1:2|[2|", repeats(score.parts.get(0)));
		assertEquals("D2/2.", describe(score, 2, 2));
		assertEquals("D3/2.", describe(score, 2, 4));
		assertEquals("A2/2.", describe(score.parts.get(1).measures.get(3).voices.get(1)));
		assertEquals("F4", score.parts.get(1).measures.get(0).clef);
	}

	@Test
	public void readLilypondTransposed() throws Exception {
		Score score = read(new LilypondFormat(), "\\language \"english\"\n\\transpose c d { \\key c \\major c'4 ef' fs'2 | s1*1/2 g'2 }");
		assertEquals(2, score.parts.get(0).measures.get(0).key);
		assertEquals("D4/4 F4/4 G#4/2", describe(score, 1, 1));
		assertEquals("r/2 A4/2", describe(score, 1, 2));
	}

	@Test
	public void readLilypondWithFunctionsAndOneScoreForEachTrack() throws Exception {
		String function = " = #(define-music-function (parser location inTab) (boolean?)\n#{\n \\clef #(if inTab \"tab\" \"bass_8\")\n";
		Score score = read(new LilypondFormat(), "\\layout { \\context { \\Score \\override MetronomeMark #'padding = #'5 } \\context { \\Staff } }\n"
			+ "MusicA" + function + "<e'\\1>1 \n#})\nMusicB" + function + "<g,~\\6>2 g, \n#})\n"
			+ "\\score { \\new Staff << \\context Voice = \"a\" { \\MusicA ##f } >> \\header { title = \"T\" instrument = \"One\" } }\n\\score { \\new Staff { \\MusicB ##f } \\header { title = \"T\" instrument = \"Two\" } }");
		assertEquals("T", score.title);
		assertEquals("One", score.parts.get(0).name);
		assertEquals("Two", score.parts.get(1).name);
		assertEquals("E4/1", describe(score, 1, 1));
		assertEquals("G2/2~ G2/2", describe(score, 2, 1));
		assertEquals("F4", score.parts.get(1).measures.get(0).clef);
		assertEquals(-1, score.parts.get(1).measures.get(0).clefOctave);
	}

	@Test
	public void readMuseScoreWithLinkedTablature() throws Exception {
		String chord = "<Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord>";
		String measures = "<Measure><voice>" + chord + "</voice></Measure><Measure><voice><Spanner type=\"Volta\"><Volta><endings>1, 2</endings></Volta><next><location><measures>1</measures><fractions>1/1</fractions></location></next></Spanner>" + chord + "</voice></Measure><Measure><voice>" + chord + "</voice></Measure>";
		Score score = read(new MuseScoreFormat(false), "<museScore version=\"4.60\"><Score><Part id=\"1\"><Staff><StaffType group=\"pitched\"/></Staff><Staff><StaffType group=\"tablature\"/></Staff><trackName>A</trackName></Part><Part id=\"2\"><Staff><StaffType group=\"tablature\"/></Staff><trackName>B</trackName></Part>"
			+ "<Staff id=\"1\">" + measures + "</Staff><Staff id=\"2\">" + measures + "</Staff><Staff id=\"3\">" + measures + "</Staff></Score></museScore>");
		assertEquals(2, score.parts.size());
		assertEquals("B", score.parts.get(1).name);
		assertEquals("|[1, 2|[1, 2", repeats(score.parts.get(0)).substring(1).replace("1,2", "1, 2"));
	}

	@Test
	public void invalidLilypondIsRefused() {
		assertThrows(Exception.class, () -> read(new LilypondFormat(), "\\version \"2.24.0\""));
		assertThrows(Exception.class, () -> read(new LilypondFormat(), "a = { \\a c4 }\n{ \\a }"));
	}

	// ---- songs

	@Test
	public void everyFormatMakesTheSameSong() throws Exception {
		TGSong song = ScoreConverter.toSong(createScore(), new TGFactory());
		String expected = pitches(song);
		assertEquals("[66][67][69, 73]|[72][72][71][70][70][56][76]|[76][]|[87]|", expected);
		for (NotationFormat format : NotationFormats.FORMATS) {
			if (format.canWrite()) {
				TGSong copy = ScoreConverter.toSong(format.read(format.write(ScoreConverter.toScore(song))), new TGFactory());
				assertEquals(expected, pitches(copy), format.getFileFormat().getName());
				assertEquals(song.getName(), copy.getName(), format.getFileFormat().getName());
			}
		}
	}

	private static String pitches(TGSong song) {
		StringBuilder text = new StringBuilder();
		for (int m = 0; m < song.getTrack(0).countMeasures(); m++) {
			TGMeasure measure = song.getTrack(0).getMeasure(m);
			for (TGBeat beat : measure.getBeats()) {
				TGVoice voice = beat.getVoice(0);
				if (!voice.isEmpty()) {
					java.util.TreeSet<Integer> values = new java.util.TreeSet<Integer>();
					for (TGNote note : voice.getNotes()) {
						values.add(note.getValue() + song.getTrack(0).getString(note.getString()).getValue());
					}
					text.append(values);
				}
			}
			text.append("|");
		}
		return text.toString();
	}

	@Test
	public void tupletsAreMarkedInMusicXml() throws Exception {
		java.io.ByteArrayOutputStream stream = new java.io.ByteArrayOutputStream();
		new app.tuxguitar.io.musicxml.MusicXMLWriter(stream).writeSong(ScoreConverter.toSong(createScore(), new TGFactory()));
		String xml = stream.toString("UTF-8");
		// one triplet, in the score and in the tablature
		assertEquals(3, xml.split("<tuplet type=\"start\"/>").length);
		assertEquals(3, xml.split("<tuplet type=\"stop\"/>").length);
	}

	@Test
	public void detector() {
		NotationFormats.Detector detector = new NotationFormats.Detector();
		TGFileFormat format = detector.getFileFormat(new ByteArrayInputStream(bytes("1=C\n4/4\n1 2 3 4\n")));
		assertNotNull(format);
		assertEquals("Jianpu", format.getName());
		assertNull(detector.getFileFormat(new ByteArrayInputStream(bytes("e|--0--1--|\nB|--1--1--|\n"))));
		assertNull(detector.getFileFormat(new ByteArrayInputStream(bytes("X:1\nK:C\nCDEF|\n"))));
		assertNull(detector.getFileFormat(new ByteArrayInputStream(new byte[] {0, 1, 2, 3})));
	}
}
