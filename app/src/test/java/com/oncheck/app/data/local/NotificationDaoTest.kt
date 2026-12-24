package com.oncheck.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: NotificationDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = database.notificationDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `insert lists newest first and counts only unread`() =
        runBlocking {
            dao.insert(entity("old", createdAt = 100, eventKey = "event-old"))
            dao.insert(entity("read", createdAt = 300, eventKey = "event-read").copy(readAt = 250))
            dao.insert(entity("new", createdAt = 200, eventKey = "event-new"))

            assertEquals(listOf("read", "new", "old"), dao.observeAll().first().map { it.id })
            assertEquals(2, dao.observeUnreadCount().first())
            assertEquals("event-new", dao.findByEventKey("event-new")?.eventKey)
        }

    @Test
    fun `markRead sets the first timestamp and leaves the other rows unread`() =
        runBlocking {
            dao.insert(entity("a", createdAt = 100, eventKey = "a"))
            dao.insert(entity("b", createdAt = 200, eventKey = "b"))

            dao.markRead("a", 500)
            dao.markRead("a", 900)

            assertEquals(500L, dao.findById("a")?.readAt)
            assertNull(dao.findById("b")?.readAt)
            assertEquals(1, dao.observeUnreadCount().first())
        }

    @Test
    fun `markAllRead marks every unread row and keeps previous timestamps`() =
        runBlocking {
            dao.insert(entity("read", createdAt = 100, eventKey = "read").copy(readAt = 50))
            dao.insert(entity("a", createdAt = 200, eventKey = "a"))
            dao.insert(entity("b", createdAt = 300, eventKey = "b"))

            dao.markAllRead(900)

            assertEquals(50L, dao.findById("read")?.readAt)
            assertEquals(900L, dao.findById("a")?.readAt)
            assertEquals(900L, dao.findById("b")?.readAt)
            assertEquals(0, dao.observeUnreadCount().first())
        }

    @Test
    fun `remove deletes one row and clearAll empties the table`() =
        runBlocking {
            dao.insert(entity("a", createdAt = 100, eventKey = "a"))
            dao.insert(entity("b", createdAt = 200, eventKey = "b"))

            dao.deleteById("a")

            assertEquals(listOf("b"), dao.observeAll().first().map { it.id })
            assertEquals(1, dao.observeUnreadCount().first())

            dao.clearAll()

            assertTrue(dao.observeAll().first().isEmpty())
            assertEquals(0, dao.observeUnreadCount().first())
        }

    @Test
    fun `inserting the same event key keeps the first row`() =
        runBlocking {
            val firstId = dao.insert(entity("first", createdAt = 100, eventKey = "same-event"))
            val secondId = dao.insert(entity("second", createdAt = 200, eventKey = "same-event"))

            assertNotNull(firstId)
            assertEquals(-1L, secondId)
            assertEquals(listOf("first"), dao.observeAll().first().map { it.id })
        }

    @Test
    fun `visible queries keep a null audience and hide another account`() =
        runBlocking {
            dao.insert(entity("public", createdAt = 100, eventKey = "public"))
            dao.insert(entity("mine", createdAt = 200, eventKey = "mine").copy(audienceUserId = "user-1"))
            dao.insert(entity("other", createdAt = 300, eventKey = "other").copy(audienceUserId = "user-2"))
            dao.insert(
                entity("read-other", createdAt = 400, eventKey = "read-other")
                    .copy(audienceUserId = "user-2", readAt = 50),
            )

            assertEquals(listOf("mine", "public"), dao.observeVisible("user-1").first().map { it.id })
            assertEquals(2, dao.observeUnreadCountVisible("user-1").first())

            dao.markAllReadVisible("user-1", 900)
            assertEquals(900L, dao.findById("public")?.readAt)
            assertEquals(900L, dao.findById("mine")?.readAt)
            assertNull(dao.findById("other")?.readAt)

            dao.clearVisible("user-1")
            assertEquals(listOf("read-other", "other"), dao.observeAll().first().map { it.id })
        }

    @Test
    fun `deleteByEventKey removes only the matching event`() =
        runBlocking {
            dao.insert(entity("a", createdAt = 100, eventKey = "event-a"))
            dao.insert(entity("b", createdAt = 200, eventKey = "event-b"))

            dao.deleteByEventKey("event-a")

            assertEquals(listOf("b"), dao.observeAll().first().map { it.id })
        }

    private fun entity(
        id: String,
        createdAt: Long,
        eventKey: String,
    ) = NotificationEntity(
        id = id,
        type = NotificationType.DEADLINE,
        title = "Prazo $id",
        body = "Corpo $id",
        readAt = null,
        createdAt = createdAt,
        referenceType = NotificationReferenceType.EXPENSE,
        referenceId = "expense-$id",
        eventKey = eventKey,
    )
}
