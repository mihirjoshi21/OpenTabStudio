// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.gpx.v7;

import java.io.InputStream;

import org.apache.commons.compress.utils.IOUtils;

import app.tuxguitar.io.gpx.score.GPXBackingTrack;
import app.tuxguitar.io.gpx.score.GPXDocument;
import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.gpx.GPXDocumentParser;
import app.tuxguitar.io.gpx.GPXDocumentReader;

public class GPXInputStream implements TGSongReader {

	public static final TGFileFormat FILE_FORMAT = new TGFileFormat("Guitar Pro 7", "application/x-gtp", new String[]{"gp"});

	public TGFileFormat getFileFormat() {
		return FILE_FORMAT;
	}

	public void read(TGSongReaderHandle handle) throws TGFileFormatException {
		try {
			GPXFileSystem gpxFileSystem = new GPXFileSystem();
			gpxFileSystem.load(handle.getInputStream());

			GPXDocumentReader gpxReader = new GPXDocumentReader(gpxFileSystem.getFileContentsAsStream(GPXFileSystem.RESOURCE_SCORE), GPXDocumentReader.GP7);
			GPXDocument gpxDocument = gpxReader.read();
			GPXBackingTrack backingTrack = gpxDocument.getBackingTrack();
			if (backingTrack != null) {
				InputStream audio = gpxFileSystem.getFileContentsAsStream(backingTrack.getPath());
				backingTrack.setData(audio == null ? null : IOUtils.toByteArray(audio));
			}
			GPXDocumentParser gpxParser = new GPXDocumentParser(handle.getFactory(), gpxDocument);

			handle.setSong(gpxParser.parse());
		} catch (Throwable throwable) {
			throw new TGFileFormatException( throwable );
		}
	}
}
