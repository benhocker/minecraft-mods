package net.benhocker.hollowreef.dialogue;

import net.minecraft.util.RandomSource;

/** Anything in the reef you can chat with. */
public interface Talker {
    Dialogue.Persona persona();

    RandomSource talkRandom();
}
