package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;

import net.benhocker.merrydeep.Merrydeep;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.impl.attachment.AttachmentRegistryImpl;

/**
 * Progress has to survive closing the whole game. This runs first, before any other test or world can load the class
 * that knows how to read it: what a world has saved under a name nobody has registered yet is thrown away.
 */
public class SaveClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        for (String name : new String[] {"show", "return", "last_scare"}) {
            check(AttachmentRegistryImpl.get(Merrydeep.id(name)) != null, name + " should be known before the first world opens");
        }
        log("SaveClientTest finished");
    }
}
