package app.tuxguitar.io.gpx.v7;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.song.models.TGSong;

/** Guitar Pro 7 and 8 files: a zip archive, music is described in an xml document */
public class GPXOutputStream implements TGSongWriter {

	private static final int STANDARD_NOTATION = 1;
	private static final int TABLATURE = 2;

	public TGFileFormat getFileFormat() {
		return GPXInputStream.FILE_FORMAT;
	}

	public void write(TGSongWriterHandle handle) throws TGFileFormatException {
		try {
			TGSong song = handle.getSong();
			ZipOutputStream zip = new ZipOutputStream(handle.getOutputStream());
			write(zip, GPXFileSystem.RESOURCE_VERSION, "7.0".getBytes(StandardCharsets.US_ASCII));
			write(zip, "Content/", new byte[0]);
			write(zip, "Content/BinaryStylesheet", new byte[4]);	// number of entries: default style
			write(zip, "Content/PartConfiguration", getPartConfiguration(song));
			write(zip, "Content/LayoutConfiguration", getLayoutConfiguration(song));
			write(zip, GPXFileSystem.RESOURCE_SCORE, new GPXDocumentWriter(handle.getFactory(), song).write().getBytes(StandardCharsets.UTF_8));
			if (song.getAudioTrack() != null) {
				write(zip, GPXDocumentWriter.getAudioPath(song.getAudioTrack()), song.getAudioTrack().getData());
			}
			zip.finish();
			zip.flush();
		} catch (Throwable throwable) {
			throw new TGFileFormatException(throwable);
		}
	}

	private static void write(ZipOutputStream zip, String name, byte[] content) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		if (content.length > 0) {	// the web version can't write an empty content
			zip.write(content);
		}
		zip.closeEntry();
	}

	/** displayed staves: one view with all tracks, then one view for each track */
	private static byte[] getPartConfiguration(TGSong song) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(song.countTracks() + 1);
		for (int view = 0; view <= song.countTracks(); view++) {
			int first = (view == 0 ? 0 : view - 1);
			int last = (view == 0 ? song.countTracks() - 1 : view - 1);
			out.writeByte(0);	// do not merge rests
			out.writeInt(last - first + 1);
			for (int track = first; track <= last; track++) {
				out.writeByte(song.getTrack(track).isPercussion() ? STANDARD_NOTATION : (STANDARD_NOTATION | TABLATURE));
			}
		}
		out.writeInt(0);	// current view
		return bytes.toByteArray();
	}

	private static byte[] getLayoutConfiguration(TGSong song) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(4);	// zoom: 100%
		out.writeByte(0);	// vertical pages
		out.writeByte(0);	// cursor is in one voice
		for (int i = 0; i < 2 * song.countTracks(); i++) {
			out.writeByte(0xff);	// visible
		}
		out.writeInt(0);
		return bytes.toByteArray();
	}
}
