package com.oncheck.app.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventStageStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventDaoTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `series edition stage limit link and contribution round trip`() =
        runBlocking {
            insertExpense("despesa-1")
            database.eventSeriesDao().insert(series())
            database.eventEditionDao().insert(edition())
            database.eventStageDao().insert(stage())
            database.eventLimitDao().insert(limit())
            database.eventLinkDao().insert(link())
            database.eventContributionDao().insert(contribution())

            assertEquals("Viagem", database.eventSeriesDao().findById("serie-1")?.name)
            assertEquals(EventScope.PESSOAL, database.eventSeriesDao().findById("serie-1")?.scope)
            assertNull(database.eventSeriesDao().findById("serie-1")?.familyId)
            assertEquals(EventEditionStatus.PLANEJANDO, database.eventEditionDao().findById("edicao-1")?.status)
            assertEquals(1500L, database.eventStageDao().findById("etapa-1")?.plannedAmountCents)
            assertEquals(EventLimitKind.TETO, database.eventLimitDao().findById("limite-1")?.kind)
            assertEquals("despesa-1", database.eventLinkDao().findByExpenseId("despesa-1")?.expenseId)
            assertEquals(800L, database.eventContributionDao().findById("aporte-1")?.amountCents)
        }

    @Test
    fun `the same expense cannot enter two editions`() =
        runBlocking {
            insertExpense("despesa-1")
            database.eventSeriesDao().insert(series())
            database.eventEditionDao().insert(edition())
            database.eventEditionDao().insert(edition(id = "edicao-2"))
            database.eventLinkDao().insert(link())

            assertThrows(SQLiteConstraintException::class.java) {
                runBlocking {
                    database.eventLinkDao().insert(link(editionId = "edicao-2"))
                }
            }
            assertEquals("edicao-1", database.eventLinkDao().findByExpenseId("despesa-1")?.editionId)
        }

    @Test
    fun `observePersonal hides deleted and family series and markDeleted leaves the list`() =
        runBlocking {
            database.familyDao().insert(
                FamilyEntity(id = "familia-1", name = "Casa", photoPath = null, creatorId = "user-1"),
            )
            database.eventSeriesDao().insert(series())
            database.eventSeriesDao().insert(series(id = "serie-apagada").copy(deletedAt = 4))
            database.eventSeriesDao().insert(
                series(id = "serie-familia").copy(scope = EventScope.FAMILIA, familyId = "familia-1"),
            )

            assertEquals(
                listOf("serie-1"),
                database
                    .eventSeriesDao()
                    .observePersonal()
                    .first()
                    .map { it.id },
            )

            database.eventSeriesDao().markDeleted("serie-1", 10)
            assertTrue(
                database
                    .eventSeriesDao()
                    .observePersonal()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `findLiveRemindable keeps only live personal unpaid stages of open editions`() =
        runBlocking {
            database.familyDao().insert(
                FamilyEntity(id = "familia-1", name = "Casa", photoPath = null, creatorId = "user-1"),
            )
            database.eventSeriesDao().insert(series())
            database.eventSeriesDao().insert(
                series(id = "serie-familia").copy(scope = EventScope.FAMILIA, familyId = "familia-1"),
            )
            database.eventEditionDao().insert(edition())
            database.eventEditionDao().insert(
                edition(id = "edicao-fechada").copy(status = EventEditionStatus.ENCERRADO),
            )
            database.eventEditionDao().insert(edition(id = "edicao-familia", seriesId = "serie-familia"))
            database.eventStageDao().insert(stage())
            database.eventStageDao().insert(stage(id = "etapa-paga").copy(status = EventStageStatus.PAGA))
            database.eventStageDao().insert(stage(id = "etapa-apagada").copy(deletedAt = 2))
            database.eventStageDao().insert(stage(id = "etapa-fechada", editionId = "edicao-fechada"))
            database.eventStageDao().insert(stage(id = "etapa-familia", editionId = "edicao-familia"))

            assertEquals(listOf("etapa-1"), database.eventStageDao().findLiveRemindable().map { it.id })
        }

    @Test
    fun `deleting the link keeps the expense`() =
        runBlocking {
            insertExpense("despesa-1")
            database.eventSeriesDao().insert(series())
            database.eventEditionDao().insert(edition())
            database.eventLinkDao().insert(link())

            database.eventLinkDao().deleteByEditionId("edicao-1")

            assertNull(database.eventLinkDao().findByExpenseId("despesa-1"))
            assertNotNull(database.expenseDao().findById("despesa-1"))
            assertEquals("Padaria", database.expenseDao().findById("despesa-1")?.merchantName)
        }

    private suspend fun insertExpense(id: String) {
        database.expenseDao().insert(
            ExpenseEntity(
                id = id,
                merchantName = "Padaria",
                amountCents = 1250,
                date = 1L,
                categoryId = "ALIMENTACAO",
                notes = null,
            ),
        )
    }

    private fun series(id: String = "serie-1") =
        EventSeriesEntity(
            id = id,
            name = "Viagem",
            scope = EventScope.PESSOAL,
            familyId = null,
            recurrence = EventRecurrence.UNICA,
        )

    private fun edition(
        id: String = "edicao-1",
        seriesId: String = "serie-1",
    ) = EventEditionEntity(
        id = id,
        seriesId = seriesId,
        startsAt = 1L,
        endsAt = 2L,
        status = EventEditionStatus.PLANEJANDO,
    )

    private fun stage(
        id: String = "etapa-1",
        editionId: String = "edicao-1",
    ) = EventStageEntity(
        id = id,
        editionId = editionId,
        name = "Hotel",
        plannedAmountCents = 1500,
        dueAt = 1L,
        status = EventStageStatus.PLANEJADA,
    )

    private fun limit() =
        EventLimitEntity(
            id = "limite-1",
            editionId = "edicao-1",
            kind = EventLimitKind.TETO,
            amountCents = 2000,
        )

    private fun link(editionId: String = "edicao-1") =
        EventLinkEntity(
            expenseId = "despesa-1",
            editionId = editionId,
        )

    private fun contribution() =
        EventContributionEntity(
            id = "aporte-1",
            editionId = "edicao-1",
            amountCents = 800,
        )
}
