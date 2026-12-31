package com.example

import com.example.core.AppRoute
import com.example.core.AspectRatioPreset
import com.example.core.ProjectModel
import com.example.core.ProjectSortMode
import com.example.core.ProjectSummary
import com.example.core.ProjectType
import com.example.core.ResolutionPreset
import com.example.core.WorkspaceMode
import com.example.data.ProjectRepository
import com.example.ui.StudioUiState
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLibraryAndRoutingTest {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun initialLaunchState_opensSplashWithoutActiveProject() {
        val state = StudioUiState()
        assertEquals(AppRoute.SPLASH, state.appRoute)
        assertFalse(state.hasActiveProject)
        assertFalse(state.isCreatingProject)
        assertFalse(state.isOpeningProject)
    }

    @Test
    fun projectType_routesToExpectedWorkspaceAndDefaults() {
        assertEquals(WorkspaceMode.EDIT, ProjectType.VIDEO_EDIT.defaultWorkspace)
        assertEquals(AspectRatioPreset.RATIO_16_9, ProjectType.VIDEO_EDIT.defaultAspect)
        assertEquals(30, ProjectType.VIDEO_EDIT.defaultFps)

        assertEquals(WorkspaceMode.NODES, ProjectType.VFX_COMPOSITING.defaultWorkspace)
        assertEquals(24, ProjectType.VFX_COMPOSITING.defaultFps)

        assertEquals(WorkspaceMode.CGI_3D, ProjectType.CGI_3D.defaultWorkspace)
        assertEquals(24, ProjectType.CGI_3D.defaultFps)

        assertEquals(WorkspaceMode.GRADE, ProjectType.FILM_CINEMATIC.defaultWorkspace)
        assertEquals(24, ProjectType.FILM_CINEMATIC.defaultFps)

        assertEquals(WorkspaceMode.EDIT, ProjectType.IMAGE_EDIT.defaultWorkspace)
        assertEquals(AspectRatioPreset.RATIO_1_1, ProjectType.IMAGE_EDIT.defaultAspect)

        assertEquals(WorkspaceMode.EDIT, ProjectType.CUSTOM.defaultWorkspace)
    }

    @Test
    fun computeDimensions_producesEvenDimensionsAcrossAllRatiosAndResolutions() {
        val expectations = listOf(
            Triple(AspectRatioPreset.RATIO_16_9, ResolutionPreset.HD_720, 1280 to 720),
            Triple(AspectRatioPreset.RATIO_16_9, ResolutionPreset.FHD_1080, 1920 to 1080),
            Triple(AspectRatioPreset.RATIO_16_9, ResolutionPreset.UHD_4K, 3840 to 2160),
            Triple(AspectRatioPreset.RATIO_9_16, ResolutionPreset.FHD_1080, 1080 to 1920),
            Triple(AspectRatioPreset.RATIO_1_1, ResolutionPreset.FHD_1080, 1920 to 1920),
            Triple(AspectRatioPreset.RATIO_4_3, ResolutionPreset.FHD_1080, 1920 to 1440),
        )
        for ((ratio, res, expected) in expectations) {
            val actual = ProjectRepository.computeDimensions(ratio, res)
            assertEquals("Expected $expected for $ratio $res", expected, actual)
            assertEquals("Width must be even for $ratio $res", 0, actual.first % 2)
            assertEquals("Height must be even for $ratio $res", 0, actual.second % 2)
        }
    }

    @Test
    fun formatFileSize_formatsZeroBytesKbAndMb() {
        assertEquals("—", ProjectRepository.formatFileSize(0L))
        assertEquals("—", ProjectRepository.formatFileSize(-10L))
        assertEquals("512 B", ProjectRepository.formatFileSize(512L))
        assertEquals("4 KB", ProjectRepository.formatFileSize(4096L))
        assertTrue(ProjectRepository.formatFileSize(2L * 1024L * 1024L + 512L * 1024L).endsWith(" MB"))
    }

    @Test
    fun legacyProjectJsonWithoutTypeOrThumbnail_deserializesWithDefaults() {
        val legacyJson = """
            {
              "id": "legacy-01",
              "name": "Legacy Cut",
              "createdAtMs": 1700000000000,
              "updatedAtMs": 1700000001000
            }
        """.trimIndent()
        val parsed = moshi.adapter(ProjectModel::class.java).fromJson(legacyJson)
        assertEquals("legacy-01", parsed?.id)
        assertEquals("Legacy Cut", parsed?.name)
        assertEquals(ProjectType.VIDEO_EDIT, parsed?.projectType)
        assertNull(parsed?.thumbnailPath)
    }

    @Test
    fun projectSortModes_sortLibrarySummariesDeterministically() {
        val p1 = ProjectSummary("1", "Bravo", 200L, 1920, 1080, 30, "16:9", 1, 1, false, ProjectType.VIDEO_EDIT, 5000L, 1024L)
        val p2 = ProjectSummary("2", "Alpha", 300L, 1920, 1080, 24, "16:9", 2, 2, true, ProjectType.CGI_3D, 15000L, 4096L)
        val p3 = ProjectSummary("3", "Charlie", 100L, 1080, 1080, 30, "1:1", 1, 0, false, ProjectType.IMAGE_EDIT, 0L, 512L)
        val list = listOf(p1, p2, p3)

        assertEquals(listOf("2", "1", "3"), list.sortedByDescending { it.updatedAtMs }.map { it.id })
        assertEquals(listOf("2", "1", "3"), list.sortedBy { it.name.lowercase() }.map { it.id })
        assertEquals(listOf("2", "1", "3"), list.sortedByDescending { it.durationMs }.map { it.id })
        assertEquals(listOf("2", "1", "3"), list.sortedByDescending { it.fileSizeBytes }.map { it.id })
        assertEquals(5, ProjectSortMode.entries.size)
    }
}
