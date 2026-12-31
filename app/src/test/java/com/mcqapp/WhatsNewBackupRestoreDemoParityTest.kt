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
 * The scene redraws the grouped Backup & data section and the snapshot restore
 * picker/confirmation out of its own composables, and nothing structural pins
 * that redraw to what actually ships. These read the source instead and anchor
 * on the real grouped headings, actions and snapshot-dialog copy the settings
 * UI uses. The string files are also checked for one-for-one en/hi key and
 * format-specifier parity so the demo never ships a missing translation.
 */
class WhatsNewBackupRestoreDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/BackupRestoreDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    private fun stringValues(path: String): Map<String, String> =
        Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(File(path).readText())
            .associate { it.groupValues[1] to it.groupValues[2] }

    private fun formatSpecifiers(text: String): List<String> =
        Regex("""%(\d+\$)?[sd]""").findAll(text).map { it.value }.sorted().toList()

    /** First use of a resource, without matching longer names sharing its prefix. */
    private fun posOf(scene: String, name: String): Int =
        Regex("""R\.string\.${Regex.escape(name)}(?![A-Za-z0-9_])""")
            .find(scene)
            ?.range
            ?.first
            ?: -1

    @Test
    fun theSceneUsesTheRealSnapshotRestoreDialogCopy() {
        val scene = source()
        // The picker and confirmation are the real snapshot dialogs: picker
        // title, missing-library note and Close; confirmation title, the shared
        // wipe/settings copy, the manifest and current-library counts, and
        // Replace everything / Cancel.
        assertTrue("the scene must use the snapshot picker title", scene.contains("R.string.snapshot_restore_title"))
        assertTrue("the picker must show a missing-library row note", scene.contains("R.string.snapshot_list_missing_blob"))
        assertTrue("the picker must show its close action", scene.contains("R.string.close"))
        assertTrue("the scene must use the snapshot confirmation title", scene.contains("R.string.snapshot_restore_confirm_title"))
        assertTrue("the scene must show the restore confirmation copy", scene.contains("R.string.restore_backup_confirm"))
        assertTrue("the scene must show the snapshot manifest counts", scene.contains("R.string.data_honesty_restore_manifest"))
        assertTrue("the scene must show the current library counts", scene.contains("R.string.data_honesty_restore_current"))
        assertTrue("the scene must show the settings-apply note", scene.contains("R.string.data_honesty_restore_settings_note"))
        assertTrue("the scene must show the replace-everything action", scene.contains("R.string.restore_replace_everything"))
        assertTrue("the scene must show the cancel action", scene.contains("R.string.cancel"))
        listOf(
            "R.plurals.snapshot_count_papers",
            "R.plurals.snapshot_count_questions",
            "R.plurals.snapshot_count_reviews",
            "R.plurals.snapshot_count_attempts"
        ).forEach { plural ->
            assertTrue("the picker rows must use the real count plural $plural", scene.contains(plural))
        }
    }

    @Test
    fun theSectionListsTheThreeRealGroupsInOrder() {
        val scene = source()
        val body = File("src/main/res/values/strings_demo_backup_restore.xml").readText()
        // The real section now groups Automatic backup, Manual backup file and
        // Export and share, followed by storage and PDF export. The scene draws
        // every heading and action in that order; the old flat order and the
        // removed Data heading must not return.
        val ordered = listOf(
            "automatic_backup_title",
            "snapshot_backup_now",
            "snapshot_change_folder",
            "snapshot_remove_folder",
            "snapshot_restore_open",
            "manual_backup_title",
            "backup_full",
            "share_backup",
            "restore_backup",
            "export_share_title",
            "export_all_data_json",
            "share_all_data",
            "export_logs",
            "storage",
            "pdf_export"
        )
        val positions = ordered.map { posOf(scene, it) }
        assertTrue(
            "the scene must draw every group heading and action: $ordered (positions $positions)",
            positions.all { it >= 0 }
        )
        assertEquals(
            "the scene must keep the real grouped order $ordered (positions $positions)",
            positions.sorted(),
            positions
        )
        assertFalse(
            "the removed Data heading must not be drawn",
            Regex("""R\.string\.data(?![A-Za-z0-9_])""").containsMatchIn(scene)
        )
        // The group help copy is drawn too, matching the real section.
        listOf(
            "R.string.automatic_backup_help",
            "R.string.manual_backup_help",
            "R.string.export_share_help"
        ).forEach { help ->
            assertTrue("the scene must draw $help", scene.contains(help))
        }
        listOf(
            "Automatic backup",
            "Manual backup file",
            "Export and share",
            "Backup (zip)",
            "Share backup (zip)",
            "Restore backup",
            "Export all data (JSON)",
            "Share all data (JSON)",
            "Export Logs"
        ).forEach { label ->
            assertTrue(
                "the card copy must name the grouped section's label: $label",
                body.contains(label)
            )
        }
        assertTrue(
            "the scene must keep Backup (zip) and Restore backup as manual-group targets",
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
    fun theConfirmActionIsGatedOnTheSnapshotPreview() {
        val scene = source()
        // The real dialog shows "Measuring…" until the snapshot's counts are
        // read, and keeps Replace everything disabled until then.
        assertTrue(
            "the dialog must show the real measuring line while the preview is read",
            scene.contains("R.string.measuring")
        )
        assertTrue(
            "Replace everything must be disabled until the preview is read",
            scene.contains("enabled = previewReady")
        )
        val confirmSlot = scene.lastIndexOf("confirmButton = {")
        assertTrue(
            "the gated action must sit in the confirmation's AlertDialog confirm slot",
            confirmSlot > 0 &&
                confirmSlot < scene.indexOf("enabled = previewReady")
        )
        assertTrue(
            "the script must read the snapshot preview before the final frame",
            scene.contains("previewReady = true")
        )
    }

    @Test
    fun theSceneShowsGuardrailsWithoutPerformingARestore() {
        val scene = source()
        // The demo explains the guardrails only; it must never perform or
        // trigger the destructive restore, and it must not open pickers/sheets.
        assertFalse("the scene must not call restoreSnapshot", scene.contains("restoreSnapshot"))
        assertFalse("the scene must not call restoreBackup", scene.contains("restoreBackup"))
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not open a document picker", scene.contains("OpenDocument"))
        assertFalse("the scene must not create a document", scene.contains("CreateDocument"))
        assertFalse(
            "the scene must not take a real folder permission",
            scene.contains("takePersistableUriPermission")
        )
    }

    /**
     * Round 9: no tap may stay unanswered. The real Backup (zip) and Restore
     * backup actions open system file pickers (SettingsScreen.kt:335-339), and
     * no scene shows a system picker, so the finger must not tap them. The
     * scene plays the snapshot restore picker and confirmation instead: its
     * own taps open the picker and then the confirmation.
     */
    @Test
    fun theFingerNeverTapsBackupToTheSystemPicker() {
        val scene = source()
        assertFalse(
            "the finger must not tap Backup (zip): the real picker is never shown",
            scene.contains("finger.moveTo(targets.center(TARGET_BACKUP))")
        )
        assertFalse(
            "the finger must not tap Restore backup: the real picker is never shown",
            scene.contains("finger.moveTo(targets.center(TARGET_RESTORE))")
        )
        val snapshotTap = scene.indexOf("finger.moveTo(targets.center(TARGET_SNAPSHOT_RESTORE))")
        assertTrue("the scene must tap Restore from snapshot", snapshotTap > 0)
        assertTrue(
            "the snapshot restore tap must open the picker",
            scene.indexOf("pickerOpen = true", snapshotTap) > snapshotTap
        )
        val rowTap = scene.indexOf("finger.moveTo(targets.center(TARGET_SNAPSHOT_ROW))")
        assertTrue("the scene must tap the newest snapshot row", rowTap > snapshotTap)
        assertTrue(
            "tapping a snapshot row must open the confirmation",
            scene.indexOf("confirmOpen = true", rowTap) > rowTap
        )
    }

    @Test
    fun theSceneEndsOnTheConfirmationDialog() {
        val scene = source()
        // The final frame is the explanatory frame: confirmation dialog open,
        // finger hidden, and no destructive action taken.
        assertTrue("final frame must open the confirmation dialog", scene.contains("confirmOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the scene must render the confirmation title", scene.contains("R.string.snapshot_restore_confirm_title"))
        assertTrue("the scene must render the manifest counts", scene.contains("R.string.data_honesty_restore_manifest"))
        assertTrue("the scene must render the settings note", scene.contains("R.string.data_honesty_restore_settings_note"))
    }

    /**
     * BR-1/BR-2/BR-3/BR-4/BR-5/BR-6/BR-7: the section starts expanded with
     * every real group and action (help text untruncated, storage and PDF
     * switches included) in a scrolling Settings page; snapshot restore earns a
     * picker beat before the confirmation; and the confirmation is the real
     * AlertDialog with its slots in the real order. Each pin fails on the old
     * scene.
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
        // The Settings page scrolls, and the script scrolls to snapshot restore.
        assertTrue(
            "the Settings page must scroll in a DemoScroll viewport",
            scene.contains(".viewport(pageScroll)")
        )
        assertTrue(
            "the script must scroll to Restore from snapshot before tapping it",
            scene.contains("pageScroll.scrollToTarget(targets, TARGET_SNAPSHOT_RESTORE)")
        )
        // The confirmation is a real AlertDialog: confirm slot alone, then the
        // dismiss column over Cancel, with the confirm slot before dismiss.
        assertTrue(
            "the confirmation must be a real AlertDialog",
            scene.contains("AlertDialog(")
        )
        val confirmSlot = scene.lastIndexOf("confirmButton = {")
        val dismissSlot = scene.indexOf("dismissButton = {")
        assertTrue(
            "the confirm slot must precede the dismiss button",
            confirmSlot > 0 && dismissSlot > confirmSlot
        )
        assertTrue(
            "Cancel must sit in the dismiss slot",
            dismissSlot < scene.indexOf("R.string.cancel")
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
    fun theDemoStringsHaveOneToOneEnHiKeyAndSpecifierParity() {
        val enPath = "src/main/res/values/strings_demo_backup_restore.xml"
        val hiPath = "src/main/res/values-hi/strings_demo_backup_restore_hi.xml"
        val en = stringNames(enPath)
        val hi = stringNames(hiPath)
        val expected = setOf(
            "demo_backup_restore_title",
            "demo_backup_restore_body",
            "demo_backup_restore_demo_description",
            "demo_backup_restore_sample_folder",
            "demo_backup_restore_sample_date",
            "demo_backup_restore_sample_date_older"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        val enValues = stringValues(enPath)
        val hiValues = stringValues(hiPath)
        en.forEach { key ->
            assertEquals(
                "$key must keep the same format specifiers in Hindi",
                formatSpecifiers(enValues.getValue(key)),
                formatSpecifiers(hiValues.getValue(key))
            )
        }
    }
}
