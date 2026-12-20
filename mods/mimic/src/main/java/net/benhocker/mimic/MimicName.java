package net.benhocker.mimic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Every world's mimic has its own name: four creepy syllables, one on each name page. */
public final class MimicName {
	public static final int PARTS = 4;

	private static final String[] FIRST = {
		"vel", "mor", "kra", "zeth", "gor", "sha", "thul", "vae", "mal", "dro", "nyx", "quel",
		"sor", "bal", "keth", "zar", "grim", "vor", "hask", "ul", "eph", "orr", "skae", "wyr",
	};
	private static final String[] MIDDLE = {
		"ae", "ou", "ia", "ei", "yr", "il", "au", "eo", "ua", "yth",
	};
	private static final String[] LATER = {
		"mor", "rak", "ith", "ul", "esh", "oth", "ix", "an", "eth", "um", "ka", "lis",
		"vex", "rin", "goth", "nar", "zul", "ash", "mun", "thra", "sil", "dek", "ves", "oru",
	};

	private MimicName() {
	}

	/** Four parts, e.g. [vel, ae, ith, mor]: "Velaeithmor". No part repeats. */
	public static List<String> generate(Random random) {
		List<String> parts = new ArrayList<>();
		parts.add(FIRST[random.nextInt(FIRST.length)]);
		parts.add(MIDDLE[random.nextInt(MIDDLE.length)]);
		while (parts.size() < PARTS) {
			String next = LATER[random.nextInt(LATER.length)];
			if (!parts.contains(next)) {
				parts.add(next);
			}
		}
		return parts;
	}

	public static String join(List<String> parts) {
		String joined = String.join("", parts);
		return joined.isEmpty() ? joined : Character.toUpperCase(joined.charAt(0)) + joined.substring(1);
	}

	/** Letters only, lower case: what counts when comparing a name written on a sign. */
	public static String normalize(String text) {
		StringBuilder out = new StringBuilder();
		for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
			if (Character.isLetter(c)) {
				out.append(c);
			}
		}
		return out.toString();
	}

	/** Does this sign text spell the name? Case, spaces, dashes and line breaks don't matter. */
	public static boolean matches(String written, List<String> parts) {
		return !parts.isEmpty() && normalize(written).equals(normalize(String.join("", parts)));
	}

	/** "first", "second", ... for the pages. */
	public static String ordinal(int page) {
		return switch (page) {
			case 1 -> "first";
			case 2 -> "second";
			case 3 -> "third";
			default -> "last";
		};
	}
}
