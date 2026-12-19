package net.benhocker.tallman.chat;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LinesTest {
	private static final Lines.Situation BEN = Lines.Situation.simple("Ben");

	private static Set<String> replies(String message, Lines.Situation s, int n) {
		Set<String> out = new HashSet<>();
		Random random = new Random(42);
		for (int i = 0; i < n; i++) {
			out.add(Lines.reply(message, s, random, new Lines.Recent()));
		}
		return out;
	}

	@Test
	void keywordsMatchWholeWords() {
		String text = Lines.normalize("Hello, Tallman!");
		assertTrue(Lines.matches(text, new String[] {"hello"}));
		assertFalse(Lines.matches(Lines.normalize("shell"), new String[] {"hell", "hello"}));
		assertTrue(Lines.matches(Lines.normalize("WHO ARE YOU??"), new String[] {"who are you"}));
		assertTrue(Lines.matches(Lines.normalize("i can\u2019t see you"), new String[] {"i can't see you"}));
	}

	@Test
	void greetingGetsAGreeting() {
		assertTrue(replies("hi", BEN, 40).stream().anyMatch(r -> r.contains("Hello") || r.contains("There you are") || r.startsWith("Hi")));
	}

	@Test
	void placeholdersAreFilled() {
		Lines.Situation s = new Lines.Situation("Ben", 4, true, true, true, true, "Diamond Sword", 5, true, true, true);
		Random random = new Random(1);
		for (String msg : List.of("hi", "who are you", "i will kill you", "where are you?", "sheep", "blah")) {
			for (int i = 0; i < 50; i++) {
				String r = Lines.reply(msg, s, random, new Lines.Recent());
				assertFalse(r.contains("{"), r);
				assertFalse(r.isBlank());
			}
		}
		for (int i = 0; i < 100; i++) {
			assertFalse(Lines.whisper(s, random, new Lines.Recent()).contains("{"));
		}
	}

	@Test
	void beforeDayThreeHeIsMostlyVague() {
		Lines.Situation early = new Lines.Situation("Ben", 0, false, false, false, false, null, 0, false, false, false);
		Set<String> early_ = replies("hi", early, 60);
		assertTrue(early_.contains("Not yet.") || early_.contains("Soon."));
	}

	@Test
	void heDoesntRepeatHimselfRightAway() {
		Lines.Recent recent = new Lines.Recent();
		Random random = new Random(7);
		List<String> said = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			said.add(Lines.reply("go away", BEN, random, recent));
		}
		assertEquals(4, new HashSet<>(said).size(), said.toString());
	}

	@Test
	void historyAlternatesAndStartsWithUser() {
		List<ClaudeClient.Turn> h = new ArrayList<>();
		TallmanChat.addTurn(h, "user", "hi");
		TallmanChat.addTurn(h, "user", "hello?");
		assertEquals(1, h.size());
		assertEquals("hi\nhello?", h.getFirst().text());
		for (int i = 0; i < 20; i++) {
			TallmanChat.addTurn(h, "assistant", "a" + i);
			TallmanChat.addTurn(h, "user", "u" + i);
		}
		assertTrue(h.size() <= 16);
		assertEquals("user", h.getFirst().role());
	}

	@Test
	void claudeRequestAndResponse() {
		String body = ClaudeClient.requestBody("claude-haiku-5-5", "sys", List.of(new ClaudeClient.Turn("user", "hi")));
		assertTrue(body.contains("\"model\":\"claude-haiku-5-5\""));
		assertTrue(body.contains("\"role\":\"user\""));
		assertEquals("Hello, Ben.", ClaudeClient.replyText("{\"content\":[{\"type\":\"text\",\"text\":\" Hello, Ben. \"}]}"));
		assertNull(ClaudeClient.replyText("{\"content\":[]}"));
		assertEquals("Turn around.", Persona.clean("\"<Tallman> Turn\n around.\""));
	}

	@Test
	void configDefaultsToWrittenLines() {
		assertFalse(ChatConfig.parse("{\"anthropic_api_key\": \"\"}").usesClaude());
		ChatConfig c = ChatConfig.parse("{\"anthropic_api_key\": \"sk-test\"}");
		assertTrue(c.usesClaude());
		assertEquals(ChatConfig.DEFAULT_MODEL, c.model);
	}
}
