/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlainInstrumentedTest {
    @Test
    fun instrumentationCanRun() {
        val ctx = InstrumentationRegistry.getInstrumentation().context
        assertTrue(ctx.packageName.startsWith("com.globalsdr"))
    }
}
