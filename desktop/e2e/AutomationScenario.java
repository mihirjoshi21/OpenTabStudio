import java.io.File;
import java.util.List;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Table;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;

/** decimal tempo, automation dialog, and playback */
public class AutomationScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), AutomationScenario::run);
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static void set(AppDriver app, Shell dialog, TGAutomationType type, int position, int value, boolean gradual) {
		app.ui(() -> {
			Combo combo = AppDriver.controls(dialog, Combo.class).get(0);
			combo.select(type.ordinal());
			combo.notifyListeners(SWT.Selection, new Event());
			List<Spinner> spinners = AppDriver.controls(dialog, Spinner.class);
			spinners.get(0).setSelection(position);
			spinners.get(1).setSelection(value);
			for (Button button : AppDriver.controls(dialog, Button.class)) {
				if ((button.getStyle() & SWT.CHECK) != 0) button.setSelection(gradual);
			}
			return null;
		});
		app.clickButton(dialog, text("automation.set"));
	}

	public static void run(AppDriver app) throws Exception {
		// decimal tempo
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		app.click(text("composition"), text("composition.tempo"));
		Shell tempo = app.waitForDialog(text("composition.tempo"));
		app.ui(() -> {
			AppDriver.controls(tempo, Spinner.class).get(0).setSelection(9250);
			return null;
		});
		app.capture(tempo, "01-tempo");
		app.clickButton(tempo, text("ok"));
		app.check("decimal tempo", app.eventually(() -> app.measure(1, 12).getTempo().getPreciseQuarterValue() == 92.5));
		app.capture("02-decimal-tempo");

		// automation
		app.select(app.beat(1, 2, 1), app.beat(1, 2, 1));
		app.click(text("composition"), text("automation.menu"));
		Shell dialog = app.waitForDialog(text("automation"));
		set(app, dialog, TGAutomationType.TEMPO, 300, 6000, false);
		app.check("tempo inside measure", app.eventually(() -> app.measure(1, 2).getHeader().getAutomations().get(TGAutomationType.TEMPO, 1920) != null));
		app.check("tempo goes on in next measures", app.eventually(() -> app.measure(1, 3).getTempo().getPreciseQuarterValue() == 60 && app.measure(1, 12).getTempo().getPreciseQuarterValue() == 60));
		app.check("tempo of this measure is not changed", app.measure(1, 2).getTempo().getPreciseQuarterValue() == 92.5);
		set(app, dialog, TGAutomationType.TEMPO, 100, 9250, true);
		app.check("gradual tempo", app.eventually(() -> {
			TGAutomation start = app.measure(1, 2).getHeader().getAutomations().get(TGAutomationType.TEMPO, 0);
			return start != null && start.isGradual();
		}));
		set(app, dialog, TGAutomationType.VOLUME, 200, 4000, false);
		app.check("volume", app.eventually(() -> app.measure(1, 2).getAutomations().get(TGAutomationType.VOLUME, 960) != null));
		app.check("table is updated", app.eventually(() -> app.ui(() -> AppDriver.controls(dialog, Table.class).get(0).getItemCount()) == 3));
		app.capture(dialog, "03-automation");
		app.ui(() -> {
			Table table = AppDriver.controls(dialog, Table.class).get(0);
			table.select(2);
			table.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		app.clickButton(dialog, text("automation.remove"));
		app.check("removed", app.eventually(() -> app.measure(1, 2).getAutomations().getItems().isEmpty()));
		app.clickButton(dialog, text("close"));
		app.click(text("edit"), text("edit.undo"));
		app.check("undo", app.eventually(() -> app.measure(1, 2).getAutomations().get(TGAutomationType.VOLUME, 960) != null));
		app.capture("04-gradual-tempo");

		// playback: tempo is really modified while playing
		app.select(app.beat(1, 1, 1), app.beat(1, 1, 1));
		MidiPlayer player = TuxGuitar.getInstance().getPlayer();
		app.click(text("transport"), text("transport.start"));
		app.check("player started", app.eventually(player::isRunning));
		app.check("initial tempo", app.eventually(() -> player.getCurrentTempo() != null && player.getCurrentTempo().getPreciseQuarterValue() == 92.5));
		app.check("tempo decreases progressively", app.eventually(() -> {
			double value = player.getCurrentTempo().getPreciseQuarterValue();
			return value > 65 && value < 85;
		}));
		app.check("final tempo", app.eventually(() -> player.getCurrentTempo().getPreciseQuarterValue() == 60));
		app.capture("05-playing");
		app.click(text("transport"), text("transport.stop"));
		app.check("player stopped", app.eventually(() -> !player.isRunning()));
	}
}
