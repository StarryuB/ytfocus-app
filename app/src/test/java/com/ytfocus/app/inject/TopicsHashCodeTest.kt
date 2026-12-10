package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** coverage-next-5: Topic.hashCode must follow the content-based equals (the id is metadata): two copies of the
    same topic with different ids are equal, so their hashes must be equal too. */
class TopicsHashCodeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun hashCode_followsContentEqualityAndIgnoresTheId() {
        val a = Topic(name = "music", show = true, enabled = true, keywords = listOf("song"), channels = listOf("c"), preset = "p", id = "id-1")
        val b = Topic(name = "music", show = true, enabled = true, keywords = listOf("song"), channels = listOf("c"), preset = "p", id = "id-2")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertEquals(a.hashCode(), a.hashCode()) // stable
        assertFalse(a == a.copy(keywords = listOf("other")))
        assertFalse(a == a.copy(preset = ""))
    }
}
