package app.opentabstudio.web;

import app.tuxguitar.ui.resource.UIResource;

/** nothing has to be released in a web page */
class CanvasResource implements UIResource {

	private boolean disposed;

	public void dispose() {
		this.disposed = true;
	}

	public boolean isDisposed() {
		return this.disposed;
	}
}
