package com.example

import com.example.data.LocalStudioStore
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalStudioStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun projectsScenesAndSubtitlesPersistAcrossRestarts() = runTest {
        val file = tmp.newFile("store.json").apply { delete() }
        val store = LocalStudioStore.openForTest(file)

        val created = store.createProject(StudioProject(name = "My Reel", bgMusicUri = "content://music")).getOrThrow()
        assertTrue(created.id.isNotBlank())

        store.updateProject(created.id, mapOf("status" to "ASSEMBLED", "currentStage" to 2L, "bgMusicUri" to null)).getOrThrow()
        store.replaceAllScenes(
            created.id,
            listOf(SceneClip(title = "Intro", endMs = 3000L), SceneClip(title = "Outro", startMs = 3000L, endMs = 6000L))
        ).getOrThrow()
        store.upsertSubtitle(created.id, SubtitleCue(text = "Hello", endMs = 1500L)).getOrThrow()

        val project = store.observeProjects("u").first().single()
        assertEquals("ASSEMBLED", project.status)
        assertEquals(2L, project.currentStage)
        assertEquals(2L, project.sceneCount)
        assertNull(project.bgMusicUri)
        assertNotNull(project.createdAt)

        // Simulate an app restart by opening a new store on the same file.
        val reopened = LocalStudioStore.openForTest(file)
        val reloaded = reopened.observeProjects("u").first().single()
        assertEquals("My Reel", reloaded.name)
        assertEquals("ASSEMBLED", reloaded.status)
        assertEquals(listOf("Intro", "Outro"), reopened.observeScenes("u", created.id).first().map { it.title })
        assertEquals("Hello", reopened.observeSubtitles("u", created.id).first().single().text)

        reopened.deleteProject(created.id).getOrThrow()
        assertTrue(reopened.observeProjects("u").first().isEmpty())
        assertTrue(reopened.observeScenes("u", created.id).first().isEmpty())
    }
}
