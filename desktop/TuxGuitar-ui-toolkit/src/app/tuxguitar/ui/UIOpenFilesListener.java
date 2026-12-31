package app.tuxguitar.ui;

import java.io.File;
import java.util.List;

public interface UIOpenFilesListener {

	/** the operating system asks the application to open files, for example after a double click */
	void onOpenFiles(List<File> files);
}
