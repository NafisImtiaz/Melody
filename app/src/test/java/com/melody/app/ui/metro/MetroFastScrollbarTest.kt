package com.melody.app.ui.metro

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MetroFastScrollbarTest {

    @Test
    fun collectionScrollbarPosition_fromKeyResolvesKnownAndDefaultsToRight() {
        assertThat(CollectionScrollbarPosition.fromKey("right"))
            .isEqualTo(CollectionScrollbarPosition.RIGHT)
        assertThat(CollectionScrollbarPosition.fromKey("left"))
            .isEqualTo(CollectionScrollbarPosition.LEFT)
        assertThat(CollectionScrollbarPosition.fromKey("bottom"))
            .isEqualTo(CollectionScrollbarPosition.BOTTOM)
        assertThat(CollectionScrollbarPosition.fromKey("LEFT"))
            .isEqualTo(CollectionScrollbarPosition.LEFT)
        assertThat(CollectionScrollbarPosition.fromKey("unknown"))
            .isEqualTo(CollectionScrollbarPosition.RIGHT)
        assertThat(CollectionScrollbarPosition.fromKey(null))
            .isEqualTo(CollectionScrollbarPosition.RIGHT)
        assertThat(CollectionScrollbarPosition.entries).containsExactly(
            CollectionScrollbarPosition.RIGHT,
            CollectionScrollbarPosition.LEFT,
            CollectionScrollbarPosition.BOTTOM
        ).inOrder()
    }
}
