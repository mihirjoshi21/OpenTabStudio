package app.tuxguitar.ui.jfx;

import java.io.File;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sun.glass.ui.Application;
import com.sun.glass.ui.Menu;
import com.sun.glass.ui.MenuItem;

import app.tuxguitar.ui.UIOpenFilesListener;

/**
 * JavaFX has no public API for these functions.
 * If they are not available (for example JavaFX used as a module), application works without them.
 */
class JFXSystemIntegration {

	private JFXSystemIntegration() {
		super();
	}

	static void setOpenFilesListener(UIOpenFilesListener listener) {
		try {
			Application application = Application.GetApplication();
			application.setEventHandler(new OpenFilesHandler(application.getEventHandler(), listener));
		} catch (Throwable e) {
			System.err.println("Files can't be opened by the system: " + e);
		}
	}

	static void addApplicationMenuItem(String text, Runnable action) {
		try {
			Application application = Application.GetApplication();
			// only defined on macOS
			Method method = application.getClass().getMethod("getAppleMenu");
			method.setAccessible(true);
			Menu menu = (Menu) method.invoke(application);
			if( menu != null ) {
				MenuItem item = application.createMenuItem(text, new MenuItem.Callback() {
					public void action() {
						action.run();
					}
					public void validate() {
						// always enabled
					}
				}, ',', com.sun.glass.events.KeyEvent.MODIFIER_COMMAND);
				menu.insert(item, 0);
				menu.insert(MenuItem.Separator, 1);
			}
		} catch (NoSuchMethodException e) {
			// not macOS
		} catch (Throwable e) {
			System.err.println("Menu of application can't be modified: " + e);
		}
	}

	/** all other events are processed as before */
	private static class OpenFilesHandler extends Application.EventHandler {

		private Application.EventHandler handler;
		private UIOpenFilesListener listener;

		OpenFilesHandler(Application.EventHandler handler, UIOpenFilesListener listener) {
			this.handler = handler;
			this.listener = listener;
		}

		@Override
		public void handleOpenFilesAction(Application app, long time, String[] files) {
			List<File> list = Stream.of(files).map(File::new).filter(File::isFile).collect(Collectors.toList());
			if( !list.isEmpty() ) {
				this.listener.onOpenFiles(list);
			}
		}

		@Override
		public void handleQuitAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleQuitAction(app, time);
			}
		}

		@Override
		public void handleWillFinishLaunchingAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleWillFinishLaunchingAction(app, time);
			}
		}

		@Override
		public void handleDidFinishLaunchingAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleDidFinishLaunchingAction(app, time);
			}
		}

		@Override
		public void handleWillBecomeActiveAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleWillBecomeActiveAction(app, time);
			}
		}

		@Override
		public void handleDidBecomeActiveAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleDidBecomeActiveAction(app, time);
			}
		}

		@Override
		public void handleWillResignActiveAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleWillResignActiveAction(app, time);
			}
		}

		@Override
		public void handleDidResignActiveAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleDidResignActiveAction(app, time);
			}
		}

		@Override
		public void handleDidReceiveMemoryWarning(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleDidReceiveMemoryWarning(app, time);
			}
		}

		@Override
		public void handleWillHideAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleWillHideAction(app, time);
			}
		}

		@Override
		public void handleDidHideAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleDidHideAction(app, time);
			}
		}

		@Override
		public void handleWillUnhideAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleWillUnhideAction(app, time);
			}
		}

		@Override
		public void handleDidUnhideAction(Application app, long time) {
			if( this.handler != null ) {
				this.handler.handleDidUnhideAction(app, time);
			}
		}

		@Override
		public void handlePreferencesChanged(Map<String, Object> preferences) {
			if( this.handler != null ) {
				this.handler.handlePreferencesChanged(preferences);
			}
		}
	}
}
