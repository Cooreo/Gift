package com.cooreo.gift.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateClientTest {
    @Test
    fun acceptsOnlyTheSiteReleaseFolderApk() {
        assertTrue(UpdateClient.isTrustedDownloadUrl("release/Gift.apk"))
        assertTrue(UpdateClient.isTrustedDownloadUrl("https://cooreo.github.io/Gift/release/Gift.apk"))
    }

    @Test
    fun rejectsOtherHostsPathsAndUriComponents() {
        listOf(
            "https://github.com/Cooreo/Gift/releases/latest/download/Gift.apk",
            "https://cooreo.github.io/Gift/release/other.apk",
            "https://cooreo.github.io:444/Gift/release/Gift.apk",
            "https://attacker@cooreo.github.io/Gift/release/Gift.apk",
            "https://cooreo.github.io/Gift/release/Gift.apk?redirect=https://example.com",
            "//attacker.example/Gift/release/Gift.apk",
        ).forEach { assertFalse("Should reject $it", UpdateClient.isTrustedDownloadUrl(it)) }
    }
}
