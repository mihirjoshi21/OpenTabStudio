package app.opentabstudio.web;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.commons.compress.utils.IOUtils;

import app.tuxguitar.graphics.control.TGFactoryImpl;
import app.tuxguitar.io.ascii.ASCIISongReader;
import app.tuxguitar.io.ascii.ASCIISongWriter;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.gpx.v7.GPXOutputStream;
import app.tuxguitar.io.gtp.GP1InputStream;
import app.tuxguitar.io.gtp.GP2InputStream;
import app.tuxguitar.io.gtp.GP3InputStream;
import app.tuxguitar.io.gtp.GP3OutputStream;
import app.tuxguitar.io.gtp.GP4InputStream;
import app.tuxguitar.io.gtp.GP4OutputStream;
import app.tuxguitar.io.gtp.GP5InputStream;
import app.tuxguitar.io.gtp.GP5OutputStream;
import app.tuxguitar.io.gtp.GTPSettings;
import app.tuxguitar.io.lilypond.LilypondSongWriter;
import app.tuxguitar.io.midi.MidiSongReader;
import app.tuxguitar.io.midi.MidiSongWriter;
import app.tuxguitar.io.musicxml.MusicXMLSongReader;
import app.tuxguitar.io.musicxml.MusicXMLSongWriter;
import app.tuxguitar.io.ptb.PTInputStream;
import app.tuxguitar.io.tg.TGSongReaderImpl;
import app.tuxguitar.io.tg.TGSongWriterImpl;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.helpers.tuning.TuningGroup;
import app.tuxguitar.song.helpers.tuning.TuningManager;
import app.tuxguitar.song.helpers.tuning.TuningPreset;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.util.TGContext;

/** reads and writes files with the code of the application. Also runs in a usual Java machine, to compare results */
public class SongFile {

	private static GTPSettings createSettings() {
		GTPSettings settings = new GTPSettings();
		// Guitar Pro 1 to 5 did not write texts in Unicode
		settings.setCharset("ISO-8859-1");
		return settings;
	}

	/** MIDI files have no tuning: the reader chooses one of these ones */
	private static TGContext createContext() {
		TGContext context = new TGContext();
		int[][] tunings = { { 64, 59, 55, 50, 45, 40 }, { 64, 59, 55, 50, 45, 38 }, { 64, 59, 55, 50, 45, 40, 35 }, { 43, 38, 33, 28 }, { 43, 38, 33, 28, 23 } };
		TuningGroup group = TuningManager.getInstance(context).getTgTuningsGroup();
		if (group.getTunings().isEmpty() && group.getGroups().isEmpty()) {
			for (int i = 0; i < tunings.length; i ++) {
				TuningPreset preset = new TuningPreset(group, "", tunings[i]);
				preset.setPriority(i + 1);
				group.addTuningPreset(preset);
			}
		}
		return context;
	}

	private static boolean startsWith(byte[] data, int offset, String text) {
		for (int i = 0; i < text.length(); i ++) {
			if (offset + i >= data.length || data[offset + i] != text.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	private static TGSongReader[] findReaders(byte[] data) {
		GTPSettings settings = createSettings();
		if (startsWith(data, 0, "PK")) {
			return new TGSongReader[] { new app.tuxguitar.io.gpx.v7.GPXInputStream(), new TGSongReaderImpl(), new MusicXMLSongReader() };
		}
		if (startsWith(data, 0, "BCF")) {
			return new TGSongReader[] { new app.tuxguitar.io.gpx.v6.GPXInputStream() };
		}
		if (startsWith(data, 0, "MThd")) {
			return new TGSongReader[] { new MidiSongReader(createContext()) };
		}
		if (startsWith(data, 0, "ptab")) {
			return new TGSongReader[] { new PTInputStream() };
		}
		if (startsWith(data, 1, "FICHIER") || startsWith(data, 1, "Guitar")) {
			return new TGSongReader[] { new GP5InputStream(settings), new GP4InputStream(settings), new GP3InputStream(settings),
				new GP2InputStream(settings), new GP1InputStream(settings) };
		}
		if (isXml(data)) {
			return new TGSongReader[] { new MusicXMLSongReader() };
		}
		if (isText(data)) {
			return new TGSongReader[] { new ASCIISongReader() };
		}
		// name of the format is written in a different way in each version
		return new TGSongReader[] { new app.tuxguitar.io.tg.v15.TGSongReaderImpl(), new app.tuxguitar.io.tg.v13.TGSongReaderImpl(),
			new app.tuxguitar.io.tg.v12.TGSongReaderImpl(), new app.tuxguitar.io.tg.v11.TGSongReaderImpl(),
			new app.tuxguitar.io.tg.v10.TGSongReaderImpl(), new app.tuxguitar.io.tg.v09.TGSongReaderImpl(),
			new app.tuxguitar.io.tg.v08.TGSongReaderImpl(), new app.tuxguitar.io.tg.v07.TGSongReaderImpl(),
			new app.tuxguitar.io.tef3.TESongReader(), new app.tuxguitar.io.tef2.TESongReader(),
			new GP5InputStream(settings), new GP4InputStream(settings), new GP3InputStream(settings), new GP2InputStream(settings), new GP1InputStream(settings) };
	}

	/** also in 16 bits */
	private static boolean isXml(byte[] data) {
		int i = 0;
		while (i < data.length && i < 100 && (data[i] <= ' ' && data[i] != 1)) {	// also skips the byte order mark
			i ++;
		}
		return (i < data.length && data[i] == '<');
	}

	private static boolean isText(byte[] data) {
		for (int i = 0; i < data.length && i < 4000; i ++) {
			if (data[i] >= 0 && data[i] < ' ' && data[i] != '\n' && data[i] != '\r' && data[i] != '\t' && data[i] != '\f') {
				return false;
			}
		}
		return data.length > 0;
	}

	public static TGSong read(byte[] data) throws TGFileFormatException {
		TGFileFormatException error = null;
		for (TGSongReader reader : findReaders(data)) {
			try {
				TGSongReaderHandle handle = new TGSongReaderHandle();
				handle.setFactory(new TGFactoryImpl());
				handle.setContext(new TGSongStreamContext());
				handle.setInputStream(new ByteArrayInputStream(reader instanceof MusicXMLSongReader ? uncompress(data) : data));
				reader.read(handle);
				if (handle.getSong() != null && handle.getSong().countTracks() > 0 && handle.getSong().countMeasureHeaders() > 0) {
					// some readers only set approximate positions
					TGSongManager manager = new TGSongManager(handle.getFactory());
					manager.updatePreciseStart(handle.getSong());
					return handle.getSong();
				}
			} catch (TGFileFormatException e) {
				error = (error == null ? e : error);
			} catch (IOException e) {
				error = (error == null ? new TGFileFormatException(e) : error);
			}
		}
		throw (error != null ? error : new TGFileFormatException("There is no song in this file"));
	}

	/** compressed MusicXML files: there is only one score, the file in META-INF gives its name */
	private static byte[] uncompress(byte[] data) throws IOException {
		if (!startsWith(data, 0, "PK")) {
			return data;
		}
		ZipArchiveInputStream stream = new ZipArchiveInputStream(new ByteArrayInputStream(data));
		for (ArchiveEntry entry = stream.getNextEntry(); entry != null; entry = stream.getNextEntry()) {
			String name = entry.getName();
			if (!name.startsWith("META-INF") && (name.endsWith(".xml") || name.endsWith(".musicxml"))) {
				return IOUtils.toByteArray(stream);
			}
		}
		throw new IOException("There is no song in this file");
	}

	/** @param format extension of the file */
	public static byte[] write(TGSong song, String format) throws TGFileFormatException {
		TGSongWriter writer;
		if (format.equals("tg")) {
			writer = new TGSongWriterImpl();
		} else if (format.equals("gp")) {
			writer = new GPXOutputStream();
		} else if (format.equals("gp5")) {
			writer = new GP5OutputStream(createSettings());
		} else if (format.equals("gp4")) {
			writer = new GP4OutputStream(createSettings());
		} else if (format.equals("gp3")) {
			writer = new GP3OutputStream(createSettings());
		} else if (format.equals("mid")) {
			writer = new MidiSongWriter();
		} else if (format.equals("tab")) {
			writer = new ASCIISongWriter();
		} else if (format.equals("ly")) {
			writer = new LilypondSongWriter();
		} else if (format.equals("musicxml")) {
			writer = new MusicXMLSongWriter();
		} else {
			throw new TGFileFormatException("Unknown format " + format);
		}
		TGFactory factory = new TGFactoryImpl();
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setFactory(factory);
		handle.setContext(new TGSongStreamContext());
		handle.setSong(song.clone(factory));	// some writers change the song
		handle.setOutputStream(stream);
		writer.write(handle);
		if (stream.size() == 0) {
			throw new TGFileFormatException("Nothing was written");
		}
		return stream.toByteArray();
	}

	/** number of elements, and a value which depends on position, string, fret and duration of all notes */
	public static String summary(TGSong song) {
		int notes = 0;
		int hash = 7;
		for (int i = 0; i < song.countTracks(); i ++) {
			TGTrack track = song.getTrack(i);
			hash = 31 * hash + track.stringCount();
			for (int j = 0; j < track.countMeasures(); j ++) {
				TGMeasure measure = track.getMeasure(j);
				for (int k = 0; k < measure.countBeats(); k ++) {
					TGBeat beat = measure.getBeat(k);
					hash = 31 * hash + (int) beat.getStart();
					for (int l = 0; l < beat.countVoices(); l ++) {
						TGVoice voice = beat.getVoice(l);
						hash = 31 * hash + (int) voice.getDuration().getTime();
						for (int m = 0; m < voice.countNotes(); m ++) {
							TGNote note = voice.getNote(m);
							hash = 31 * (31 * (31 * hash + note.getString()) + note.getValue()) + note.getVelocity();
							notes ++;
						}
					}
				}
			}
		}
		return "tracks " + song.countTracks() + " measures " + song.countMeasureHeaders() + " notes " + notes + " hash " + hash + " name " + song.getName();
	}
}
