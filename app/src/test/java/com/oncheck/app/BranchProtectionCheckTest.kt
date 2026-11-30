package com.oncheck.app

import org.junit.Assert.fail
import org.junit.Test

class BranchProtectionCheckTest {
    @Test
    fun `fails on purpose to check the required status check`() {
        fail("PR de brincadeira: a proteção da main deve bloquear o merge")
    }
}
