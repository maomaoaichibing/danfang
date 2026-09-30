package com.example.calmmoment

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DebugNetworkSecurityTest {
    @Test
    fun debugBuildPermitsAdbReverseLoopbackForPhysicalMediaTesting() {
        assertTrue(
            "debug build must permit cleartext loopback used by adb reverse",
            NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("127.0.0.1"),
        )
    }

    @Test
    fun debugCleartextIsLimitedToExplicitLocalFixtureHosts() {
        val policy = NetworkSecurityPolicy.getInstance()

        assertTrue(policy.isCleartextTrafficPermitted("10.0.2.2"))
        assertTrue(policy.isCleartextTrafficPermitted("127.0.0.1"))
        assertFalse(policy.isCleartextTrafficPermitted("example.com"))
    }
}
