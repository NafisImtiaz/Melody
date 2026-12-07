package com.melody.app.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppUpdateVersionTest {

    @Test
    fun isNewerVersion_handlesRequiredCoreAndHotfixCases() {
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-fix", "1.0.1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-fix2", "1.0.1-fix")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.2", "1.0.1-fix")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1", "1.0.1-fix")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("v1.0.1", "1.0.1")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1", "1.0.1-beta")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.10.0", "1.2.0")).isTrue()
    }

    @Test
    fun isNewerVersion_handlesTagPrefixesAndPostReleaseVariants() {
        assertThat(AppUpdateManager.isNewerVersion("V1.0.1-fix", "1.0.1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("V1.0.1", "1.0.1")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion(" v1.0.1-hotfix ", "1.0.1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-patch", "1.0.1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-rev2", "1.0.1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-hf1", "1.0.1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-fix10", "1.0.1-fix2")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-fix2", "1.0.1-fix10")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("v1.0.2-2", "1.0.2")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("v1.0.2-2", "1.0.2(2)")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("1.0.2-2", "1.0.2(2)")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("v1.0.2-2", "1.0.2 (2)")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("1.0.2(2)", "1.0.2")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("v1.0.2-3", "1.0.2(2)")).isTrue()
    }

    @Test
    fun isNewerVersion_ordersPrereleasesBelowFinalRelease() {
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-alpha", "1.0.1")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-rc1", "1.0.1")).isFalse()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-beta", "1.0.1-alpha")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-rc1", "1.0.1-beta2")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1", "1.0.1-rc1")).isTrue()
        assertThat(AppUpdateManager.isNewerVersion("1.0.1-fix", "1.0.1-rc1")).isTrue()
    }

    @Test
    fun formatChangelog_cleansMarkdownAndProvidesFallback() {
        assertThat(AppUpdateManager.formatChangelog("   \n  ")).isEqualTo("bug fixes and improvements")

        val raw = """
            ## What's Changed
            - **Warm resume fix** for home panorama
            * __MediaController__ startup hardening
            
            
            ### Notes
            1. Minor tweaks
        """.trimIndent()

        assertThat(AppUpdateManager.formatChangelog(raw)).isEqualTo(
            """
            What's Changed
            • Warm resume fix for home panorama
            • MediaController startup hardening

            Notes
            1. Minor tweaks
            """.trimIndent()
        )
    }
}
