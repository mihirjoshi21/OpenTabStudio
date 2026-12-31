// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.gtp;

import java.io.IOException;
import java.io.InputStream;

import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.io.base.TGSongReader;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.song.models.TGSong;

public abstract class GTPInputStream extends GTPFileFormat implements TGSongReader{

	private static final int MAX_MISSING = 10000;

	private GTPFileFormatVersion version;
	private GTPFileFormatVersion[] versions;
	private InputStream stream;
	private int missing;

	public GTPInputStream(GTPSettings settings, GTPFileFormatVersion[] versions){
		super(settings);
		this.versions = versions;
	}

	public abstract TGSong readSong() throws TGFileFormatException;

	public void read(TGSongReaderHandle handle) throws TGFileFormatException {
		try {
			this.version = null;
			this.stream = handle.getInputStream();
			this.missing = 0;
			this.init(handle.getFactory());

			handle.setSong(this.readSong());

			new GTPSongNormalizer(handle.getFactory(), handle.getSong()).process();
		} catch (TGFileFormatException tgFormatException) {
			throw tgFormatException;
		} catch (Throwable throwable) {
			throw new TGFileFormatException(throwable);
		}
	}

	protected GTPFileFormatVersion getVersion(){
		return this.version;
	}

	protected void readVersion() throws IOException {
		this.version = new GTPFileFormatDetector(this.versions).getFileFormatVersion(this.stream);
		if( this.version == null || !this.version.getFileFormat().equals(this.getFileFormat())) {
			this.close();

			throw new GTPFormatException("Unsupported Version");
		}
	}

	/** Damaged files can ask for millions of measures: stops when much more is read than what the file has. A few missing bytes are zeros. */
	private int check(int count, int size) throws IOException {
		if (count < size && (this.missing += 1) > MAX_MISSING) {
			throw new IOException("Unexpected end of file");
		}
		return count;
	}

	protected int read() throws IOException {
		int value = this.stream.read();
		check(value < 0 ? 0 : 1, 1);
		return value;
	}

	protected int read(byte[] bytes) throws IOException {
		return check(this.stream.read(bytes), bytes.length);
	}

	protected int read(byte[] bytes,int off,int len) throws IOException {
		return check(this.stream.read(bytes,off,len), len);
	}

	protected void skip(int bytes) throws IOException{
		read(new byte[bytes]);
	}

	protected int readUnsignedByte() throws IOException {
		return (read() & 0xff);
	}

	protected byte readByte() throws IOException {
		return ((byte)read());
	}

	protected boolean readBoolean() throws IOException {
		return (read() == 1);
	}

	protected int readInt() throws IOException {
		byte[] bytes = new byte[4];
		read(bytes);
		return ((bytes[3] & 0xff) << 24) | ((bytes[2] & 0xff) << 16) | ((bytes[1] & 0xff) << 8) | (bytes[0] & 0xff);
	}

	protected long readLong() throws IOException {
		byte[] bytes = new byte[8];
		read(bytes);
		return ((long) (bytes[7] & 0xff) << 56) | ((long) (bytes[6] & 0xff) << 48) | ((long) (bytes[5] & 0xff) << 40) | ((long) (bytes[4] & 0xff) << 32) |
			   ((long) (bytes[3] & 0xff) << 24) | ((long) (bytes[2] & 0xff) << 16) | ((long) (bytes[1] & 0xff) << 8) | (bytes[0] & 0xff);
	}

	protected String readString(int size, int len, String charset) throws IOException{
		byte[] bytes = new byte[ (size > 0 ? size : len ) ];
		read(bytes);
		return newString(bytes,(len >= 0 && len <= bytes.length ? len : size ), charset);
	}

	protected String readString(int length, String charset) throws IOException{
		return readString(length, length, charset);
	}

	protected String readString(int length) throws IOException{
		return readString(length, getSettings().getCharset());
	}

	protected String readStringInteger(String charset) throws IOException {
		return readString( readInt(), charset);
	}

	protected String readStringInteger() throws IOException {
		return readStringInteger( getSettings().getCharset() );
	}

	protected String readStringByte(int size, String charset) throws IOException {
		return readString( size, readUnsignedByte(), charset);
	}

	protected String readStringByte(int size) throws IOException {
		return readStringByte( size, getSettings().getCharset() );
	}

	protected String readStringByteSizeOfByte(String charset) throws IOException {
		return readStringByte( (readUnsignedByte() - 1), charset);
	}

	protected String readStringByteSizeOfByte() throws IOException {
		return readStringByteSizeOfByte( getSettings().getCharset() );
	}

	protected String readStringByteSizeOfInteger(String charset) throws IOException {
		return readStringByte( (readInt() - 1), charset);
	}

	protected String readStringByteSizeOfInteger() throws IOException {
		return readStringByteSizeOfInteger( getSettings().getCharset() );
	}

	private String newString(byte[] bytes, int length, String charset) {
		try {
			return new String(new String(bytes, 0, length, charset).getBytes(DEFAULT_TG_CHARSET), DEFAULT_TG_CHARSET);
		} catch (Throwable e) {
			e.printStackTrace();
		}
		return new String(bytes, 0, length);
	}

	protected void close() throws IOException{
		this.stream.close();
	}

	protected void readCapo(TGTrack track) throws IOException {
		int value = readInt();
		if (value >= 0 && value <= TGTrack.MAX_CAPO) {
			track.setCapo(value);
		} else {
			// not a valid capo: at least, keep the same pitch
			track.setOffset(value);
		}
	}
}
