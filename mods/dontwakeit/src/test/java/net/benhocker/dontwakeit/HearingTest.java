package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.benhocker.dontwakeit.Hearing.Says;
import org.junit.jupiter.api.Test;

class HearingTest {
    /** meaning | what's typed. Written before any of them were tried. After "ASK", which question; after "MINE", what. */
    private static final String PHRASES = """
            FOLLOW | follow me
            FOLLOW | folow me
            FOLLOW | come with me
            FOLLOW | dan come with me please
            FOLLOW | ok lets go
            FOLLOW | stick with me guys
            FOLLOW | wren follow
            FOLLOW | can you follow me
            FOLLOW | stay close to me
            FOLLOW | everyone follow me!!
            WAIT | wait here
            WAIT | stay here
            WAIT | wiat here
            WAIT | dont follow me
            WAIT | stop following me
            WAIT | stay put
            WAIT | hold on a sec
            WAIT | fog wait there
            WAIT | dont move
            WAIT | brb
            COME | come here
            COME | come hear dan
            COME | get over here
            COME | help
            COME | HELP ME
            COME | i need help
            COME | help hes chasing me
            COME | come back
            COME | where are you guys
            COME | wrenlet come to me
            COME | dan where are you
            MINE ORE | mine with me
            MINE IRON | get me some iron
            MINE IRON | can u get me iron
            MINE IRON | go mine 10 iron
            MINE DIAMOND | find diamonds
            MINE COAL | we need more coal
            MINE COAL | dan get coal
            MINE STONE | get some stone
            MINE STONE | gimme some cobble from the wall lol go mine stone
            MINE WOOD | chop some wood
            MINE WOOD | cut down that tree
            MINE WOOD | i need wood
            MINE ORE | go mining
            MINE ORE | help me mine
            MINE ORE | mine that ore
            MINE GOLD | look for gold
            MINE REDSTONE | can you collect some redstone
            MINE IRON | gte me some irn
            MINE ORE | dig
            FIGHT | fight
            FIGHT | attack that zombie
            FIGHT | kill it
            FIGHT | protect me
            FIGHT | help me fight
            FIGHT | get him!
            FIGHT | dan shoot the skeleton
            FIGHT | defend me
            FIGHT | watch my back
            RETREAT | run
            RETREAT | run away!!
            RETREAT | retreat
            RETREAT | get out of there
            RETREAT | fall back
            RETREAT | RUNNN
            HOME | go home
            HOME | go back to the house
            HOME | head back to base
            HOME | dan go home
            HOME | return to base
            GIVE | give me your stuff
            GIVE | giv me ur stuff
            GIVE | hand it over
            GIVE | give me everything
            GIVE | drop your items
            GIVE | can i have the iron
            GIVE | dan give me the diamonds
            TAKE | take this
            TAKE | here take this sword
            TAKE | this is for you
            TAKE | eat this
            TAKE | here you go
            SHOW | show me your bag
            SHOW | open your inventory
            SHOW | let me see your stuff
            EAT | eat something
            EAT | go eat
            EAT | you should eat
            HUNGRY | are you hungry
            HUNGRY | r u hungry
            HUNGRY | do you need food
            WHERE_HE_IS | where is the miner
            WHERE_HE_IS | wheres the miner
            WHERE_HE_IS | where is he
            WHERE_HE_IS | can you see him
            WHERE_HE_IS | is he gone
            WHERE_HE_IS | where did he go
            WHERE_HE_IS | did you hear that
            ASK WAY | which way is out
            ASK WAY | how do i get out of here
            ASK WAY | where is the lift
            ASK WAY | wheres the exit
            ASK WAY | im lost
            ASK WAY | which way is home
            ASK BAG | what do you have
            ASK BAG | what are you carrying
            ASK BAG | wat u got
            ASK BAG | do you have any food
            ASK BAG | whats in your bag
            ASK BAG | got any torches
            ASK DAY | what day is it
            ASK DAY | how many days has it been
            ASK WANTS | what does he want
            ASK WANTS | how do i stop him
            ASK WANTS | what does the miner want
            ASK WANTS | how do we get rid of him
            ASK CLOSE | how close is it to waking
            ASK CLOSE | is it awake
            ASK CLOSE | is it still asleep
            ASK CLOSE | how close is it to waking up
            ASK TAKEN | what has he got of mine
            ASK TAKEN | what did he take
            ASK TAKEN | where is my pickaxe
            ASK TAKEN | what did he steal from me
            ASK MET | when did you get here
            ASK MET | how long have you been here
            ASK MET | when did you join
            ACCUSE | you're not dan
            ACCUSE | youre not biscuit_dan
            ACCUSE | wren is fake
            ACCUSE | dan you are the miner
            ACCUSE | fog is the imposter
            ACCUSE | i know what you are dan
            THANKS | thanks
            THANKS | ty dan
            THANKS | thank you so much
            THANKS | good job
            SORRY | sorry
            SORRY | my bad
            SORRY | sorry i didnt mean to hit you
            HELLO | hi
            HELLO | heyyy
            HELLO | hello everyone
            HELLO | hey dan
            HELLO | how are you
            STOP | stop
            STOP | stop mining
            STOP | dont attack him
            STOP | ok stop that
            STOP | nevermind
            YES | yes
            YES | im sure
            NO | no
            NO | just kidding
            INSULT | you're useless
            INSULT | shut up dan
            NOTHING | i got some iron yesterday
            NOTHING | the zombie almost killed me
            NOTHING | this place is creepy
            NOTHING | i think i will mine some iron later
            NOTHING | my house is on fire
            NOTHING | i found a diamond
            NOTHING | asdfgh
            NOTHING | minecraft is fun
            NOTHING | he took my sword and ran home
            NOTHING | that was a good fight
            NOTHING | dont eat that
            NOTHING | i like your hat
            NOTHING | there's so much fog today
            """;

    /** The same again, written after the rules were made to fit the first lot, so it says how they do on lines they've never met. */
    private static final String MORE = """
            FOLLOW | yo dan come along
            FOLLOW | walk with me wren
            FOLLOW | lets go this way
            FOLLOW | keep up fog
            FOLLOW | flolow me everyone
            WAIT | you guys wait outside
            WAIT | stand still
            WAIT | dan stay there ok
            WAIT | wait for me here
            WAIT | dont come with me
            COME | come over here quick
            COME | plz help me
            COME | fog i need you
            COME | hellp
            COME | get back here
            MINE IRON | mine that iron
            MINE COAL | i need coal can you get some
            MINE DIAMOND | dan go find some dimonds
            MINE WOOD | get wood
            MINE WOOD | wren can you get me 20 logs
            MINE STONE | dig some stone for me
            MINE ORE | lets go mining
            MINE ORE | keep mining
            MINE ORE | get some ores
            MINE COPPER | grab that copper
            FIGHT | attack!!
            FIGHT | kill the spider
            FIGHT | dan help me kill this thing
            FIGHT | theres a creeper kill it
            FIGHT | protect me guys
            RETREAT | everyone run
            RETREAT | get away from him
            RETREAT | back off dan
            HOME | lets go back home
            HOME | go to the base and wait
            GIVE | give me the iron you got
            GIVE | pass me some torches
            GIVE | wren drop everything
            GIVE | hand me your pickaxe
            TAKE | here take this
            TAKE | have this bread
            SHOW | show inventory
            SHOW | can i see your bag
            EAT | go get some food
            HUNGRY | you hungry?
            WHERE_HE_IS | is the miner close
            WHERE_HE_IS | do you see the miner anywhere
            WHERE_HE_IS | did he leave
            ASK WAY | how do we get home
            ASK WAY | wheres my house
            ASK WAY | what way do we go
            ASK BAG | did you find any iron
            ASK BAG | what have you got
            ASK DAY | whats the day
            ASK WANTS | why is he chasing me
            ASK WANTS | how can i beat the miner
            ASK CLOSE | is the monster waking up
            ASK CLOSE | will it wake up soon
            ASK TAKEN | did he take my sword
            ASK TAKEN | what did i lose
            ASK MET | how long have you been playing
            ACCUSE | i dont think you are wren
            ACCUSE | dan isnt real
            ACCUSE | youre an imposter fog
            THANKS | thanks for the help
            THANKS | nice job wren
            SORRY | oops sorry dan
            HELLO | hi guys
            HELLO | whats up
            STOP | dan stop it
            STOP | stop attacking
            YES | yeah im sure
            NO | nah im joking
            INSULT | you are so dumb
            NOTHING | we got attacked by zombies last night
            NOTHING | im going to bed
            NOTHING | the iron farm broke
            NOTHING | i hate this game
            NOTHING | what a nice house
            NOTHING | lol
            NOTHING | wow
            NOTHING | this pickaxe is bad
            NOTHING | i was following a cow
            NOTHING | do you like pizza
            NOTHING | its raining again
            """;

    @Test
    void understandsWhatPeopleType() {
        score("the first lot", PHRASES);
        score("the second lot", MORE);
    }

    private static void score(String name, String phrases) {
        List<String> wrong = new ArrayList<>();
        int all = 0, acted = 0;
        for (String line : phrases.lines().toList()) {
            String[] parts = line.split(" \\| ");
            Hearing.Heard heard = Hearing.hear(parts[1]);
            String got = heard.says() + (heard.ask() != null ? " " + heard.ask() : heard.want() != null ? " " + heard.want() : "");
            all++;
            if (got.equals(parts[0])) continue;
            wrong.add(parts[1] + ": " + got + ", not " + parts[0]);
            if (heard.says() != Says.NOTHING) acted++;
        }
        System.out.println("[dontwakeit-test] " + name + ": understood " + (all - wrong.size()) + " of " + all + "; took " + acted + " for something else:\n  " + String.join("\n  ", wrong));
        assertTrue(wrong.size() <= all / 20, wrong.size() + " of " + all + " wrong: " + wrong);
    }

    @Test
    void knowsWhoItsTo() {
        assertEquals(0, Hearing.hear("dan follow me").who());
        assertEquals(1, Hearing.hear("wait here wrenlet").who());
        assertEquals(1, Hearing.hear("hey wren come here").who());
        assertEquals(2, Hearing.hear("fog, get me some iron").who());
        assertEquals(2, Hearing.hear("old man fog go home").who());
        assertEquals(0, Hearing.hear("biscuit dan what day is it").who());
        assertEquals(-1, Hearing.hear("follow me").who());
        assertTrue(Hearing.hear("everyone follow me").all());
        assertEquals(0, Hearing.hear("i think dan is fake").who());
        assertEquals(10, Hearing.hear("go mine 10 iron").amount());
        assertEquals(64, Hearing.hear("get me a stack of stone").amount());
        assertTrue(Hearing.hear("give me everything").gear() && !Hearing.hear("give me your stuff").gear());
    }
}
