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
    fun theSectionListsEveryActionInTheCardCopy() {
        val scene = source()
        val body = File("src/main/res/values/strings_demo_backup_restore.xml").readText()
        // The real section holds six actions, and the scene now shows all of
        // them in the real order; the card copy names them too.
        val sceneActions = listOf(
            "R.string.export_all_data_json",
            "R.string.share_all_data",
            "R.string.backup_full",
            "R.string.share_backup",
            "R.string.restore_backup),",
            "R.string.export_logs"
        )
        val scenePositions = sceneActions.map { scene.indexOf(it) }
        assertTrue(
            "the scene must draw every section action: $sceneActions (positions $scenePositions)",
            scenePositions.all { it >= 0 }
        )
        assertTrue(
            "the scene actions must keep the real order Export all < Share all < Backup < Share backup < Restore < Export logs",
            scenePositions == scenePositions.sorted()
        )
        listOf(
            "Export all data",
            "Share all data",
            "Backup (zip)",
            "Share backup",
            "Restore backup",
            "Export logs"
        ).forEach { action ->
            assertTrue(
                "the card copy must name the section's action: $action",
                body.contains(action)
            )
        }
        assertTrue(
            "the scene must keep Backup (zip) and Restore backup as targets",
            scene.contains("R.string.backup_full") && scene.contains("R.string.restore_backup")
        )
        // Every section stays on screen, exactly as the real Settings lists
        // them, including the one that is open.
        assertTrue(
            "the What's new section header must always be drawn",
            scene.contains("R.string.whats_new_settings_label")
        )
        assertFalse(
            "the What's new section must not be hidden while the backup section is open",
            scene.contains("if (!sectionExpanded)")
        )
        // The real section's own card padding: a 16dp card with a 4dp header
        // row, and the title in the real titleSmall style.
        assertTrue(
            "the section card must use the real 16dp padding",
            scene.contains("Column(modifier = Modifier.padding(16.dp))")
        )
        assertTrue(
            "the section header row must use the real 4dp padding",
            scene.contains(".padding(vertical = 4.dp)")
        )
        // The Settings top bar is the real 64dp one.
        assertTrue(
            "the Settings top bar must use the 64dp TopAppBar height",
            scene.contains(".height(64.dp)")
        )
        assertFalse(
            "the Settings top bar must not stay a plain padded row",
            scene.contains(".padding(horizontal = 4.dp, vertical = 10.dp)")
        )
    }

    @Test
    fun theConfirmActionIsGatedOnTheManifestPreview() {
        val scene = source()
        // The real dialog shows "Measuring…" until the backup's manifest is
        // read, and keeps Replace everything disabled until then.
        assertTrue(
            "the dialog must show the real measuring line while the manifest is read",
            scene.contains("R.string.measuring")
        )
        assertTrue(
            "Replace everything must be disabled until the manifest is read",
            scene.contains("enabled = previewReady")
        )
        assertTrue(
            "the gated action must sit in the AlertDialog confirm slot",
            scene.indexOf("confirmButton = {") > 0 &&
                scene.indexOf("confirmButton = {") < scene.indexOf("enabled = previewReady")
        )
        assertTrue(
            "the script must read the manifest before the final frame",
            scene.contains("previewReady = true")
        )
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

    /**
     * Round 9: no tap may stay unanswered. The real Backup (zip) action opens
     * the system file picker (SettingsScreen.kt:325), and no scene shows a
     * system picker, so the finger must not tap it. The action stays on
     * screen as one of the section's real options.
     */
    @Test
    fun theFingerNeverTapsBackupToTheSystemPicker() {
        val scene = source()
        assertFalse(
            "the finger must not tap Backup (zip): the real picker is never shown",
            scene.contains("finger.moveTo(targets.center(TARGET_BACKUP))")
        )
        // Restore backup is the action the scene plays: its tap opens the
        // confirmation with the counts and the guardrails. Read from the
        // tap's own position: the final frame also opens the dialog.
        val restoreTap = scene.indexOf("finger.moveTo(targets.center(TARGET_RESTORE))")
        assertTrue(
            "the Restore backup tap must open the confirmation",
            scene.indexOf("dialogOpen = true", restoreTap) > restoreTap
        )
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

    /**
     * BR-1/BR-2/BR-3/BR-4/BR-5/BR-6/BR-7: the section starts expanded with
     * every real action (help text untruncated, storage and PDF switches
     * included) in a scrolling Settings page; Restore earns a picker beat
     * before the confirmation; and the confirmation is the real AlertDialog
     * with its slots in the real order. Each pin fails on the old scene.
     */
    @Test
    fun theExpandedSectionAndRealDialogSlotsMatch() {
        val scene = source()
        // Both drawn sections start expanded, as Settings opens them; the
        // old collapsed-then-tap-to-expand staging must not return.
        assertTrue(
            "the Appearance header must start expanded",
            scene.contains("expanded = true")
        )
        assertFalse(
            "the Backup section must not start collapsed behind a tap",
            scene.contains("sectionExpanded = false") || scene.contains("sectionExpanded = true")
        )
        // Unbounded help descriptions, as the real section draws them.
        assertFalse(
            "the backup/restore help text must not be truncated to two lines",
            scene.contains("maxLines = 2")
        )
        // The storage report and PDF switches are part of the section.
        assertTrue(
            "the section must show the storage report and PDF switches",
            scene.contains("R.string.storage") &&
                scene.contains("R.string.pdf_export") &&
                scene.contains("R.string.two_column_layout") &&
                scene.contains("R.string.refresh_answers_on_re_import") &&
                scene.contains("SwitchSettingRow(")
        )
        // The Settings page scrolls, and the script scrolls to Restore.
        assertTrue(
            "the Settings page must scroll in a DemoScroll viewport",
            scene.contains(".viewport(pageScroll)")
        )
        assertTrue(
            "the script must scroll to Restore backup before tapping it",
            scene.contains("pageScroll.scrollToTarget(targets, TARGET_RESTORE)")
        )
        // The confirmation is a real AlertDialog: confirm slot alone, then
        // the dismiss column with the guardrail over Cancel.
        assertTrue(
            "the confirmation must be a real AlertDialog",
            scene.contains("AlertDialog(")
        )
        assertTrue(
            "the confirm slot must precede the dismiss column",
            scene.indexOf("confirmButton = {") < scene.indexOf("dismissButton = {")
        )
        assertTrue(
            "the back-up-first guardrail must stack over Cancel in the dismiss slot",
            scene.indexOf("R.string.data_honesty_restore_backup_first") <
                scene.lastIndexOf("R.string.cancel")
        )
        assertFalse(
            "the old hand-laid-out guardrail alignment must not return",
            scene.contains("modifier = Modifier.align(Alignment.Start)")
        )
        // The excerpt is disclosed where the scene draws it.
        assertTrue(
            "the scene must disclose that it is a Settings excerpt",
            scene.contains("Excerpt of the real Settings screen")
        )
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
