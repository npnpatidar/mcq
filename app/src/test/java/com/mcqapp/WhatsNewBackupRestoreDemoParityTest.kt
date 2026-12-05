package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the backup & restore what's-new demo scene
 * (id: backup_restore).
 *
 * The scene redraws the backup/restore confirmation out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on the real backup/restore strings and guardrails the
 * settings UI uses. The string files are also checked for one-for-one en/hi key
 * parity so the demo never ships a missing translation.
 */
class WhatsNewBackupRestoreDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/BackupRestoreDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealBackupRestoreGuardrailCopy() {
        val scene = source()
        // The restore confirmation is the real one: title/confirm copy, the
        // manifest and current-library counts, the settings note, and the two
        // guardrail actions (back up first, replace everything).
        assertTrue("the scene must use the restore title", scene.contains("R.string.restore_backup"))
        assertTrue("the scene must show the restore confirmation copy", scene.contains("R.string.restore_backup_confirm"))
        assertTrue("the scene must show the backup file name", scene.contains("R.string.data_honesty_restore_file"))
        assertTrue("the scene must show the backup manifest counts", scene.contains("R.string.data_honesty_restore_manifest"))
        assertTrue("the scene must show the current library counts", scene.contains("R.string.data_honesty_restore_current"))
        assertTrue("the scene must show the settings-apply note", scene.contains("R.string.data_honesty_restore_settings_note"))
        assertTrue("the scene must offer back up current library first", scene.contains("R.string.data_honesty_restore_backup_first"))
        assertTrue("the scene must show the replace-everything action", scene.contains("R.string.restore_replace_everything"))
    }

    @Test
    fun theSceneShowsGuardrailsWithoutPerformingARestore() {
        val scene = source()
        // The demo explains the guardrails only; it must never perform or
        // trigger the destructive restore, and it must not open pickers/sheets.
        assertFalse("the scene must not call restoreBackup", scene.contains("restoreBackup"))
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not open a document picker", scene.contains("OpenDocument"))
        assertFalse("the scene must not create a document", scene.contains("CreateDocument"))
    }

    @Test
    fun theSceneEndsOnTheGuardrailDialog() {
        val scene = source()
        // The final frame is the explanatory frame: confirmation dialog open,
        // finger hidden, and no destructive action taken.
        assertTrue("final frame must open the confirmation dialog", scene.contains("dialogOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the scene must render the back-up-first guardrail", scene.contains("R.string.data_honesty_restore_backup_first"))
        assertTrue("the scene must render the manifest counts", scene.contains("R.string.data_honesty_restore_manifest"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_backup_restore.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_backup_restore_hi.xml")
        val expected = setOf(
            "demo_backup_restore_title",
            "demo_backup_restore_body",
            "demo_backup_restore_demo_description",
            "demo_backup_restore_sample_file",
            "demo_backup_restore_sample_date"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
