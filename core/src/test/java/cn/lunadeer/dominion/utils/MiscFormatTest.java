package cn.lunadeer.dominion.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MiscFormatTest {

    @Test
    void placeholdersInsideArgumentsAreNotExpandedAgain() {
        assertEquals("{1} b", Misc.formatString("{0} {1}", "{1}", "b"));
    }

    @Test
    void missingArgumentsLeaveThePlaceholder() {
        assertEquals("{1}", Misc.formatString("{1}", "a"));
    }

    @Test
    void nullArgumentsUseTheExplicitMarker() {
        assertEquals("[null for formatString (args[0])]",
                Misc.formatString("{0}", (Object) null));
    }
}
