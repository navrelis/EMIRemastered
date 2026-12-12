package dev.emi.emi.api.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class MissingLinesCapTest {

	private static List<String> lines(int n) {
		return IntStream.range(0, n).mapToObj(i -> "line " + i).toList();
	}

	@Test
	void shortListStaysAsItIs() {
		assertEquals(lines(10), EmiPlayerInventory.capLines(lines(10), 10, n -> "more " + n));
	}

	@Test
	void longListEndsWithTheHiddenCount() {
		List<String> capped = EmiPlayerInventory.capLines(lines(25), 10, n -> "more " + n);
		assertEquals(11, capped.size());
		assertEquals(lines(10), capped.subList(0, 10));
		assertEquals("more 15", capped.get(10));
	}
}
