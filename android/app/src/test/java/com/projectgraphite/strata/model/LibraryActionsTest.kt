package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.FakeServer
import com.projectgraphite.strata.core.FakeStorage
import com.projectgraphite.strata.core.Store
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryActionsTest {
    @Test
    fun `changes to files and folders go to the addresses the server has`() = runTest {
        val server = FakeServer()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val act = Actions(Store(FakeStorage(), server, this, dispatcher, work = dispatcher))
        val lease = DriveEntry("f1", "file", "Lease.pdf")
        val notice = async { act.store.notices.first() }
        runCurrent()
        act.createFolder("Papers", null, "")
        act.rename(lease, "Lease 2026.pdf", "")
        act.trash(lease, "")
        notice.await().onAction()
        advanceUntilIdle()
        assertEquals(
            listOf("POST /me/folders", "PATCH /me/drive/f1", "POST /me/drive/trash", "POST /me/drive/restore"),
            server.sent.filter { it.method != "GET" }.map { "${it.method} ${it.path}" },
        )
    }
}
