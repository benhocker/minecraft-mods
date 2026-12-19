package net.benhocker.tallman.chat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Tallman's written lines: what he says back when you type in chat, and what he whispers
 * out of nowhere. Plain Java with no Minecraft types, so it can be unit tested.
 *
 * <p>Lines may use {name} (the player), {item} (what they hold) and {day} (the in-game day).
 */
public final class Lines {
	private Lines() {
	}

	/** What's going on around the player when he speaks. */
	public record Situation(
		String name,
		long day,
		boolean arrived,
		boolean night,
		boolean underground,
		boolean lowHealth,
		String holding,
		int caught,
		boolean nearMansion,
		boolean nearby,
		boolean disguised
	) {
		public static Situation simple(String name) {
			return new Situation(name, 5, true, false, false, false, null, 0, false, false, false);
		}
	}

	/** Remembers the last few lines said to one player so he doesn't repeat himself. */
	public static final class Recent {
		private final Deque<String> lines = new ArrayDeque<>();

		boolean contains(String line) {
			return this.lines.contains(line);
		}

		void add(String line) {
			this.lines.addLast(line);
			while (this.lines.size() > 24) {
				this.lines.removeFirst();
			}
		}
	}

	// ------------------------------------------------------------------ replies

	private record Topic(String[] keys, String[] lines) {
	}

	private static Topic topic(String keys, String... lines) {
		return new Topic(keys.split("\\|"), lines);
	}

	/** Checked in order; the first topic with a matching key wins. */
	private static final Topic[] TOPICS = {
		topic("kill|die|dead|death|sword|fight|hurt|attack|punch|shoot|destroy|murder|beat you|hit you",
			"You can try, {name}.",
			"Bring the {item}. I'd like to see it up close.",
			"Many have said that. I kept their hats.",
			"I don't bleed, {name}. I wait.",
			"Swing at the dark and see what swings back.",
			"Brave words for someone who sleeps.",
			"I have been killed before. It didn't take.",
			"Come closer and say that.",
			"Your hands are shaking. I can hear it."),
		topic("go away|leave me|get lost|stop it|stop following|shut up|be quiet|leave|go home|stay away|back off",
			"I never go away. I only go out of sight.",
			"No.",
			"You'll miss me when I'm quiet.",
			"Ask nicer, {name}.",
			"I'll leave when you stop looking for me.",
			"Every time you say that, I come a little closer.",
			"Where would I go? You're here.",
			"Leave? I only just got comfortable.",
			"Not tonight."),
		topic("who are you|what are you|your name|who is this|who r u|whos there|who is there|who's there",
			"A gentleman. Mostly.",
			"The one standing behind the tree you didn't check.",
			"You know my name. You typed it in your sleep.",
			"Tall. Patient. Close.",
			"Someone who has been watching since day {day}.",
			"I was here before your world was made. I'll be here after.",
			"Call me what you like. I'll still come.",
			"Your neighbour."),
		topic("where are you|where r u|show yourself|come out|where is he|where did you go|i cant see you|i can't see you",
			"Closer than you'd like.",
			"Turn around. Slowly.",
			"Behind you. No, the other behind.",
			"Look for the sheep that doesn't eat grass.",
			"Where the light doesn't reach.",
			"I'm wherever you aren't looking.",
			"Count the trees. There's one too many.",
			"Right where I was a moment ago."),
		topic("what do you want|why are you|why do you|what do u want|why me|want from me",
			"Only to watch. For now.",
			"Company, {name}.",
			"Your hat. Eventually.",
			"I want to see how long you last.",
			"To learn you. Every step, every glance.",
			"What does anyone want? A house full of guests.",
			"You'll find out on the last night."),
		topic("sorry|apologize|apologise|forgive|my bad",
			"Apologies are not accepted at this address.",
			"Sorry won't put the torches back.",
			"I forgive you. I don't forget.",
			"Too late for that, {name}.",
			"Say it again. I like the way you beg."),
		topic("scared|afraid|creepy|terrified|spooky|help|please|mom|mum|dad|i want to go",
			"Good.",
			"Fear keeps you awake. I like you awake.",
			"Nobody can hear you out here. Only me.",
			"There's nothing to be afraid of. I'm only tall.",
			"Hush. Breathe. I'm right here.",
			"Help is a long way off, {name}.",
			"You should be."),
		topic("friend|love you|like you|nice|thank|thanks|cute|best",
			"Friends visit. Shall I visit?",
			"How sweet. I'll remember that.",
			"Nobody has said that to me in a hundred years.",
			"You're my favourite, {name}. That's not good news.",
			"I like you too. That's the problem.",
			"A friend would let me in."),
		topic("hi|hello|hey|hiya|yo|sup|greetings|howdy|good morning|good evening|good night",
			"Hello, {name}.",
			"Good evening. It's always evening, for me.",
			"There you are.",
			"Hello again.",
			"I was wondering when you'd say something.",
			"Hello. Don't turn around.",
			"Hi. I saw you earlier. You didn't see me."),
		topic("mansion|house|home|diary|page|pages|candle|candles|door|map",
			"You've been reading my diary. Rude.",
			"The house remembers everyone who leaves. All two of them.",
			"The candles are lit when I'm home. Mind the dark ones.",
			"There's a room for you. I made the bed.",
			"Find all four pages and I'll leave the door open.",
			"Wipe your feet."),
		topic("hat|top hat|suit|ribbon|tie|gentleman",
			"The ribbon was white once.",
			"A gentleman never takes off his hat. Not even for you.",
			"Do you like it? It belonged to someone.",
			"Wear my hat and the house thinks you're me. Don't get used to it."),
		topic("sheep|cow|wolf|animal|baa|moo|woof|dog",
			"Baa.",
			"Moo.",
			"Not every sheep is a sheep, {name}.",
			"Watch which ones shake.",
			"I make a lovely cow. You should see me graze.",
			"Animals don't stare back. Remember that."),
		topic("tall|slender|height|big|giant|long legs",
			"Six blocks, in my good shoes.",
			"Tall enough to see over your walls.",
			"I duck under doors. You should duck too."),
		topic("lol|lmao|haha|hahaha|funny|joke|rofl|xd",
			"Laugh while it's light out.",
			"I laughed once. The birds stopped singing.",
			"Ha.",
			"I like a joke. I like the quiet after it more."),
		topic("yes|yeah|yep|sure|ok|okay",
			"Good.",
			"I knew you'd agree.",
			"Then it's settled."),
		topic("no|nope|nah|never",
			"Yes.",
			"We'll see.",
			"You say that every night."),
		topic("sleep|bed|tired|night",
			"Sleep. I'll keep watch.",
			"Beds are only soft boxes, {name}.",
			"You'll wake up somewhere else. Probably."),
	};

	private static final String[] QUESTION = {
		"Maybe.",
		"Ask me again in the dark.",
		"You won't like the answer.",
		"Some questions answer themselves at night.",
		"Why do you want to know?",
		"I'll tell you when you're closer.",
		"Yes. And no. And soon.",
	};

	private static final String[] DEFAULT = {
		"I heard that.",
		"Mm.",
		"Keep talking. I'm getting closer.",
		"Interesting.",
		"Say that again, slower.",
		"I write down everything you say.",
		"Go on.",
		"...",
		"You talk to yourself a lot out here.",
		"I'm listening, {name}.",
	};

	/** Before day 3 he hasn't come yet: vaguer, further away. */
	private static final String[] NOT_YET = {
		"Not yet.",
		"Soon.",
		"Who said that? Oh. You.",
		"I'm a long way off, {name}. For now.",
		"Count the days. I am.",
		"Is someone there?",
		"Hush. I'm not ready.",
		"Day {day}. Not long now.",
	};

	/** Once you've caught him a few times, he holds a grudge. */
	private static final String[] CAUGHT = {
		"You keep looking for me. I keep learning.",
		"Stare all you like. I'm better at hiding now.",
		"That's {caught} times you've caught me. It won't be {more}.",
		"You've got sharp eyes. I've got patience.",
	};

	/** Tallman's answer to a chat message. */
	public static String reply(String message, Situation s, Random random, Recent recent) {
		String text = normalize(message);
		if (!s.arrived() && random.nextFloat() < 0.7F) {
			return fill(pick(NOT_YET, random, recent), s);
		}
		if (s.arrived() && s.caught() >= 3 && random.nextFloat() < 0.15F) {
			return fill(pick(CAUGHT, random, recent), s);
		}
		if (random.nextFloat() < 0.2F) {
			List<String> context = contextLines(s);
			if (!context.isEmpty()) {
				return fill(pick(context.toArray(String[]::new), random, recent), s);
			}
		}
		for (Topic topic : TOPICS) {
			if (matches(text, topic.keys())) {
				return fill(pick(topic.lines(), random, recent), s);
			}
		}
		return fill(pick(message.trim().endsWith("?") ? QUESTION : DEFAULT, random, recent), s);
	}

	// ------------------------------------------------------------------ whispers

	private static final String[] WHISPERS = {
		"I can see you.",
		"Don't turn around.",
		"You missed a spot.",
		"Closer.",
		"Such small footsteps.",
		"{name}...",
		"Keep walking.",
		"I'm right here.",
		"You left the door open.",
		"Did you hear that? That was me.",
		"Every step, {name}. I count them.",
		"Lovely night for a walk.",
	};

	/** Something he says out of nowhere while he's stalking. */
	public static String whisper(Situation s, Random random, Recent recent) {
		List<String> pool = new ArrayList<>(List.of(WHISPERS));
		List<String> context = contextLines(s);
		// context lines are more interesting, so give them extra weight
		pool.addAll(context);
		pool.addAll(context);
		if (s.disguised()) {
			pool.add("Baa.");
			pool.add("Don't mind me. Just grazing.");
		}
		return fill(pick(pool.toArray(String[]::new), random, recent), s);
	}

	private static List<String> contextLines(Situation s) {
		List<String> lines = new ArrayList<>();
		if (s.night()) {
			lines.add("It's dark now. My favourite part.");
			lines.add("The moon can't see you down there. I can.");
			lines.add("Nights are longer when I'm counting.");
		}
		if (s.underground()) {
			lines.add("Caves echo, {name}. So do I.");
			lines.add("Lots of tunnels. Only one way out.");
			lines.add("Mind the drop.");
		}
		if (s.lowHealth()) {
			lines.add("You're hurt. Sit down. Rest.");
			lines.add("I can hear your heart from here.");
			lines.add("You look tired, {name}.");
		}
		if (s.holding() != null) {
			lines.add("What a nice {item}.");
			lines.add("Put the {item} down. It won't help.");
		}
		if (s.nearMansion()) {
			lines.add("You're on my lawn.");
			lines.add("Come inside. It's warmer.");
		}
		return lines;
	}

	// ------------------------------------------------------------------ helpers

	static String normalize(String message) {
		String lower = message.toLowerCase(Locale.ROOT).replace("\u2019", "'");
		return " " + lower.replaceAll("[^a-z0-9' ]+", " ").replaceAll("\\s+", " ").trim() + " ";
	}

	static boolean matches(String normalized, String[] keys) {
		for (String key : keys) {
			if (normalized.contains(" " + key + " ")) {
				return true;
			}
		}
		return false;
	}

	private static String pick(String[] lines, Random random, Recent recent) {
		String line = lines[random.nextInt(lines.length)];
		for (int i = 0; i < 6 && recent.contains(line); i++) {
			line = lines[random.nextInt(lines.length)];
		}
		recent.add(line);
		return line;
	}

	static String fill(String line, Situation s) {
		return line
			.replace("{name}", s.name())
			.replace("{item}", s.holding() == null ? "empty hand" : s.holding().toLowerCase(Locale.ROOT))
			.replace("{day}", Long.toString(s.day() + 1))
			.replace("{caught}", Integer.toString(s.caught()))
			.replace("{more}", Integer.toString(s.caught() + 1));
	}
}
