package de.omegazirkel.risingworld.gps;

import static org.junit.Assert.*;
import java.util.HashMap;
import org.junit.Test;

public class TeleportConfirmationTest {
    @Test public void onlyOneCurrentYesCanProceed() {
        var pending = new HashMap<Integer, Object>();
        Object ticket = new Object();
        pending.put(1, ticket);
        assertFalse(TeleportConfirmation.consume(pending, 2, ticket, 0));
        assertFalse(TeleportConfirmation.consume(pending, 1, new Object(), 0));
        assertTrue(TeleportConfirmation.consume(pending, 1, ticket, 0));
        assertFalse(TeleportConfirmation.consume(pending, 1, ticket, 0));
    }

    @Test public void noDismissalAndUnexpectedAnswersInvalidateTheRequest() {
        var pending = new HashMap<Integer, Object>();
        for (Integer answer : new Integer[]{1, null, -1, 2}) {
            Object ticket = new Object();
            pending.put(1, ticket);
            assertFalse(TeleportConfirmation.consume(pending, 1, ticket, answer));
            assertFalse(TeleportConfirmation.consume(pending, 1, ticket, 0));
        }
    }
}
