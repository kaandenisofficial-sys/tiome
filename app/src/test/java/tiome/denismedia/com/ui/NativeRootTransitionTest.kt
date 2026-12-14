package tiome.denismedia.com.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import tiome.denismedia.com.NativeRoot

class NativeRootTransitionTest {
    @Test fun everyReadyPageReplacesSplashWithoutAnExitWait() {
        NativeRoot.entries.filter { it != NativeRoot.Splash }.forEach { root ->
            val transition = nativeRootTransition(NativeRoot.Splash, root)
            assertEquals(root.name, EnterTransition.None, transition.targetContentEnter)
            assertEquals(root.name, ExitTransition.None, transition.initialContentExit)
        }
    }

    @Test fun bootstrapCanShowLoadingAgainWithoutKeepingTheOldPage() {
        NativeRoot.entries.forEach { root ->
            val transition = nativeRootTransition(root, NativeRoot.Splash)
            assertEquals(root.name, EnterTransition.None, transition.targetContentEnter)
            assertEquals(root.name, ExitTransition.None, transition.initialContentExit)
        }
    }

    @Test fun transitionsBetweenReadyPagesKeepTheirExistingAnimation() {
        val readyRoots = NativeRoot.entries.filter { it != NativeRoot.Splash }
        readyRoots.forEach { initial ->
            readyRoots.forEach { target ->
                val transition = nativeRootTransition(initial, target)
                assertNotEquals(EnterTransition.None, transition.targetContentEnter)
                assertNotEquals(ExitTransition.None, transition.initialContentExit)
            }
        }
    }
}
