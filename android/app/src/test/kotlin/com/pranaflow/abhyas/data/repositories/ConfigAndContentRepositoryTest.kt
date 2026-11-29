package com.pranaflow.abhyas.data.repositories

import com.pranaflow.abhyas.data.store.InMemoryKeyValueStore
import com.pranaflow.abhyas.engine.config.SeedConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigAndContentRepositoryTest {

    @Test
    fun `ConfigRepository rejects unsafe remote config and supports validated rollback`() = runTest {
        val repo = ConfigRepository(InMemoryKeyValueStore())
        assertEquals("0.1.0", repo.getActiveConfig().configVersion)

        val validUpdate = SeedConfig.SEED_JSON.replace(""""config_version": "0.1.0"""", """"config_version": "0.2.0"""")
        val applyOk = repo.tryApplyRemoteConfig(validUpdate)
        assertTrue(applyOk.isValid)
        assertEquals("0.2.0", repo.getActiveConfig().configVersion)

        // Unsafe config (bahya > antar) must be rejected and leave active config untouched
        val unsafeUpdate = validUpdate.replace("[1, 2, 2, 0], [1, 3, 2, 0], [1, 4, 2, 0]", "[1, 2, 2, 5]")
        val applyBad = repo.tryApplyRemoteConfig(unsafeUpdate)
        assertFalse(applyBad.isValid)
        assertEquals("0.2.0", repo.getActiveConfig().configVersion)

        // Valid update 0.3.0 then rollback to 0.2.0
        val v3 = validUpdate.replace(""""config_version": "0.2.0"""", """"config_version": "0.3.0"""")
        assertTrue(repo.tryApplyRemoteConfig(v3).isValid)
        assertEquals("0.3.0", repo.getActiveConfig().configVersion)
        assertTrue(repo.rollbackToPreviousConfig())
        assertEquals("0.2.0", repo.getActiveConfig().configVersion)
    }

    @Test
    fun `ContentRepository enforces FR-CM-02 teacher_approved filter in pilot builds`() {
        val manifestJson = """
        {
          "version": "0.1.0",
          "items": [
            {"id": "mantra_om", "type": "mantra", "language": "sa", "tradition_tags": ["all"], "status": "placeholder", "content_path": "content/mantras/om.json"},
            {"id": "mantra_approved", "type": "mantra", "language": "sa", "tradition_tags": ["Shaiva"], "status": "teacher_approved", "reviewer": "Acharya", "content_path": "content/mantras/approved.json"}
          ]
        }
        """
        val assets = mapOf(
            "content/manifest.json" to manifestJson,
            "content/mantras/om.json" to """{"text":"[CONTENT PENDING – TEACHER REVIEW]"}""",
            "content/mantras/approved.json" to """{"text":"Approved content"}""",
        )

        val devRepo = ContentRepository(assetReader = { assets[it] }, pilotMode = false)
        assertEquals(2, devRepo.getAvailableItems("Shaiva").size)

        val pilotRepo = ContentRepository(assetReader = { assets[it] }, pilotMode = true)
        val pilotItems = pilotRepo.getAvailableItems("Shaiva")
        assertEquals(1, pilotItems.size)
        assertEquals("mantra_approved", pilotItems.first().id)

        // Attempting to read placeholder item in pilot mode yields placeholder guard
        val unapprovedEntry = devRepo.loadManifest().items.first()
        assertEquals("[CONTENT PENDING – TEACHER REVIEW]", pilotRepo.loadItemRaw(unapprovedEntry))
    }

    @Test
    fun `ContentRepository loadAvailableDocuments parses json and markdown items cleanly`() {
        val manifestJson = """
        {
          "version": "0.1.0",
          "items": [
            {"id": "mantra_om", "type": "mantra", "language": "sa", "tradition_tags": ["all"], "status": "placeholder", "content_path": "content/mantras/om.json"},
            {"id": "lesson_counting", "type": "lesson", "language": "en", "tradition_tags": ["all"], "status": "teacher_approved", "reviewer": "Acharya", "content_path": "content/lessons/counting_methods.md"},
            {"id": "instruction_kapalbhati", "type": "practice_instruction", "language": "en", "tradition_tags": ["all"], "status": "placeholder", "content_path": "content/instructions/kapalbhati.json"}
          ]
        }
        """
        val assets = mapOf(
            "content/manifest.json" to manifestJson,
            "content/mantras/om.json" to """{"title": "Om", "text": "[CONTENT PENDING - TEACHER REVIEW]"}""",
            "content/lessons/counting_methods.md" to "# Counting Methods\n\nMatra beat guidance.",
            "content/instructions/kapalbhati.json" to """{"practice": "kapalbhati", "instruction": "[CONTENT PENDING - TEACHER REVIEW]"}""",
        )

        val repo = ContentRepository(assetReader = { assets[it] }, pilotMode = false)
        val docs = repo.loadAvailableDocuments()
        assertEquals(3, docs.size)

        assertEquals("Om", docs[0].title)
        assertTrue(docs[0].isPendingReview)

        assertEquals("Counting Methods", docs[1].title)
        assertEquals("Matra beat guidance.", docs[1].body)
        assertFalse(docs[1].isPendingReview)

        assertEquals("Kapalbhati", docs[2].title)
        assertEquals("[CONTENT PENDING - TEACHER REVIEW]", docs[2].body)
        assertTrue(docs[2].isPendingReview)
    }

    @Test
    fun `ContentRepository parses multi-field teacher_approved json with steps and entries`() {
        val manifestJson = """
        {
          "version": "0.2.0",
          "items": [
            {"id": "instruction_kapalbhati", "type": "practice_instruction", "language": "en", "tradition_tags": ["all"], "status": "teacher_approved", "reviewer": "Acharya Review", "content_path": "content/instructions/kapalbhati.json"},
            {"id": "invocations_core", "type": "invocation", "language": "sa", "tradition_tags": ["all"], "status": "teacher_approved", "reviewer": "Acharya Review", "content_path": "content/mantras/invocations.json"}
          ]
        }
        """
        val assets = mapOf(
            "content/manifest.json" to manifestJson,
            "content/instructions/kapalbhati.json" to """{"practice":"kapalbhati","sanskrit":"कपालभाति","title":"Kapalbhati Kriya","instruction":"Exhale cleanly.","steps":["Sit tall.","Rest after round."]}""",
            "content/mantras/invocations.json" to """{"title":"Classical Invocations","entries":[{"name":"Shanti Path","sanskrit":"ॐ शान्तिः","transliteration":"Om Shantih","meaning":"Peace."}]}""",
        )

        val pilotRepo = ContentRepository(assetReader = { assets[it] }, pilotMode = true)
        val docs = pilotRepo.loadAvailableDocuments()
        assertEquals(2, docs.size)

        assertEquals("Kapalbhati Kriya", docs[0].title)
        assertFalse(docs[0].isPendingReview)
        assertTrue(docs[0].body.contains("कपालभाति"))
        assertTrue(docs[0].body.contains("1. Sit tall."))
        assertTrue(docs[0].body.contains("2. Rest after round."))

        assertEquals("Classical Invocations", docs[1].title)
        assertTrue(docs[1].body.contains("Shanti Path"))
        assertTrue(docs[1].body.contains("Om Shantih"))
    }

    @Test
    fun `bundled app assets content manifest loads 6 teacher_approved items with zero placeholders`() {
        val assetsRoot = listOf(
            java.io.File("src/main/assets"),
            java.io.File("android/app/src/main/assets"),
        ).first { it.isDirectory }

        val repo = ContentRepository(
            assetReader = { path ->
                val f = java.io.File(assetsRoot, path)
                if (f.isFile) f.readText() else null
            },
            pilotMode = true,
        )
        val docs = repo.loadAvailableDocuments()
        assertEquals(6, docs.size)
        assertTrue(docs.none { it.isPendingReview })
        assertTrue(docs.none { it.body.contains("CONTENT PENDING", ignoreCase = true) })
    }
}
