package app.tuxguitar.app.util;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.tuxguitar.app.system.properties.TGPropertiesAdapter;
import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatManager;
import app.tuxguitar.io.base.TGFileFormatUtils;
import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongReaderHelper;
import app.tuxguitar.io.base.TGSongStreamContext;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.resource.TGResourceManager;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.util.TGContext;
import app.tuxguitar.util.plugin.TGPlugin;
import app.tuxguitar.util.plugin.TGPluginManager;

/** Converts and modifies files from a terminal: no window is opened */
public class TGCommandLine {

	public static final String[] HELP = {
		"Without window (files are converted, then application exits):",
		"	-o, --output <file>        Write to this file, format is given by the extension. Can be used several times",
		"	--output-format <format>   Convert all files to this format, next to the original ones. For example: pdf",
		"	--transpose <semitones>    Transpose notes. For example: -2",
		"	--tuning <notes>           Change tuning, from the lowest string. For example: D2,A2,D3,G3,B3,E4",
		"	--keep-frets               With --tuning: keep fret numbers instead of the sound",
		"	--tempo <percent>          Change tempo. For example: 80",
		"	--track <number>           Only transpose, or change tuning of this track. Track of videos",
		"	Options of videos (mp4), followed by true or false:",
		"	   --show-score, --show-tablature, --show-fretboard, --multi-track, --compact, --chord-name, --chord-diagram, --metronome, --count-in",
		"	--layout <page|linear>     Layout of videos",
		"	--zoom <number>            Zoom of videos. For example: 1.5",
		"	--size <width>x<height>    Size of videos. For example: 1920x1080",
		"	--force                    Overwrite existing files",
		"	--list-formats             Show formats which can be read and written",
	};

	private static final List<String> OPTIONS_WITH_VALUE = Arrays.asList("--output", "--output-format", "--transpose", "--tuning", "--tempo", "--track");
	private static final List<String> VIDEO_OPTIONS = Arrays.asList("--show-score", "--show-tablature", "--show-fretboard", "--multi-track", "--compact", "--chord-name", "--chord-diagram", "--metronome", "--count-in", "--layout", "--zoom", "--size");
	private static final List<String> OPTIONS_WITHOUT_VALUE = Arrays.asList("--keep-frets", "--force", "--list-formats");
	// options which are enough to run without window
	private static final List<String> STARTING_OPTIONS = Arrays.asList("--output", "--output-format", "--list-formats");

	// other plugins need a window
	private static final Pattern PLUGIN_NAME = Pattern.compile("(Reader|Writer|InputStream|OutputStream)Plugin(Impl)?$|^GervillExtensionPlugin$");
	private static final Pattern NOTE = Pattern.compile("([A-Ga-g])([#b]?)(-?[0-9])");

	private TGContext context;
	private PrintStream out;
	private PrintStream err;

	private List<String> inputs;
	private List<String> outputs;
	private String outputFormat;
	private int transposition;
	private int[] tuning;		// from the lowest string
	private boolean keepFrets;
	private Integer tempo;
	private Integer track;
	private boolean force;
	private boolean listFormats;
	private Map<String, String> videoOptions;

	public TGCommandLine(TGContext context, PrintStream out, PrintStream err) {
		this.context = context;
		this.out = out;
		this.err = err;
		this.inputs = new ArrayList<String>();
		this.outputs = new ArrayList<String>();
		this.videoOptions = new LinkedHashMap<String, String>();
	}

	public static boolean isRequested(String[] arguments) {
		for (String argument : arguments) {
			if (STARTING_OPTIONS.contains(getOption(argument))) {
				return true;
			}
		}
		return false;
	}

	private static String getOption(String argument) {
		return (argument.equals("-o") ? "--output" : argument);
	}

	/** @return exit code: 0 if everything was written */
	public int run(String[] arguments) {
		try {
			this.parse(arguments);
		} catch (IllegalArgumentException e) {
			this.err.println(e.getMessage());
			return 2;
		}
		this.initialize();
		if (this.listFormats) {
			this.printFormats();
			return 0;
		}
		int errors = 0;
		for (String input : this.inputs) {
			errors += this.process(input);
		}
		return (errors == 0 ? 0 : 1);
	}

	void parse(String[] arguments) {
		for (int i = 0; i < arguments.length; i++) {
			String option = getOption(arguments[i]);
			// --zoom=2 is the same as --zoom 2
			int equal = option.indexOf('=');
			String value = null;
			if (equal > 0 && (OPTIONS_WITH_VALUE.contains(option.substring(0, equal)) || VIDEO_OPTIONS.contains(option.substring(0, equal)))) {
				value = option.substring(equal + 1);
				option = option.substring(0, equal);
			}
			if (option.startsWith("-D")) {
				continue;
			}
			if (OPTIONS_WITHOUT_VALUE.contains(option)) {
				this.keepFrets |= option.equals("--keep-frets");
				this.force |= option.equals("--force");
				this.listFormats |= option.equals("--list-formats");
			} else if (OPTIONS_WITH_VALUE.contains(option) || VIDEO_OPTIONS.contains(option)) {
				if (value == null && i + 1 >= arguments.length) {
					throw new IllegalArgumentException("Missing value after " + option);
				}
				this.setOption(option, value != null ? value : arguments[++i]);
			} else if (option.startsWith("-") && !new File(option).exists()) {
				throw new IllegalArgumentException("Unknown option: " + option);
			} else {
				this.inputs.add(option);
			}
		}
		if (this.listFormats) {
			return;
		}
		if (this.inputs.isEmpty()) {
			throw new IllegalArgumentException("No file to read");
		}
		if (!this.outputs.isEmpty() && this.inputs.size() > 1) {
			throw new IllegalArgumentException("--output needs only one file to read. To convert several files, use --output-format");
		}
	}

	private void setOption(String option, String value) {
		if (option.equals("--output")) {
			this.outputs.add(value);
		} else if (option.equals("--output-format")) {
			this.outputFormat = (value.startsWith(".") ? value.substring(1) : value);
		} else if (VIDEO_OPTIONS.contains(option)) {
			this.videoOptions.put(option.substring(2), value);
		} else if (option.equals("--tuning")) {
			this.tuning = parseTuning(value);
		} else {
			int number;
			try {
				number = Integer.parseInt(value.startsWith("+") ? value.substring(1) : value);
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException("Not a number: " + option + " " + value);
			}
			if (option.equals("--transpose")) {
				this.transposition = number;
			} else if (number <= 0) {
				throw new IllegalArgumentException("Not a valid number: " + option + " " + value);
			} else if (option.equals("--tempo")) {
				this.tempo = number;
			} else {
				this.track = number;
			}
		}
	}

	static int[] parseTuning(String text) {
		String[] names = text.trim().split("[,\\s]+");
		int[] notes = new int[names.length];
		for (int i = 0; i < names.length; i++) {
			Matcher matcher = NOTE.matcher(names[i]);
			if (!matcher.matches()) {
				throw new IllegalArgumentException("Not a note: " + names[i] + " (example: E2)");
			}
			int note = "C D EF G A B".indexOf(matcher.group(1).toUpperCase());
			notes[i] = note + 12 * (Integer.parseInt(matcher.group(3)) + 1) + (matcher.group(2).equals("#") ? 1 : matcher.group(2).equals("b") ? -1 : 0);
			if (notes[i] < 0 || notes[i] > 127) {
				throw new IllegalArgumentException("Note is out of range: " + names[i]);
			}
		}
		return notes;
	}

	private void initialize() {
		System.setProperty("java.awt.headless", "true");
		TGPropertiesAdapter.initialize(this.context);	// settings of plugins, for example sounds
		TGResourceManager.getInstance(this.context).setResourceLoader(TGClassLoader.getInstance(this.context));
		TGFileUtils.loadLibraries(this.context);
		TGFileUtils.loadClasspath(this.context);
		TGPluginManager plugins = TGPluginManager.getInstance(this.context);
		for (TGPlugin plugin : plugins.getPlugins()) {
			if (PLUGIN_NAME.matcher(plugin.getClass().getSimpleName()).find() && plugins.isEnabled(plugin.getModuleId())) {
				plugins.connectPlugin(plugin);
			}
		}
	}

	private void printFormats() {
		TGFileFormatManager manager = TGFileFormatManager.getInstance(this.context);
		// the same format can be defined 2 times, by its reader and by its writer
		Map<String, Set<String>> readable = getExtensions(manager.findReadFileFormats(null));
		Map<String, Set<String>> writable = getExtensions(manager.findWriteFileFormats(null));
		Set<String> names = new LinkedHashSet<String>(readable.keySet());
		names.addAll(writable.keySet());
		for (String name : names) {
			Set<String> extensions = new LinkedHashSet<String>();
			extensions.addAll(readable.getOrDefault(name, Collections.emptySet()));
			extensions.addAll(writable.getOrDefault(name, Collections.emptySet()));
			this.out.println(String.format("%-24s %-12s %s", String.join(" ", extensions), (readable.containsKey(name) ? "read " : "") + (writable.containsKey(name) ? "write" : ""), name));
		}
	}

	private static Map<String, Set<String>> getExtensions(List<TGFileFormat> formats) {
		Map<String, Set<String>> extensions = new LinkedHashMap<String, Set<String>>();
		for (TGFileFormat format : formats) {
			extensions.computeIfAbsent(format.getName(), name -> new LinkedHashSet<String>()).addAll(Arrays.asList(format.getSupportedFormats()));
		}
		return extensions;
	}

	/** @return number of errors */
	private int process(String input) {
		TGSongManager songManager = new TGSongManager();
		TGSong song;
		try {
			song = this.read(input, songManager);
			this.modify(song, songManager);
		} catch (Throwable e) {
			this.printError(input, e);
			return 1;
		}
		List<String> files = new ArrayList<String>(this.outputs);
		if (this.outputFormat != null) {
			int dot = input.lastIndexOf('.');
			files.add((dot > input.lastIndexOf(File.separator) ? input.substring(0, dot) : input) + "." + this.outputFormat);
		}
		int errors = 0;
		for (String file : files) {
			try {
				this.write(song, file, songManager);
				this.out.println(input + " -> " + file);
			} catch (Throwable e) {
				this.printError(file, e);
				errors ++;
			}
		}
		return errors;
	}

	private void printError(String file, Throwable error) {
		Throwable cause = error;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		this.err.println(file + ": " + (cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName()));
	}

	private TGSong read(String file, TGSongManager songManager) throws Exception {
		try (InputStream stream = new BufferedInputStream(new FileInputStream(file))) {
			TGSongReaderHandle handle = new TGSongReaderHandle();
			handle.setFactory(songManager.getFactory());
			handle.setInputStream(stream);
			handle.setContext(new TGSongStreamContext());
			handle.getContext().setAttribute(TGSongReaderHelper.ATTRIBUTE_FORMAT_CODE, TGFileFormatUtils.getFileFormatCode(file));
			TGFileFormatManager.getInstance(this.context).read(handle);
			if (handle.getSong() == null) {
				throw new IllegalArgumentException("unknown format");
			}
			songManager.updatePreciseStart(handle.getSong());
			songManager.autoCompleteSilences(handle.getSong());
			return handle.getSong();
		}
	}

	private void write(TGSong song, String name, TGSongManager songManager) throws Exception {
		File file = new File(name).getAbsoluteFile();
		if (file.exists() && !this.force) {
			throw new IllegalArgumentException("file already exists, use --force to overwrite it");
		}
		TGFileFormat format = TGFileFormatManager.getInstance(this.context).findWriterFileFormatByCode(TGFileFormatUtils.getFileFormatCode(name));
		if (format == null) {
			throw new IllegalArgumentException("this format can't be written, see --list-formats");
		}
		// file is only created if there is no error
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		TGSongWriterHandle handle = new TGSongWriterHandle();
		handle.setSong(song);
		handle.setFactory(songManager.getFactory());
		handle.setFormat(format);
		handle.setOutputStream(stream);
		handle.setContext(new TGSongStreamContext());
		for (Map.Entry<String, String> option : this.videoOptions.entrySet()) {
			handle.getContext().setAttribute("video." + option.getKey(), option.getValue());
		}
		if (this.track != null) {
			handle.getContext().setAttribute("video.track", String.valueOf(this.track));
		}
		TGFileFormatManager.getInstance(this.context).write(handle);
		if (file.getParentFile() != null) {
			file.getParentFile().mkdirs();
		}
		Files.write(file.toPath(), stream.toByteArray());
	}

	void modify(TGSong song, TGSongManager songManager) {
		if (this.track != null && this.track > song.countTracks()) {
			throw new IllegalArgumentException("there are only " + song.countTracks() + " tracks");
		}
		boolean tuned = false;
		for (int i = 0; i < song.countTracks(); i++) {
			TGTrack tgTrack = song.getTrack(i);
			if (tgTrack.isPercussion() || (this.track != null && this.track != i + 1)) {
				continue;
			}
			if (this.transposition != 0) {
				songManager.getTrackManager().transposeNotes(tgTrack, this.transposition, true, true, -1);
			}
			if (this.tuning != null && this.tuning.length == tgTrack.stringCount()) {
				this.changeTuning(tgTrack, songManager);
				tuned = true;
			}
		}
		if (this.tuning != null && !tuned) {
			throw new IllegalArgumentException("no track with " + this.tuning.length + " strings");
		}
		if (this.tempo != null) {
			for (int i = 0; i < song.countMeasureHeaders(); i++) {
				TGTempo tgTempo = song.getMeasureHeader(i).getTempo();
				tgTempo.setQuarterValue(Math.max(1, Math.round(tgTempo.getQuarterValue() * this.tempo / 100f)));
			}
		}
	}

	private void changeTuning(TGTrack tgTrack, TGSongManager songManager) {
		int count = tgTrack.stringCount();
		int[] transpositions = new int[count];
		for (TGString string : tgTrack.getStrings()) {
			int value = this.tuning[count - string.getNumber()];
			transpositions[string.getNumber() - 1] = string.getValue() - value;
			string.setValue(value);
		}
		if (!this.keepFrets) {
			songManager.getTrackManager().transposeNotes(tgTrack, transpositions, true, true);
		}
	}
}
