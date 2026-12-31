package app.tuxguitar.io.notation;

import static app.tuxguitar.io.musicxml.MusicXMLDocument.child;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.children;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.integer;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.number;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.text;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import app.tuxguitar.io.musicxml.MusicXMLDocument;
import app.tuxguitar.io.musicxml.MusicXMLParser;
import app.tuxguitar.io.musicxml.MusicXMLWriter;
import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGSong;

/** Score from and to a song. MusicXML is used between them: it already knows how to choose strings, to split durations... */
public class ScoreConverter {

	private static final String[] TYPES = {"whole", "half", "quarter", "eighth", "16th", "32nd", "64th"};

	private ScoreConverter() {
		super();
	}

	// ---- score to song

	public static TGSong toSong(Score score, TGFactory factory) throws Exception {
		if (score.parts.isEmpty() || score.parts.stream().allMatch(part -> part.measures.isEmpty())) {
			throw new IOException("no music in this file");
		}
		score.completeTies();
		Document document = MusicXMLDocument.read(new ByteArrayInputStream(toMusicXML(score).getBytes(StandardCharsets.UTF_8)));
		return new MusicXMLParser(factory, document).parse();
	}

	public static String escape(String text) {
		return (text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", ""));
	}

	static String toMusicXML(Score score) {
		StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<score-partwise version=\"4.0\">");
		xml.append("<work><work-title>").append(escape(score.title)).append("</work-title></work>");
		xml.append("<identification>").append(score.composer.isEmpty() ? "" : "<creator type=\"composer\">" + escape(score.composer) + "</creator>").append("</identification>");
		xml.append("<part-list>");
		int number = 0;
		for (Part part : score.parts) {
			String id = "P" + (++number);
			xml.append("<score-part id=\"" + id + "\"><part-name>" + escape(part.name) + "</part-name><score-instrument id=\"" + id + "-I1\"><instrument-name/></score-instrument>");
			xml.append("<midi-instrument id=\"" + id + "-I1\"><midi-channel>" + (part.percussion ? 10 : 1) + "</midi-channel><midi-program>" + (part.program + 1) + "</midi-program></midi-instrument></score-part>");
		}
		xml.append("</part-list>");
		number = 0;
		for (Part part : score.parts) {
			xml.append("<part id=\"P" + (++number) + "\">");
			int previousEnding = 0;
			for (int m = 0; m < part.measures.size(); m++) {
				Measure measure = part.measures.get(m);
				xml.append("\n<measure number=\"" + (m + 1) + "\"" + (measure.pickup && m == 0 ? " implicit=\"yes\"" : "") + ">");
				appendAttributes(xml, measure, m == 0, part.percussion);
				boolean closed = (m > 0 && part.measures.get(m - 1).repeatEnd > 0);
				if (measure.repeatStart || (measure.ending != 0 && (measure.ending != previousEnding || closed))) {
					xml.append("<barline location=\"left\">" + (measure.ending != 0 ? "<ending number=\"" + getEndingNumbers(measure.ending) + "\" type=\"start\"/>" : "") + (measure.repeatStart ? "<repeat direction=\"forward\"/>" : "") + "</barline>");
				}
				previousEnding = measure.ending;
				appendNotes(xml, measure);
				int nextEnding = (m + 1 < part.measures.size() ? part.measures.get(m + 1).ending : 0);
				boolean endOfEnding = (measure.ending != 0 && (nextEnding != measure.ending || measure.repeatEnd > 0));
				if (measure.repeatEnd > 0 || endOfEnding) {
					xml.append("<barline location=\"right\">" + (endOfEnding ? "<ending number=\"" + getEndingNumbers(measure.ending) + "\" type=\"stop\"/>" : "") + (measure.repeatEnd > 0 ? "<repeat direction=\"backward\" times=\"" + measure.repeatEnd + "\"/>" : "") + "</barline>");
				}
				xml.append("</measure>");
			}
			xml.append("</part>");
		}
		return xml.append("</score-partwise>").toString();
	}

	/** for example 1,3 */
	public static String getEndingNumbers(int ending) {
		StringBuilder numbers = new StringBuilder();
		for (int i = 0; i < 8; i++) {
			if ((ending & (1 << i)) != 0) {
				numbers.append(numbers.length() == 0 ? "" : ",").append(i + 1);
			}
		}
		return numbers.toString();
	}

	/** @param numbers for example 1,3 or 1-3 */
	public static int getEnding(String numbers) {
		int ending = 0;
		for (String range : numbers.split("[^0-9\\-]+")) {
			String[] limits = range.split("-");
			int first = (int) number(limits.length > 0 ? limits[0] : "", 0);
			int last = (limits.length > 1 ? (int) number(limits[1], first) : first);
			for (int i = Math.max(first, 1); i <= last && i <= 8; i++) {
				ending |= (1 << (i - 1));
			}
		}
		return ending;
	}

	private static void appendAttributes(StringBuilder xml, Measure measure, boolean first, boolean percussion) {
		StringBuilder content = new StringBuilder(first ? "<divisions>" + Score.QUARTER + "</divisions>" : "");
		if (measure.key != null) {
			content.append("<key><fifths>" + measure.key + "</fifths><mode>" + (measure.minor ? "minor" : "major") + "</mode></key>");
		}
		if (measure.beats > 0) {
			content.append("<time><beats>" + measure.beats + "</beats><beat-type>" + measure.beatType + "</beat-type></time>");
		}
		if (percussion) {
			content.append(first ? "<clef><sign>percussion</sign></clef>" : "");
		} else if (measure.clef != null) {
			content.append("<clef><sign>" + measure.clef.charAt(0) + "</sign><line>" + measure.clef.charAt(1) + "</line>" + (measure.clefOctave != 0 ? "<clef-octave-change>" + measure.clefOctave + "</clef-octave-change>" : "") + "</clef>");
		}
		xml.append(content.length() > 0 ? "<attributes>" + content + "</attributes>" : "");
		if (measure.tempo > 0) {
			xml.append("<direction><direction-type><metronome><beat-unit>quarter</beat-unit><per-minute>" + measure.tempo + "</per-minute></metronome></direction-type></direction>");
		}
	}

	private static void appendNotes(StringBuilder xml, Measure measure) {
		long position = 0;
		for (int v = 0; v < measure.voices.size(); v++) {
			List<Event> voice = measure.voices.get(v);
			if (voice.isEmpty()) {
				continue;
			}
			if (position > 0) {
				xml.append("<backup><duration>" + position + "</duration></backup>");
				position = 0;
			}
			for (Event event : voice) {
				if (event.chord != null && event.chord.matches("(?s)[A-G].*")) {
					boolean altered = event.chord.matches("(?s).[#b].*");
					xml.append("<harmony><root><root-step>" + event.chord.charAt(0) + "</root-step>" + (altered ? "<root-alter>" + (event.chord.charAt(1) == '#' ? 1 : -1) + "</root-alter>" : "") + "</root>");
					xml.append("<kind text=\"" + escape(event.chord.substring(altered ? 2 : 1)) + "\">other</kind></harmony>");
				}
				String end = (event.grace ? "" : "<duration>" + event.getDuration() + "</duration>");
				String type = "<voice>" + (v + 1) + "</voice><type>" + TYPES[Integer.numberOfTrailingZeros(event.type)] + "</type>" + "<dot/><dot/>".substring(0, 6 * Math.min(2, event.dots))
						+ (event.actual != event.normal ? "<time-modification><actual-notes>" + event.actual + "</actual-notes><normal-notes>" + event.normal + "</normal-notes></time-modification>" : "");
				if (event.isRest()) {
					xml.append("<note><rest/>" + end + type + "</note>");
				}
				boolean first = true;
				for (Pitch pitch : event.pitches) {
					xml.append("<note>" + (event.grace ? "<grace/>" : "") + (first ? "" : "<chord/>") + "<pitch><step>" + pitch.step + "</step>" + (pitch.alter != 0 ? "<alter>" + pitch.alter + "</alter>" : "") + "<octave>" + pitch.octave + "</octave></pitch>" + end);
					xml.append((pitch.tieStop ? "<tie type=\"stop\"/>" : "") + (pitch.tieStart ? "<tie type=\"start\"/>" : "") + type);
					if (first && event.lyric != null) {
						xml.append("<lyric><syllabic>" + (event.lyricContinues ? "begin" : "single") + "</syllabic><text>" + escape(event.lyric) + "</text></lyric>");
					}
					xml.append("</note>");
					first = false;
				}
				position += event.getDuration();
			}
		}
	}

	// ---- song to score

	public static Score toScore(TGSong song) throws Exception {
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		new MusicXMLWriter(stream).writeSong(song);
		return toScore(MusicXMLDocument.read(new ByteArrayInputStream(stream.toByteArray())), song);
	}

	private static Score toScore(Document document, TGSong song) {
		Element root = document.getDocumentElement();
		Score score = new Score();
		score.title = String.valueOf(song.getName() == null ? "" : song.getName());
		score.composer = String.valueOf(song.getAuthor() == null ? "" : song.getAuthor());
		List<Element> descriptions = children(child(root, "part-list"), "score-part");
		List<Element> parts = children(root, "part");
		for (int p = 0; p < parts.size(); p++) {
			Part part = new Part(song.getTrack(p).getName());
			part.percussion = song.getTrack(p).isPercussion();
			part.program = Math.max(0, integer(descriptions.get(p), 26, "midi-instrument", "midi-program") - 1);
			score.parts.add(part);
			double divisions = MusicXMLParser.getInitialDivisions(root);
			int m = 0;
			for (Element element : children(parts.get(p), "measure")) {
				Measure measure = part.addMeasure();
				measure.repeatStart = song.getMeasureHeader(m).isRepeatOpen();
				measure.repeatEnd = (song.getMeasureHeader(m).getRepeatClose() > 0 ? song.getMeasureHeader(m).getRepeatClose() + 1 : 0);
				measure.ending = song.getMeasureHeader(m).getRepeatAlternative();
				double tempo = song.getMeasureHeader(m).getTempo().getQuarterValue();
				measure.tempo = (m == 0 || tempo != song.getMeasureHeader(m - 1).getTempo().getQuarterValue() ? tempo : 0);
				readMeasure(element, measure, divisions);
				m++;
			}
		}
		return score;
	}

	private static void readMeasure(Element element, Measure measure, double divisions) {
		Map<Integer, List<Event>> voices = new TreeMap<Integer, List<Event>>();
		Event last = null;
		String chord = null;
		for (Element item : children(element, null)) {
			String name = item.getNodeName();
			if (name.equals("attributes")) {
				if (child(item, "key") != null) {
					measure.key = integer(item, 0, "key", "fifths");
				}
				if (child(item, "time") != null) {
					measure.beats = integer(item, 4, "time", "beats");
					measure.beatType = integer(item, 4, "time", "beat-type");
				}
				Element clef = child(item, "clef");
				if (clef != null && text(clef, "sign").matches("[GFC]")) {
					measure.clef = text(clef, "sign") + integer(clef, 2, "line");
					measure.clefOctave = integer(clef, 0, "clef-octave-change");
				}
			} else if (name.equals("harmony")) {
				chord = getChordName(item);
			} else if (name.equals("note") && integer(item, 1, "staff") == 1) {
				if (child(item, "chord") == null || last == null) {
					last = new Event();
					last.grace = (child(item, "grace") != null);
					last.type = Math.max(1, MusicXMLParser.getTypeValue(text(item, "type")));
					last.dots = children(item, "dot").size();
					last.actual = integer(item, 1, "time-modification", "actual-notes");
					last.normal = integer(item, 1, "time-modification", "normal-notes");
					if (!last.grace) {
						last.chord = chord;
						chord = null;
					}
					Element lyric = child(item, "lyric");
					if (lyric != null && text(lyric, "text") != null) {
						last.lyric = text(lyric, "text");
						last.lyricContinues = ("begin".equals(text(lyric, "syllabic")) || "middle".equals(text(lyric, "syllabic")));
					}
					voices.computeIfAbsent(integer(item, 1, "voice"), key -> new java.util.ArrayList<Event>()).add(last);
				}
				Element pitch = child(item, "pitch");
				if (pitch != null) {
					Pitch added = new Pitch(text(pitch, "step").charAt(0), integer(pitch, 0, "alter"), integer(pitch, 4, "octave"));
					for (Element tie : children(item, "tie")) {
						added.tieStart |= tie.getAttribute("type").equals("start");
						added.tieStop |= tie.getAttribute("type").equals("stop");
					}
					last.pitches.add(added);
				}
			}
		}
		measure.voices.addAll(voices.values());
	}

	private static String getChordName(Element harmony) {
		Element kind = child(harmony, "kind");
		String text = (kind == null ? "" : kind.getAttribute("text"));
		String root = text(harmony, "root", "root-step");
		int alter = integer(harmony, 0, "root", "root-alter");
		return (root == null ? "" : root + (alter > 0 ? "#" : alter < 0 ? "b" : "")) + text;
	}
}
