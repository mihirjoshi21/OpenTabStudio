// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.pdf;

import java.io.IOException;

import app.tuxguitar.ui.resource.UIFont;
import app.tuxguitar.ui.resource.UIFontModel;

import com.itextpdf.text.DocumentException;
import com.itextpdf.text.pdf.BaseFont;

public class PDFFont extends UIFontModel implements UIFont {

	private boolean disposed;

	public PDFFont(String name, float height, boolean bold, boolean italic) {
		super(name, height, bold, italic);
	}

	public PDFFont(UIFontModel model) {
		this(model.getName(), model.getHeight(), model.isBold(), model.isItalic());
	}

	public PDFFont(UIFont font) {
		this(font.getName(), font.getHeight(), font.isBold(), font.isItalic());
	}

	public void dispose() {
		this.disposed = true;
	}

	public boolean isDisposed() {
		return this.disposed;
	}

	// standard pdf fonts have one name per style
	private String getStyledName() {
		String name = this.getName();
		if (BaseFont.TIMES_ROMAN.equals(name)) {
			if (this.isBold()) return (this.isItalic() ? BaseFont.TIMES_BOLDITALIC : BaseFont.TIMES_BOLD);
			return (this.isItalic() ? BaseFont.TIMES_ITALIC : name);
		}
		if (BaseFont.HELVETICA.equals(name)) {
			if (this.isBold()) return (this.isItalic() ? BaseFont.HELVETICA_BOLDOBLIQUE : BaseFont.HELVETICA_BOLD);
			return (this.isItalic() ? BaseFont.HELVETICA_OBLIQUE : name);
		}
		return name;
	}

	public BaseFont createHandle() {
		try {
			return BaseFont.createFont(this.getStyledName(), BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
		} catch (DocumentException e) {
			throw new PDFRuntimeException(e.getMessage(), e);
		} catch (IOException e) {
			throw new PDFRuntimeException(e.getMessage(), e);
		}
	}
}
