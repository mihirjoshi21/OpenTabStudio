package app.tuxguitar.io.notation;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatDetector;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.base.TGSongWriterHandle;

/** All formats, as they are used by the application */
public class NotationFormats {

	public static final List<NotationFormat> FORMATS = Arrays.asList(new AbcFormat(), new MuseScoreFormat(true), new MuseScoreFormat(false), new MeiFormat(), new KernFormat(), new LilypondFormat(), new PaeFormat(), new JianpuFormat());

	private NotationFormats() {
		super();
	}

	static class Reader implements TGSongReader {

		private final NotationFormat format;

		Reader(NotationFormat format) {
			this.format = format;
		}

		public TGFileFormat getFileFormat() {
			return this.format.getFileFormat();
		}

		public void read(TGSongReaderHandle handle) throws TGFileFormatException {
			try {
				handle.setSong(ScoreConverter.toSong(this.format.read(readAll(handle.getInputStream())), handle.getFactory()));
			} catch (Throwable throwable) {
				throw new TGFileFormatException(throwable);
			}
		}
	}

	static class Writer implements TGSongWriter {

		private final NotationFormat format;

		Writer(NotationFormat format) {
			this.format = format;
		}

		public TGFileFormat getFileFormat() {
			return this.format.getFileFormat();
		}

		public void write(TGSongWriterHandle handle) throws TGFileFormatException {
			try {
				handle.getOutputStream().write(this.format.write(ScoreConverter.toScore(handle.getSong())));
				handle.getOutputStream().close();
			} catch (Throwable throwable) {
				throw new TGFileFormatException(throwable);
			}
		}
	}

	/** some formats use a common extension, as txt */
	static class Detector implements TGFileFormatDetector {

		public TGFileFormat getFileFormat(InputStream stream) {
			try {
				byte[] content = readAll(stream);
				for (NotationFormat format : FORMATS) {
					if (format.isDetected(content)) {
						return format.getFileFormat();
					}
				}
			} catch (Throwable throwable) {
				// not one of these formats
			}
			return null;
		}
	}

	private static byte[] readAll(InputStream stream) throws IOException {
		ByteArrayOutputStream content = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		for (int count = stream.read(buffer); count >= 0; count = stream.read(buffer)) {
			content.write(buffer, 0, count);
		}
		return content.toByteArray();
	}
}
