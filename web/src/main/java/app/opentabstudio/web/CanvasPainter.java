package app.opentabstudio.web;

import java.io.InputStream;

import org.teavm.jso.JSBody;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;

import app.tuxguitar.ui.resource.UIColor;
import app.tuxguitar.ui.resource.UIColorModel;
import app.tuxguitar.ui.resource.UIFont;
import app.tuxguitar.ui.resource.UIFontModel;
import app.tuxguitar.ui.resource.UIImage;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.resource.UIResourceFactory;

/** draws on the canvas of a web page */
public class CanvasPainter extends CanvasResource implements UIPainter {

	private CanvasRenderingContext2D context;
	private int pathStyle;
	private Font font = new Font("sans-serif", 10, false, false);
	private Color foreground = new Color(0, 0, 0);
	private Color background = new Color(255, 255, 255);
	private float lineWidth = 1;

	public CanvasPainter(CanvasRenderingContext2D context) {
		this.setContext(context);
	}

	/** goes on in another canvas */
	public void setContext(CanvasRenderingContext2D context) {
		this.context = context;
		this.setFont(this.font);
	}

	public void initPath(int style) {
		this.pathStyle = style;
		this.context.beginPath();
	}

	public void initPath() {
		this.initPath(PATH_DRAW);
	}

	public void closePath() {
		if ((this.pathStyle & PATH_FILL) != 0) {
			this.context.setFillStyle(this.background.css);
			this.context.fill();
		}
		if ((this.pathStyle & PATH_DRAW) != 0) {
			this.context.setStrokeStyle(this.foreground.css);
			this.context.setLineWidth(this.lineWidth);
			this.context.stroke();
		}
	}

	public void drawString(String string, float x, float y) {
		this.context.setFillStyle(this.foreground.css);
		this.context.fillText(string, x, y);
	}

	public void drawImage(UIImage image, float srcX, float srcY, float srcWidth, float srcHeight, float destX, float destY, float destWidth, float destHeight) {
		this.context.drawImage(((Image) image).canvas, srcX, srcY, srcWidth, srcHeight, destX, destY, destWidth, destHeight);
	}

	public void drawImage(UIImage image, float x, float y) {
		this.context.drawImage(((Image) image).canvas, x, y);
	}

	public void cubicTo(float xc1, float yc1, float xc2, float yc2, float x1, float y1) {
		this.context.bezierCurveTo(xc1, yc1, xc2, yc2, x1, y1);
	}

	public void lineTo(float x, float y) {
		this.context.lineTo(x, y);
	}

	public void moveTo(float x, float y) {
		this.context.moveTo(x, y);
	}

	public void addCircle(float x, float y, float width) {
		this.context.moveTo(x + width / 2, y);
		this.context.arc(x, y, width / 2, 0, 2 * Math.PI);
	}

	public void addRectangle(float x, float y, float width, float height) {
		this.context.rect(x, y, width, height);
	}

	public void setFont(UIFont font) {
		this.font = (Font) font;
		this.context.setFont(this.font.css);
	}

	public void setForeground(UIColor color) {
		this.foreground = (Color) color;
	}

	public void setBackground(UIColor color) {
		this.background = (Color) color;
	}

	public void setLineWidth(float lineWidth) {
		this.lineWidth = (lineWidth == THINNEST_LINE_WIDTH ? 0.75f : lineWidth);
	}

	public void setLineStyleSolid() {
		setLineDash(this.context, "");
	}

	public void setLineStyleDot() {
		setLineDash(this.context, "1, 2");
	}

	public void setLineStyleDash() {
		setLineDash(this.context, "4, 3");
	}

	public void setLineStyleDashDot() {
		setLineDash(this.context, "4, 2, 1, 2");
	}

	@JSBody(params = { "context", "lengths" }, script = "context.setLineDash(lengths ? lengths.split(',').map(Number) : []);")
	private static native void setLineDash(CanvasRenderingContext2D context, String lengths);

	public void setAlpha(int alpha) {
		this.context.setGlobalAlpha(alpha / 255d);
	}

	public void setAntialias(boolean enabled) {
	}

	public float getFontSize() {
		return this.font.height;
	}

	public float getFMBaseLine() {
		return 0;
	}

	public float getFMTopLine() {
		return this.font.height * 0.75f;
	}

	public float getFMMiddleLine() {
		return this.getFMTopLine() / 2;
	}

	public float getFMHeight() {
		return this.getFMTopLine();
	}

	public float getFMWidth(String text) {
		return (text == null ? 0 : (float) this.context.measureText(text).getWidth());
	}

	public static class Factory implements UIResourceFactory {

		public UIColor createColor(int red, int green, int blue) {
			return new Color(red, green, blue);
		}

		public UIColor createColor(UIColorModel model) {
			return new Color(model.getRed(), model.getGreen(), model.getBlue());
		}

		public UIFont createFont(String name, float height, boolean bold, boolean italic) {
			return new Font(name, height, bold, italic);
		}

		public UIFont createFont(UIFontModel model) {
			return new Font(model.getName(), model.getHeight(), model.isBold(), model.isItalic());
		}

		public UIImage createImage(float width, float height) {
			return new Image(width, height);
		}

		public UIImage createImage(InputStream inputStream) {
			throw new UnsupportedOperationException();
		}
	}

	private static class Color extends CanvasResource implements UIColor {

		private final int red;
		private final int green;
		private final int blue;
		private final String css;

		private Color(int red, int green, int blue) {
			this.red = red;
			this.green = green;
			this.blue = blue;
			this.css = "rgb(" + red + "," + green + "," + blue + ")";
		}

		public int getRed() {
			return this.red;
		}

		public int getGreen() {
			return this.green;
		}

		public int getBlue() {
			return this.blue;
		}
	}

	private static class Font extends CanvasResource implements UIFont {

		private final String name;
		private final float height;
		private final boolean bold;
		private final boolean italic;
		private final String css;

		private Font(String name, float height, boolean bold, boolean italic) {
			this.name = name;
			this.height = height;
			this.bold = bold;
			this.italic = italic;
			this.css = (italic ? "italic " : "") + (bold ? "bold " : "") + height + "px Arial, Helvetica, sans-serif";
		}

		public String getName() {
			return this.name;
		}

		public float getHeight() {
			return this.height;
		}

		public boolean isBold() {
			return this.bold;
		}

		public boolean isItalic() {
			return this.italic;
		}
	}

	private static class Image extends CanvasResource implements UIImage {

		private final HTMLCanvasElement canvas = (HTMLCanvasElement) HTMLDocument.current().createElement("canvas");

		private Image(float width, float height) {
			this.canvas.setWidth((int) Math.ceil(width));
			this.canvas.setHeight((int) Math.ceil(height));
		}

		public float getWidth() {
			return this.canvas.getWidth();
		}

		public float getHeight() {
			return this.canvas.getHeight();
		}

		public UIPainter createPainter() {
			return new CanvasPainter((CanvasRenderingContext2D) this.canvas.getContext("2d"));
		}
	}
}
