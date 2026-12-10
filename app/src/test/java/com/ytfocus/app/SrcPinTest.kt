package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test

class SrcPinTest {
    @get:org.junit.Rule val testTimeout = TestTimeoutRule()
    @Test fun commentsGoWhitespaceGoStringsStay() {
        assertEquals("a=b;c=\"x//y/*z*/\";", SrcPin.flat("a = /* in the middle */ b; // tail\n c = \"x//y /* z */\";"))
    }
    @Test fun aCommentThatRepeatsTheTokenDoesNotCount() = assertFalse(SrcPin.flat("/* foo(bar) */ baz()").contains("foo(bar)"))
    @Test fun aCommentBetweenPinnedTokensDoesNotBreakThem() = assertTrue(SrcPin.flat("try { val ipi = /* why */ parse(buf)").contains("try{valipi=parse(buf)"))
    @Test fun nestedBlockCommentsAndCharLiterals() = assertEquals("x='\"'y", SrcPin.flat("x = '\"' /* a /* b */ c */ y"))
}
