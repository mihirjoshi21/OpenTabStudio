// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.swt.chooser;

import org.eclipse.swt.SWT;
import org.eclipse.swt.printing.PrintDialog;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.FileDialog;
import app.tuxguitar.ui.chooser.UIPrinterChooser;
import app.tuxguitar.ui.chooser.UIPrinterChooserHandler;
import app.tuxguitar.ui.swt.printer.SWTPrinter;
import app.tuxguitar.ui.swt.widget.SWTWindow;

public class SWTPrinterChooser implements UIPrinterChooser {

	private SWTWindow window;

	public SWTPrinterChooser(SWTWindow window) {
		this.window = window;
	}

	public void choose(UIPrinterChooserHandler selectionHandler) {
		PrintDialog dialog = new PrintDialog(this.window.getControl(), SWT.NULL);
		PrinterData printerData = dialog.open();

		// recent versions of macOS do not always give the name of the file
		if( printerData != null && printerData.printToFile && SWT.getPlatform().equals("cocoa") && (printerData.fileName == null || printerData.fileName.isEmpty()) ) {
			FileDialog fileDialog = new FileDialog(this.window.getControl(), SWT.SAVE);
			fileDialog.setFilterExtensions(new String[] {"*.pdf"});
			fileDialog.setOverwrite(true);
			printerData.fileName = fileDialog.open();
			if( printerData.fileName == null ) {
				printerData = null;
			}
		}
		selectionHandler.onSelectPrinter(printerData != null ? new SWTPrinter(printerData) : null);
	}
}
