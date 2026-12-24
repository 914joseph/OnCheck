package com.oncheck.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.oncheck.app.domain.model.ExpenseCategory

@Database(
    entities = [
        ExpenseEntity::class,
        CategoryEntity::class,
        ExpenseItemEntity::class,
        NotificationEntity::class,
        FamilyEntity::class,
        FamilyMemberEntity::class,
        FamilyInviteEntity::class,
        SharedExpenseEntity::class,
        SharedExpenseCycleEntity::class,
        ShareEntity::class,
        PaymentEntity::class,
        SharedExpenseRecorderEntity::class,
        ExpenseShareLinkEntity::class,
        EventSeriesEntity::class,
        EventEditionEntity::class,
        EventStageEntity::class,
        EventLimitEntity::class,
        EventLinkEntity::class,
        EventContributionEntity::class,
        MonthlyCategoryLimitEntity::class,
    ],
    version = 15,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao

    abstract fun categoryDao(): CategoryDao

    abstract fun expenseItemDao(): ExpenseItemDao

    abstract fun notificationDao(): NotificationDao

    abstract fun familyDao(): FamilyDao

    abstract fun familyMemberDao(): FamilyMemberDao

    abstract fun familyInviteDao(): FamilyInviteDao

    abstract fun sharedExpenseDao(): SharedExpenseDao

    abstract fun sharedExpenseCycleDao(): SharedExpenseCycleDao

    abstract fun shareDao(): ShareDao

    abstract fun paymentDao(): PaymentDao

    abstract fun sharedExpenseRecorderDao(): SharedExpenseRecorderDao

    abstract fun expenseShareLinkDao(): ExpenseShareLinkDao

    abstract fun eventSeriesDao(): EventSeriesDao

    abstract fun eventEditionDao(): EventEditionDao

    abstract fun eventStageDao(): EventStageDao

    abstract fun eventLimitDao(): EventLimitDao

    abstract fun eventLinkDao(): EventLinkDao

    abstract fun eventContributionDao(): EventContributionDao

    abstract fun monthlyCategoryLimitDao(): MonthlyCategoryLimitDao

    companion object {
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS categories (
                            id TEXT NOT NULL PRIMARY KEY,
                            label TEXT NOT NULL,
                            isDefault INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    insertDefaultCategories(db)
                }
            }

        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS expenses_new (
                            id TEXT NOT NULL PRIMARY KEY,
                            merchantName TEXT NOT NULL,
                            amountCents INTEGER NOT NULL,
                            date INTEGER NOT NULL,
                            category TEXT NOT NULL,
                            notes TEXT
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        INSERT INTO expenses_new (id, merchantName, amountCents, date, category, notes)
                        SELECT lower(substr(h, 1, 8) || '-' || substr(h, 9, 4) || '-' || substr(h, 13, 4) || '-' ||
                                   substr(h, 17, 4) || '-' || substr(h, 21, 12)),
                               merchantName, CAST(ROUND(amount * 100) AS INTEGER), date, category, notes
                        FROM (SELECT *, hex(randomblob(16)) AS h FROM expenses)
                        """.trimIndent(),
                    )
                    db.execSQL("DROP TABLE expenses")
                    db.execSQL("ALTER TABLE expenses_new RENAME TO expenses")
                }
            }

        val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN ownerId TEXT")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN deletedAt INTEGER")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'LOCAL'")
                    db.execSQL("UPDATE expenses SET createdAt = date, updatedAt = date")
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_expenses_ownerId_updatedAt " +
                            "ON expenses (ownerId, updatedAt)",
                    )
                }
            }

        val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN receiptPhotoPath TEXT")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
                }
            }

        val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS expense_items (
                            id TEXT NOT NULL PRIMARY KEY,
                            expenseId TEXT NOT NULL,
                            name TEXT NOT NULL,
                            quantity TEXT NOT NULL,
                            unitPriceCents INTEGER NOT NULL,
                            position INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_expense_items_expenseId " +
                            "ON expense_items (expenseId)",
                    )
                }
            }

        val MIGRATION_6_7 =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN locationAddress TEXT")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN locationLatitude REAL")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN locationLongitude REAL")
                }
            }

        val MIGRATION_7_8 =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN purgedAt INTEGER")
                }
            }

        val MIGRATION_9_10 =
            object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `families` (
                            `id` TEXT NOT NULL,
                            `name` TEXT NOT NULL,
                            `photoPath` TEXT,
                            `creatorId` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent(),
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_families_creatorId` ON `families` (`creatorId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_families_updatedAt` ON `families` (`updatedAt`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `family_members` (
                            `id` TEXT NOT NULL,
                            `familyId` TEXT NOT NULL,
                            `userId` TEXT NOT NULL,
                            `role` TEXT NOT NULL,
                            `status` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`familyId`) REFERENCES `families`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_family_members_familyId_userId` " +
                            "ON `family_members` (`familyId`, `userId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_family_members_userId` ON `family_members` (`userId`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `family_invites` (
                            `id` TEXT NOT NULL,
                            `familyId` TEXT NOT NULL,
                            `code` TEXT NOT NULL,
                            `expiresAt` INTEGER NOT NULL,
                            `createdBy` TEXT NOT NULL,
                            `status` TEXT NOT NULL,
                            `acceptedBy` TEXT,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`familyId`) REFERENCES `families`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_family_invites_code` ON `family_invites` (`code`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_family_invites_familyId` ON `family_invites` (`familyId`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `shared_expenses` (
                            `id` TEXT NOT NULL,
                            `familyId` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `amountCents` INTEGER NOT NULL,
                            `recurrence` TEXT NOT NULL,
                            `dueDay` INTEGER,
                            `registrationMode` TEXT NOT NULL,
                            `recordingPermission` TEXT NOT NULL,
                            `splitMethod` TEXT NOT NULL,
                            `createdBy` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`familyId`) REFERENCES `families`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_shared_expenses_familyId` " +
                            "ON `shared_expenses` (`familyId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_shared_expenses_updatedAt` " +
                            "ON `shared_expenses` (`updatedAt`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `shared_expense_cycles` (
                            `id` TEXT NOT NULL,
                            `sharedExpenseId` TEXT NOT NULL,
                            `competenceYear` INTEGER NOT NULL,
                            `competenceMonth` INTEGER NOT NULL,
                            `dueAt` INTEGER NOT NULL,
                            `status` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`sharedExpenseId`) REFERENCES `shared_expenses`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS " +
                            "`index_shared_expense_cycles_sharedExpenseId_competenceYear_competenceMonth` " +
                            "ON `shared_expense_cycles` (`sharedExpenseId`, `competenceYear`, `competenceMonth`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `shares` (
                            `id` TEXT NOT NULL,
                            `cycleId` TEXT NOT NULL,
                            `memberId` TEXT NOT NULL,
                            `amountCents` INTEGER NOT NULL,
                            `status` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`cycleId`) REFERENCES `shared_expense_cycles`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`memberId`) REFERENCES `family_members`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_shares_cycleId_memberId` " +
                            "ON `shares` (`cycleId`, `memberId`)",
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_shares_memberId` ON `shares` (`memberId`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `payments` (
                            `id` TEXT NOT NULL,
                            `cycleId` TEXT NOT NULL,
                            `memberId` TEXT NOT NULL,
                            `amountCents` INTEGER NOT NULL,
                            `paidAt` INTEGER NOT NULL,
                            `receiptPhotoPath` TEXT,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`cycleId`) REFERENCES `shared_expense_cycles`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`memberId`) REFERENCES `family_members`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_cycleId` ON `payments` (`cycleId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_memberId` ON `payments` (`memberId`)")
                }
            }

        val MIGRATION_14_15 =
            object : Migration(14, 15) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `monthly_category_limits` (
                            `id` TEXT NOT NULL,
                            `categoryId` TEXT NOT NULL,
                            `amountCents` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_monthly_category_limits_categoryId` " +
                            "ON `monthly_category_limits` (`categoryId`)",
                    )
                }
            }

        val MIGRATION_13_14 =
            object : Migration(13, 14) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `event_series` (
                            `id` TEXT NOT NULL,
                            `name` TEXT NOT NULL,
                            `scope` TEXT NOT NULL,
                            `familyId` TEXT,
                            `recurrence` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`familyId`) REFERENCES `families`(`id`)
                                ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_series_familyId` ON `event_series` (`familyId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_series_updatedAt` ON `event_series` (`updatedAt`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `event_editions` (
                            `id` TEXT NOT NULL,
                            `seriesId` TEXT NOT NULL,
                            `startsAt` INTEGER NOT NULL,
                            `endsAt` INTEGER NOT NULL,
                            `status` TEXT NOT NULL,
                            `frozenPlannedCents` INTEGER,
                            `frozenRaisedCents` INTEGER,
                            `frozenSpentCents` INTEGER,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`seriesId`) REFERENCES `event_series`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_editions_seriesId` ON `event_editions` (`seriesId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_editions_updatedAt` ON `event_editions` (`updatedAt`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `event_stages` (
                            `id` TEXT NOT NULL,
                            `editionId` TEXT NOT NULL,
                            `name` TEXT NOT NULL,
                            `plannedAmountCents` INTEGER NOT NULL,
                            `dueAt` INTEGER NOT NULL,
                            `status` TEXT NOT NULL,
                            `sharedExpenseId` TEXT,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`editionId`) REFERENCES `event_editions`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`sharedExpenseId`) REFERENCES `shared_expenses`(`id`)
                                ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_stages_editionId` ON `event_stages` (`editionId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_stages_sharedExpenseId` " +
                            "ON `event_stages` (`sharedExpenseId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_stages_updatedAt` ON `event_stages` (`updatedAt`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `event_limits` (
                            `id` TEXT NOT NULL,
                            `editionId` TEXT NOT NULL,
                            `kind` TEXT NOT NULL,
                            `amountCents` INTEGER NOT NULL,
                            `categoryId` TEXT,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`editionId`) REFERENCES `event_editions`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_limits_editionId` ON `event_limits` (`editionId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_limits_updatedAt` ON `event_limits` (`updatedAt`)",
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_event_limits_editionId_kind_categoryId` " +
                            "ON `event_limits` (`editionId`, `kind`, `categoryId`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `event_links` (
                            `expenseId` TEXT NOT NULL,
                            `editionId` TEXT NOT NULL,
                            `stageId` TEXT,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`expenseId`),
                            FOREIGN KEY(`expenseId`) REFERENCES `expenses`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`editionId`) REFERENCES `event_editions`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`stageId`) REFERENCES `event_stages`(`id`)
                                ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_links_editionId` ON `event_links` (`editionId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_links_stageId` ON `event_links` (`stageId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_links_updatedAt` ON `event_links` (`updatedAt`)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `event_contributions` (
                            `id` TEXT NOT NULL,
                            `editionId` TEXT NOT NULL,
                            `amountCents` INTEGER NOT NULL,
                            `photoPath` TEXT,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`editionId`) REFERENCES `event_editions`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_contributions_editionId` " +
                            "ON `event_contributions` (`editionId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_event_contributions_updatedAt` " +
                            "ON `event_contributions` (`updatedAt`)",
                    )
                }
            }

        val MIGRATION_12_13 =
            object : Migration(12, 13) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `expense_share_links` (
                            `expenseId` TEXT NOT NULL,
                            `token` TEXT NOT NULL,
                            `expiresAt` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            PRIMARY KEY(`expenseId`),
                            FOREIGN KEY(`expenseId`) REFERENCES `expenses`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_expense_share_links_token` " +
                            "ON `expense_share_links` (`token`)",
                    )
                }
            }

        val MIGRATION_11_12 =
            object : Migration(11, 12) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE `shared_expenses` ADD COLUMN `recurrenceStatus` TEXT NOT NULL DEFAULT 'ACTIVE'",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `shared_expense_recorders` (
                            `id` TEXT NOT NULL,
                            `sharedExpenseId` TEXT NOT NULL,
                            `memberId` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            `updatedAt` INTEGER NOT NULL DEFAULT 0,
                            `deletedAt` INTEGER,
                            `syncStatus` TEXT NOT NULL DEFAULT 'LOCAL',
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`sharedExpenseId`) REFERENCES `shared_expenses`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`memberId`) REFERENCES `family_members`(`id`)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_shared_expense_recorders_sharedExpenseId_memberId` " +
                            "ON `shared_expense_recorders` (`sharedExpenseId`, `memberId`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_shared_expense_recorders_memberId` " +
                            "ON `shared_expense_recorders` (`memberId`)",
                    )
                }
            }

        val MIGRATION_10_11 =
            object : Migration(10, 11) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE `family_invites` ADD COLUMN `inviterName` TEXT NOT NULL DEFAULT ''",
                    )
                    db.execSQL("ALTER TABLE `notifications` ADD COLUMN `audienceUserId` TEXT")
                }
            }

        val MIGRATION_8_9 =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS notifications (
                            id TEXT NOT NULL PRIMARY KEY,
                            type TEXT NOT NULL,
                            title TEXT NOT NULL,
                            body TEXT NOT NULL,
                            readAt INTEGER,
                            createdAt INTEGER NOT NULL,
                            referenceType TEXT NOT NULL,
                            referenceId TEXT,
                            eventKey TEXT NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS index_notifications_eventKey " +
                            "ON notifications (eventKey)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_notifications_createdAt " +
                            "ON notifications (createdAt)",
                    )
                }
            }

        val CALLBACK =
            object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    insertDefaultCategories(db)
                }
            }

        private fun insertDefaultCategories(db: SupportSQLiteDatabase) {
            ExpenseCategory.DEFAULT_CATEGORIES.forEach { category ->
                db.execSQL(
                    "INSERT OR IGNORE INTO categories (id, label, isDefault) VALUES (?, ?, 1)",
                    arrayOf(category.id, category.label),
                )
            }
        }
    }
}
