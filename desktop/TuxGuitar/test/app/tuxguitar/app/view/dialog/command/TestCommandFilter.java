package app.tuxguitar.app.view.dialog.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

public class TestCommandFilter {

	private static List<String> find(String text, String... recent) {
		Map<String, String> names = new LinkedHashMap<String, String>();
		names.put("add", "Add track");
		names.put("remove", "Remove track");
		names.put("track", "Track");
		names.put("tracks", "Track properties");
		names.put("backtrack", "Backtracking");
		names.put("move", "Déplacer la piste");
		return new TGCommandFilter(names, Arrays.asList(recent)).find(text);
	}

	@Test
	public void bestMatchComesFirst() {
		assertEquals(Arrays.asList("track", "tracks", "add", "remove", "backtrack"), find("track"));
	}

	@Test
	public void wordsInAnyOrder() {
		assertEquals(Arrays.asList("remove"), find("tr rem"));
		assertEquals(new ArrayList<String>(), find("track nothing"));
	}

	@Test
	public void accentsAndCaseAreIgnored() {
		assertEquals(Arrays.asList("move"), find("DEPLACER"));
		assertEquals(Arrays.asList("move"), find("déplacer"));
	}

	@Test
	public void recentCommandsComeFirst() {
		assertEquals("remove", find("", "remove", "track").get(0));
		assertEquals("track", find("", "remove", "track").get(1));
		assertEquals(6, find("").size());
	}
}
