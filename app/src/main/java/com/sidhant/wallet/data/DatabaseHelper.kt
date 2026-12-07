package com.sidhant.wallet.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.util.PathSafety
import org.json.JSONObject
import java.io.File

class DatabaseHelper(private val context: Context, private val crypto: CryptoManager) :
    SQLiteOpenHelper(context, "wallet_database.db", null, 3) {

    init {
        if (crypto.isUnlocked()) {
            migrateFromFlutterIfNeeded()
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.rawQuery("PRAGMA secure_delete = ON", null).use { }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS wallets (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                number TEXT NOT NULL,
                expiry TEXT NOT NULL,
                network TEXT,
                issuer TEXT,
                customFields TEXT,
                spends TEXT,
                rewards TEXT,
                annualFeeWaiver TEXT,
                maxlimit TEXT,
                cardtype TEXT,
                billdate TEXT,
                category TEXT,
                color TEXT,
                frontImagePath TEXT,
                backImagePath TEXT,
                pdfPath TEXT,
                pdfName TEXT,
                note TEXT,
                orderIndex INTEGER DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallets_order ON wallets(orderIndex)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS passes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                organizationName TEXT NOT NULL,
                description TEXT,
                logoText TEXT,
                backgroundColor TEXT,
                foregroundColor TEXT,
                labelColor TEXT,
                barcodeValue TEXT NOT NULL,
                barcodeFormat TEXT,
                barcodeAltText TEXT,
                transitType TEXT,
                relevantDate TEXT,
                frontImagePath TEXT,
                backImagePath TEXT,
                stripImagePath TEXT,
                thumbnailImagePath TEXT,
                pdfPath TEXT,
                logoImagePath TEXT,
                isRedeemed INTEGER DEFAULT 0,
                fields TEXT,
                note TEXT,
                orderIndex INTEGER DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_passes_order ON passes(orderIndex)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identities (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                value TEXT NOT NULL,
                cardType TEXT NOT NULL,
                frontImagePath TEXT,
                backImagePath TEXT,
                pdfPath TEXT,
                pdfName TEXT,
                color TEXT,
                note TEXT,
                orderIndex INTEGER DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_identities_order ON identities(orderIndex)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE wallets ADD COLUMN note TEXT")
            db.execSQL("ALTER TABLE passes ADD COLUMN note TEXT")
            db.execSQL("ALTER TABLE identities ADD COLUMN note TEXT")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE passes ADD COLUMN pdfPath TEXT")
            db.execSQL("ALTER TABLE passes ADD COLUMN logoImagePath TEXT")
            db.execSQL("ALTER TABLE passes ADD COLUMN isRedeemed INTEGER DEFAULT 0")
            if (crypto.isUnlocked()) {
                upgradeRowsToV2Encryption(db)
            }
        }
    }

    private fun upgradeRowsToV2Encryption(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            upgradeWalletsToV2(db)
            upgradePassesToV2(db)
            upgradeIdentitiesToV2(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun reencryptIfLegacy(raw: String?): String? {
        if (raw.isNullOrEmpty() || !crypto.isLegacyOrPlaintext(raw)) return raw
        val plain = crypto.decryptText(raw)
        return crypto.encryptText(plain)
    }

    private fun upgradeWalletsToV2(db: SQLiteDatabase) {
        val cols = listOf(
            "name", "number", "expiry", "network", "issuer", "customFields",
            "spends", "rewards", "annualFeeWaiver", "maxlimit", "cardtype",
            "billdate", "category", "color", "pdfName", "note"
        )
        db.rawQuery("SELECT id, ${cols.joinToString(", ")} FROM wallets", null).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val updates = ContentValues()
                for (col in cols) {
                    val idx = cursor.getColumnIndex(col)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx)
                        if (crypto.isLegacyOrPlaintext(raw)) {
                            updates.put(col, reencryptIfLegacy(raw))
                        }
                    }
                }
                if (updates.size() > 0) {
                    db.update("wallets", updates, "id = ?", arrayOf(id.toString()))
                }
            }
        }
    }

    private fun upgradePassesToV2(db: SQLiteDatabase) {
        val textCols = listOf("organizationName", "description", "logoText", "barcodeValue", "barcodeAltText", "relevantDate", "note")
        db.rawQuery("SELECT id, ${textCols.joinToString(", ")}, fields FROM passes", null).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val fieldsIdx = cursor.getColumnIndex("fields")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val updates = ContentValues()
                for (col in textCols) {
                    val idx = cursor.getColumnIndex(col)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx)
                        if (crypto.isLegacyOrPlaintext(raw)) {
                            updates.put(col, reencryptIfLegacy(raw))
                        }
                    }
                }
                if (fieldsIdx >= 0) {
                    val rawFields = cursor.getString(fieldsIdx)
                    val decFields = crypto.decryptText(rawFields)
                    if (!decFields.isNullOrEmpty() && decFields.startsWith("{")) {
                        val parsed = parseFields(decFields)
                        val liftedPdf = (parsed?.get("pdfPath") as? String)?.takeIf {
                            PathSafety.isAllowedAttachmentFile(context, it, allowLegacyFlutter = true)
                        }
                        val liftedLogo = (parsed?.get("logoImagePath") as? String)?.takeIf {
                            PathSafety.isAllowedAttachmentFile(context, it, allowLegacyFlutter = true)
                        }
                        val liftedRedeemed = parsed?.get("isRedeemed") as? Boolean
                        if (liftedPdf != null) updates.put("pdfPath", liftedPdf)
                        if (liftedLogo != null) updates.put("logoImagePath", liftedLogo)
                        if (liftedRedeemed != null) updates.put("isRedeemed", if (liftedRedeemed) 1 else 0)
                        val cleaned = parsed?.filterKeys { !isReservedPassFieldKey(it) }
                        val cleanedJson = if (!cleaned.isNullOrEmpty()) JSONObject(cleaned).toString() else null
                        updates.put("fields", crypto.encryptText(cleanedJson))
                    } else if (crypto.isLegacyOrPlaintext(rawFields)) {
                        updates.put("fields", reencryptIfLegacy(rawFields))
                    }
                }
                if (updates.size() > 0) {
                    db.update("passes", updates, "id = ?", arrayOf(id.toString()))
                }
            }
        }
    }

    private fun upgradeIdentitiesToV2(db: SQLiteDatabase) {
        val cols = listOf("name", "value", "cardType", "pdfName", "note")
        db.rawQuery("SELECT id, ${cols.joinToString(", ")} FROM identities", null).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val updates = ContentValues()
                for (col in cols) {
                    val idx = cursor.getColumnIndex(col)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx)
                        if (crypto.isLegacyOrPlaintext(raw)) {
                            updates.put(col, reencryptIfLegacy(raw))
                        }
                    }
                }
                if (updates.size() > 0) {
                    db.update("identities", updates, "id = ?", arrayOf(id.toString()))
                }
            }
        }
    }

    fun retryFlutterMigration(): Int = runFlutterMigration(force = true)

    private fun migrateFromFlutterIfNeeded() {
        runFlutterMigration(force = false)
    }

    private fun runFlutterMigration(force: Boolean): Int {
        val prefs = context.getSharedPreferences("wallet_migration", Context.MODE_PRIVATE)
        if (!force && prefs.getBoolean("flutter_migrated_v1", false)) return 0

        val flutterDir = PathSafety.legacyFlutterDir(context)
        if (!flutterDir.exists()) {
            prefs.edit().putBoolean("flutter_migrated_v1", true).apply()
            return -1
        }

        val flutterWalletDb = File(flutterDir, "walletbox.db")
        val flutterPassesDb = File(flutterDir, "passes.db")
        val flutterIdentityDb = File(flutterDir, "identities.db")
        if (!flutterWalletDb.exists() && !flutterPassesDb.exists() && !flutterIdentityDb.exists()) {
            prefs.edit().putBoolean("flutter_migrated_v1", true).apply()
            return -1
        }

        var migratedCount = 0
        var allSucceeded = true

        if (flutterWalletDb.exists()) {
            try {
                val existingWallets = getAllWallets().map { Triple(it.name, it.number, it.expiry) }.toHashSet()
                val oldDb = SQLiteDatabase.openDatabase(flutterWalletDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                oldDb.use { db ->
                    db.rawQuery("SELECT * FROM wallets", null).use { cursor ->
                        while (cursor.moveToNext()) {
                            val card = WalletCard(
                                name = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("name"))) ?: "",
                                number = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("number"))) ?: "",
                                expiry = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("expiry"))) ?: "",
                                network = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("network"))),
                                issuer = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("issuer"))),
                                customFields = parseCustomFields(crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("customFields")))),
                                spends = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("spends"))),
                                rewards = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("rewards"))),
                                annualFeeWaiver = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("annualFeeWaiver"))),
                                maxlimit = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("maxlimit"))),
                                cardtype = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("cardtype"))),
                                billdate = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("billdate"))),
                                category = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("category"))),
                                color = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("color"))),
                                frontImagePath = cursor.getString(cursor.getColumnIndexOrThrow("frontImagePath")),
                                backImagePath = cursor.getString(cursor.getColumnIndexOrThrow("backImagePath")),
                                pdfPath = cursor.getString(cursor.getColumnIndexOrThrow("pdfPath")),
                                pdfName = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("pdfName"))),
                                orderIndex = cursor.getInt(cursor.getColumnIndexOrThrow("orderIndex"))
                            )
                            if (existingWallets.add(Triple(card.name, card.number, card.expiry))) {
                                insertWallet(card)
                                migratedCount++
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                allSucceeded = false
            }
        }

        if (flutterPassesDb.exists()) {
            try {
                val existingPasses = getAllPasses().map { it.organizationName to it.barcodeValue }.toHashSet()
                val oldDb = SQLiteDatabase.openDatabase(flutterPassesDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                oldDb.use { db ->
                    db.rawQuery("SELECT * FROM passes", null).use { cursor ->
                        while (cursor.moveToNext()) {
                            val rawParsed = parseFields(crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("fields"))))
                            val liftedPdf = (rawParsed?.get("pdfPath") as? String)?.takeIf {
                                PathSafety.isAllowedAttachmentFile(context, it, allowLegacyFlutter = true)
                            }
                            val liftedLogo = (rawParsed?.get("logoImagePath") as? String)?.takeIf {
                                PathSafety.isAllowedAttachmentFile(context, it, allowLegacyFlutter = true)
                            }
                            val liftedRedeemed = rawParsed?.get("isRedeemed") as? Boolean ?: false
                            val cleanedFields = rawParsed?.filterKeys { !isReservedPassFieldKey(it) }?.takeIf { it.isNotEmpty() }

                            val pass = PassCard(
                                type = cursor.getString(cursor.getColumnIndexOrThrow("type")) ?: "generic",
                                organizationName = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("organizationName"))) ?: "",
                                description = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("description"))),
                                logoText = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("logoText"))),
                                backgroundColor = cursor.getString(cursor.getColumnIndexOrThrow("backgroundColor")),
                                foregroundColor = cursor.getString(cursor.getColumnIndexOrThrow("foregroundColor")),
                                labelColor = cursor.getString(cursor.getColumnIndexOrThrow("labelColor")),
                                barcodeValue = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("barcodeValue"))) ?: "",
                                barcodeFormat = cursor.getString(cursor.getColumnIndexOrThrow("barcodeFormat")),
                                barcodeAltText = cursor.getString(cursor.getColumnIndexOrThrow("barcodeAltText")),
                                transitType = cursor.getString(cursor.getColumnIndexOrThrow("transitType")),
                                relevantDate = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("relevantDate"))),
                                frontImagePath = cursor.getString(cursor.getColumnIndexOrThrow("frontImagePath")),
                                backImagePath = cursor.getString(cursor.getColumnIndexOrThrow("backImagePath")),
                                stripImagePath = cursor.getString(cursor.getColumnIndexOrThrow("stripImagePath")),
                                thumbnailImagePath = cursor.getString(cursor.getColumnIndexOrThrow("thumbnailImagePath")),
                                pdfPath = liftedPdf,
                                logoImagePath = liftedLogo,
                                isRedeemed = liftedRedeemed,
                                fields = cleanedFields,
                                orderIndex = cursor.getInt(cursor.getColumnIndexOrThrow("orderIndex"))
                            )
                            if (existingPasses.add(pass.organizationName to pass.barcodeValue)) {
                                insertPass(pass)
                                migratedCount++
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                allSucceeded = false
            }
        }

        if (flutterIdentityDb.exists()) {
            try {
                val existingIdentities = getAllIdentities().map { Triple(it.name, it.value, it.cardType) }.toHashSet()
                val oldDb = SQLiteDatabase.openDatabase(flutterIdentityDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                oldDb.use { db ->
                    db.rawQuery("SELECT * FROM identities", null).use { cursor ->
                        while (cursor.moveToNext()) {
                            val identity = IdentityCard(
                                name = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("name"))) ?: "",
                                value = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("value"))) ?: "",
                                cardType = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("cardType"))) ?: "Identity Card",
                                frontImagePath = cursor.getString(cursor.getColumnIndexOrThrow("frontImagePath")),
                                backImagePath = cursor.getString(cursor.getColumnIndexOrThrow("backImagePath")),
                                pdfPath = cursor.getString(cursor.getColumnIndexOrThrow("pdfPath")),
                                pdfName = crypto.decryptText(cursor.getString(cursor.getColumnIndexOrThrow("pdfName"))),
                                color = cursor.getString(cursor.getColumnIndexOrThrow("color")),
                                orderIndex = cursor.getInt(cursor.getColumnIndexOrThrow("orderIndex"))
                            )
                            if (existingIdentities.add(Triple(identity.name, identity.value, identity.cardType))) {
                                insertIdentity(identity)
                                migratedCount++
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                allSucceeded = false
            }
        }

        if (allSucceeded) {
            listOf(flutterWalletDb, flutterPassesDb, flutterIdentityDb).forEach { dbFile ->
                listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                    val f = File(dbFile.absolutePath + suffix)
                    if (f.exists()) f.delete()
                }
            }
            crypto.purgeLegacyFlutterKeys()
        }

        prefs.edit().putBoolean("flutter_migrated_v1", true).apply()
        return migratedCount
    }

    private fun parseCustomFields(jsonStr: String?): Map<String, String>? {
        if (jsonStr.isNullOrEmpty() || !jsonStr.startsWith("{")) return null
        return try {
            val obj = JSONObject(jsonStr)
            val map = mutableMapOf<String, String>()
            obj.keys().forEach { k -> map[k] = obj.optString(k) }
            map
        } catch (_: Exception) {
            null
        }
    }

    private fun parseFields(jsonStr: String?): Map<String, Any?>? {
        if (jsonStr.isNullOrEmpty() || !jsonStr.startsWith("{")) return null
        return try {
            val obj = JSONObject(jsonStr)
            val map = mutableMapOf<String, Any?>()
            obj.keys().forEach { k ->
                if (!obj.isNull(k)) {
                    val value = obj.get(k)
                    val array = (value as? org.json.JSONArray)
                        ?: (value as? String)?.trim()?.takeIf { it.startsWith("[") }?.let {
                            runCatching { org.json.JSONArray(it) }.getOrNull()
                        }
                    if (array != null) {
                        for (i in 0 until array.length()) {
                            val item = array.optJSONObject(i)
                            if (item != null) {
                                val fieldVal = item.opt("value")?.toString()?.takeIf { it.isNotBlank() } ?: continue
                                val fieldKey = item.optString("label").takeIf { it.isNotBlank() }
                                    ?: item.optString("key").takeIf { it.isNotBlank() }
                                    ?: continue
                                map[fieldKey] = fieldVal
                            } else {
                                val str = array.optString(i).takeIf { it.isNotBlank() }
                                if (str != null) {
                                    map[k] = listOfNotNull(map[k]?.toString(), str).joinToString(", ")
                                }
                            }
                        }
                    } else {
                        map[k] = value
                    }
                }
            }
            map
        } catch (_: Exception) {
            null
        }
    }

    fun insertWallet(card: WalletCard): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("name", crypto.encryptText(card.name))
            put("number", crypto.encryptText(card.number))
            put("expiry", crypto.encryptText(card.expiry))
            put("network", crypto.encryptText(card.network))
            put("issuer", crypto.encryptText(card.issuer))
            val cfJson = if (card.customFields != null) JSONObject(card.customFields).toString() else null
            put("customFields", crypto.encryptText(cfJson))
            put("spends", crypto.encryptText(card.spends))
            put("rewards", crypto.encryptText(card.rewards))
            put("annualFeeWaiver", crypto.encryptText(card.annualFeeWaiver))
            put("maxlimit", crypto.encryptText(card.maxlimit))
            put("cardtype", crypto.encryptText(card.cardtype))
            put("billdate", crypto.encryptText(card.billdate))
            put("category", crypto.encryptText(card.category))
            put("color", crypto.encryptText(card.color))
            put("frontImagePath", card.frontImagePath)
            put("backImagePath", card.backImagePath)
            put("pdfPath", card.pdfPath)
            put("pdfName", crypto.encryptText(card.pdfName))
            put("note", crypto.encryptText(card.note))
            put("orderIndex", card.orderIndex)
        }
        return db.insert("wallets", null, values)
    }

    fun updateWallet(card: WalletCard): Int {
        val db = writableDatabase
        val oldPaths = card.id?.let {
            queryAttachmentPaths(db, "wallets", it, arrayOf("frontImagePath", "backImagePath", "pdfPath"))
        } ?: emptyList()
        val values = ContentValues().apply {
            put("name", crypto.encryptText(card.name))
            put("number", crypto.encryptText(card.number))
            put("expiry", crypto.encryptText(card.expiry))
            put("network", crypto.encryptText(card.network))
            put("issuer", crypto.encryptText(card.issuer))
            val cfJson = if (card.customFields != null) JSONObject(card.customFields).toString() else null
            put("customFields", crypto.encryptText(cfJson))
            put("spends", crypto.encryptText(card.spends))
            put("rewards", crypto.encryptText(card.rewards))
            put("annualFeeWaiver", crypto.encryptText(card.annualFeeWaiver))
            put("maxlimit", crypto.encryptText(card.maxlimit))
            put("cardtype", crypto.encryptText(card.cardtype))
            put("billdate", crypto.encryptText(card.billdate))
            put("category", crypto.encryptText(card.category))
            put("color", crypto.encryptText(card.color))
            put("frontImagePath", card.frontImagePath)
            put("backImagePath", card.backImagePath)
            put("pdfPath", card.pdfPath)
            put("pdfName", crypto.encryptText(card.pdfName))
            put("note", crypto.encryptText(card.note))
            put("orderIndex", card.orderIndex)
        }
        val rows = db.update("wallets", values, "id = ?", arrayOf(card.id.toString()))
        if (rows > 0) {
            val kept = setOfNotNull(card.frontImagePath, card.backImagePath, card.pdfPath)
            deleteFiles(oldPaths.filter { it != null && it !in kept })
        }
        return rows
    }

    fun deleteWallet(id: Long): Int {
        val db = writableDatabase
        val oldPaths = queryAttachmentPaths(db, "wallets", id, arrayOf("frontImagePath", "backImagePath", "pdfPath"))
        val rows = db.delete("wallets", "id = ?", arrayOf(id.toString()))
        if (rows > 0) {
            deleteFiles(oldPaths)
        }
        return rows
    }

    private fun updateOrderIndices(table: String, ids: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues()
            ids.forEachIndexed { index, id ->
                values.clear()
                values.put("orderIndex", index)
                db.update(table, values, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateWalletOrder(ids: List<Long>) = updateOrderIndices("wallets", ids)
    fun updatePassOrder(ids: List<Long>) = updateOrderIndices("passes", ids)
    fun updateIdentityOrder(ids: List<Long>) = updateOrderIndices("identities", ids)

    fun getAllWallets(): List<WalletCard> {
        val list = mutableListOf<WalletCard>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM wallets ORDER BY orderIndex ASC, id ASC", null).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val numberIdx = cursor.getColumnIndexOrThrow("number")
            val expiryIdx = cursor.getColumnIndexOrThrow("expiry")
            val networkIdx = cursor.getColumnIndexOrThrow("network")
            val issuerIdx = cursor.getColumnIndexOrThrow("issuer")
            val customFieldsIdx = cursor.getColumnIndexOrThrow("customFields")
            val spendsIdx = cursor.getColumnIndexOrThrow("spends")
            val rewardsIdx = cursor.getColumnIndexOrThrow("rewards")
            val annualFeeWaiverIdx = cursor.getColumnIndexOrThrow("annualFeeWaiver")
            val maxlimitIdx = cursor.getColumnIndexOrThrow("maxlimit")
            val cardtypeIdx = cursor.getColumnIndexOrThrow("cardtype")
            val billdateIdx = cursor.getColumnIndexOrThrow("billdate")
            val categoryIdx = cursor.getColumnIndexOrThrow("category")
            val colorIdx = cursor.getColumnIndexOrThrow("color")
            val frontImagePathIdx = cursor.getColumnIndexOrThrow("frontImagePath")
            val backImagePathIdx = cursor.getColumnIndexOrThrow("backImagePath")
            val pdfPathIdx = cursor.getColumnIndexOrThrow("pdfPath")
            val pdfNameIdx = cursor.getColumnIndexOrThrow("pdfName")
            val noteIdx = cursor.getColumnIndex("note")
            val orderIndexIdx = cursor.getColumnIndexOrThrow("orderIndex")
            while (cursor.moveToNext()) {
                list.add(
                    WalletCard(
                        id = cursor.getLong(idIdx),
                        name = crypto.decryptText(cursor.getString(nameIdx)) ?: "",
                        number = crypto.decryptText(cursor.getString(numberIdx)) ?: "",
                        expiry = crypto.decryptText(cursor.getString(expiryIdx)) ?: "",
                        network = crypto.decryptText(cursor.getString(networkIdx)),
                        issuer = crypto.decryptText(cursor.getString(issuerIdx)),
                        customFields = parseCustomFields(crypto.decryptText(cursor.getString(customFieldsIdx))),
                        spends = crypto.decryptText(cursor.getString(spendsIdx)),
                        rewards = crypto.decryptText(cursor.getString(rewardsIdx)),
                        annualFeeWaiver = crypto.decryptText(cursor.getString(annualFeeWaiverIdx)),
                        maxlimit = crypto.decryptText(cursor.getString(maxlimitIdx)),
                        cardtype = crypto.decryptText(cursor.getString(cardtypeIdx)),
                        billdate = crypto.decryptText(cursor.getString(billdateIdx)),
                        category = crypto.decryptText(cursor.getString(categoryIdx)),
                        color = crypto.decryptText(cursor.getString(colorIdx)),
                        frontImagePath = cursor.getString(frontImagePathIdx),
                        backImagePath = cursor.getString(backImagePathIdx),
                        pdfPath = cursor.getString(pdfPathIdx),
                        pdfName = crypto.decryptText(cursor.getString(pdfNameIdx)),
                        note = if (noteIdx >= 0) crypto.decryptText(cursor.getString(noteIdx)) else null,
                        orderIndex = cursor.getInt(orderIndexIdx)
                    )
                )
            }
        }
        return list
    }

    private fun sanitizedPassFieldsJson(fields: Map<String, Any?>?): String? {
        val clean = fields?.filterKeys { !isReservedPassFieldKey(it) }?.takeIf { it.isNotEmpty() } ?: return null
        return JSONObject(clean).toString()
    }

    fun insertPass(pass: PassCard): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("type", pass.type)
            put("organizationName", crypto.encryptText(pass.organizationName))
            put("description", crypto.encryptText(pass.description))
            put("logoText", crypto.encryptText(pass.logoText))
            put("backgroundColor", pass.backgroundColor)
            put("foregroundColor", pass.foregroundColor)
            put("labelColor", pass.labelColor)
            put("barcodeValue", crypto.encryptText(pass.barcodeValue))
            put("barcodeFormat", pass.barcodeFormat)
            put("barcodeAltText", crypto.encryptText(pass.barcodeAltText))
            put("transitType", pass.transitType)
            put("relevantDate", crypto.encryptText(pass.relevantDate))
            put("frontImagePath", pass.frontImagePath)
            put("backImagePath", pass.backImagePath)
            put("stripImagePath", pass.stripImagePath)
            put("thumbnailImagePath", pass.thumbnailImagePath)
            put("pdfPath", pass.pdfPath)
            put("logoImagePath", pass.logoImagePath)
            put("isRedeemed", if (pass.isRedeemed) 1 else 0)
            put("fields", crypto.encryptText(sanitizedPassFieldsJson(pass.fields)))
            put("note", crypto.encryptText(pass.note))
            put("orderIndex", pass.orderIndex)
        }
        return db.insert("passes", null, values)
    }

    fun updatePass(pass: PassCard): Int {
        val db = writableDatabase
        val oldPaths = pass.id?.let {
            queryAttachmentPaths(
                db,
                "passes",
                it,
                arrayOf("frontImagePath", "backImagePath", "stripImagePath", "thumbnailImagePath", "pdfPath", "logoImagePath")
            )
        } ?: emptyList()
        val values = ContentValues().apply {
            put("type", pass.type)
            put("organizationName", crypto.encryptText(pass.organizationName))
            put("description", crypto.encryptText(pass.description))
            put("logoText", crypto.encryptText(pass.logoText))
            put("backgroundColor", pass.backgroundColor)
            put("foregroundColor", pass.foregroundColor)
            put("labelColor", pass.labelColor)
            put("barcodeValue", crypto.encryptText(pass.barcodeValue))
            put("barcodeFormat", pass.barcodeFormat)
            put("barcodeAltText", crypto.encryptText(pass.barcodeAltText))
            put("transitType", pass.transitType)
            put("relevantDate", crypto.encryptText(pass.relevantDate))
            put("frontImagePath", pass.frontImagePath)
            put("backImagePath", pass.backImagePath)
            put("stripImagePath", pass.stripImagePath)
            put("thumbnailImagePath", pass.thumbnailImagePath)
            put("pdfPath", pass.pdfPath)
            put("logoImagePath", pass.logoImagePath)
            put("isRedeemed", if (pass.isRedeemed) 1 else 0)
            put("fields", crypto.encryptText(sanitizedPassFieldsJson(pass.fields)))
            put("note", crypto.encryptText(pass.note))
            put("orderIndex", pass.orderIndex)
        }
        val rows = db.update("passes", values, "id = ?", arrayOf(pass.id.toString()))
        if (rows > 0) {
            val kept = setOfNotNull(
                pass.frontImagePath,
                pass.backImagePath,
                pass.stripImagePath,
                pass.thumbnailImagePath,
                pass.pdfPath,
                pass.logoImagePath
            )
            deleteFiles(oldPaths.filter { it != null && it !in kept })
        }
        return rows
    }

    fun deletePass(id: Long): Int {
        val db = writableDatabase
        val oldPaths = queryAttachmentPaths(
            db,
            "passes",
            id,
            arrayOf("frontImagePath", "backImagePath", "stripImagePath", "thumbnailImagePath", "pdfPath", "logoImagePath")
        )
        val rows = db.delete("passes", "id = ?", arrayOf(id.toString()))
        if (rows > 0) {
            deleteFiles(oldPaths)
        }
        return rows
    }

    fun getAllPasses(): List<PassCard> {
        val list = mutableListOf<PassCard>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM passes ORDER BY orderIndex ASC, id ASC", null).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            val orgIdx = cursor.getColumnIndexOrThrow("organizationName")
            val descIdx = cursor.getColumnIndexOrThrow("description")
            val logoIdx = cursor.getColumnIndexOrThrow("logoText")
            val bgIdx = cursor.getColumnIndexOrThrow("backgroundColor")
            val fgIdx = cursor.getColumnIndexOrThrow("foregroundColor")
            val labelIdx = cursor.getColumnIndexOrThrow("labelColor")
            val barcodeValIdx = cursor.getColumnIndexOrThrow("barcodeValue")
            val barcodeFmtIdx = cursor.getColumnIndexOrThrow("barcodeFormat")
            val barcodeAltIdx = cursor.getColumnIndexOrThrow("barcodeAltText")
            val transitIdx = cursor.getColumnIndexOrThrow("transitType")
            val relDateIdx = cursor.getColumnIndexOrThrow("relevantDate")
            val frontIdx = cursor.getColumnIndexOrThrow("frontImagePath")
            val backIdx = cursor.getColumnIndexOrThrow("backImagePath")
            val stripIdx = cursor.getColumnIndexOrThrow("stripImagePath")
            val thumbIdx = cursor.getColumnIndexOrThrow("thumbnailImagePath")
            val pdfIdx = cursor.getColumnIndex("pdfPath")
            val logoImgIdx = cursor.getColumnIndex("logoImagePath")
            val redeemedIdx = cursor.getColumnIndex("isRedeemed")
            val fieldsIdx = cursor.getColumnIndexOrThrow("fields")
            val noteIdx = cursor.getColumnIndex("note")
            val orderIdx = cursor.getColumnIndexOrThrow("orderIndex")
            while (cursor.moveToNext()) {
                val parsedFields = parseFields(crypto.decryptText(cursor.getString(fieldsIdx)))
                    ?.filterKeys { !isReservedPassFieldKey(it) }
                    ?.takeIf { it.isNotEmpty() }
                list.add(
                    PassCard(
                        id = cursor.getLong(idIdx),
                        type = cursor.getString(typeIdx) ?: "generic",
                        organizationName = crypto.decryptText(cursor.getString(orgIdx)) ?: "",
                        description = crypto.decryptText(cursor.getString(descIdx)),
                        logoText = crypto.decryptText(cursor.getString(logoIdx)),
                        backgroundColor = cursor.getString(bgIdx),
                        foregroundColor = cursor.getString(fgIdx),
                        labelColor = cursor.getString(labelIdx),
                        barcodeValue = crypto.decryptText(cursor.getString(barcodeValIdx)) ?: "",
                        barcodeFormat = cursor.getString(barcodeFmtIdx),
                        barcodeAltText = crypto.decryptText(cursor.getString(barcodeAltIdx)),
                        transitType = cursor.getString(transitIdx),
                        relevantDate = crypto.decryptText(cursor.getString(relDateIdx)),
                        frontImagePath = cursor.getString(frontIdx),
                        backImagePath = cursor.getString(backIdx),
                        stripImagePath = cursor.getString(stripIdx),
                        thumbnailImagePath = cursor.getString(thumbIdx),
                        pdfPath = if (pdfIdx >= 0) cursor.getString(pdfIdx) else null,
                        logoImagePath = if (logoImgIdx >= 0) cursor.getString(logoImgIdx) else null,
                        isRedeemed = if (redeemedIdx >= 0) cursor.getInt(redeemedIdx) != 0 else false,
                        fields = parsedFields,
                        note = if (noteIdx >= 0) crypto.decryptText(cursor.getString(noteIdx)) else null,
                        orderIndex = cursor.getInt(orderIdx)
                    )
                )
            }
        }
        return list
    }

    fun insertIdentity(card: IdentityCard): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("name", crypto.encryptText(card.name))
            put("value", crypto.encryptText(card.value))
            put("cardType", crypto.encryptText(card.cardType))
            put("frontImagePath", card.frontImagePath)
            put("backImagePath", card.backImagePath)
            put("pdfPath", card.pdfPath)
            put("pdfName", crypto.encryptText(card.pdfName))
            put("color", card.color)
            put("note", crypto.encryptText(card.note))
            put("orderIndex", card.orderIndex)
        }
        return db.insert("identities", null, values)
    }

    fun updateIdentity(card: IdentityCard): Int {
        val db = writableDatabase
        val oldPaths = card.id?.let {
            queryAttachmentPaths(db, "identities", it, arrayOf("frontImagePath", "backImagePath", "pdfPath"))
        } ?: emptyList()
        val values = ContentValues().apply {
            put("name", crypto.encryptText(card.name))
            put("value", crypto.encryptText(card.value))
            put("cardType", crypto.encryptText(card.cardType))
            put("frontImagePath", card.frontImagePath)
            put("backImagePath", card.backImagePath)
            put("pdfPath", card.pdfPath)
            put("pdfName", crypto.encryptText(card.pdfName))
            put("color", card.color)
            put("note", crypto.encryptText(card.note))
            put("orderIndex", card.orderIndex)
        }
        val rows = db.update("identities", values, "id = ?", arrayOf(card.id.toString()))
        if (rows > 0) {
            val kept = setOfNotNull(card.frontImagePath, card.backImagePath, card.pdfPath)
            deleteFiles(oldPaths.filter { it != null && it !in kept })
        }
        return rows
    }

    fun deleteIdentity(id: Long): Int {
        val db = writableDatabase
        val oldPaths = queryAttachmentPaths(db, "identities", id, arrayOf("frontImagePath", "backImagePath", "pdfPath"))
        val rows = db.delete("identities", "id = ?", arrayOf(id.toString()))
        if (rows > 0) {
            deleteFiles(oldPaths)
        }
        return rows
    }

    fun getAllIdentities(): List<IdentityCard> {
        val list = mutableListOf<IdentityCard>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM identities ORDER BY orderIndex ASC, id ASC", null).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val valueIdx = cursor.getColumnIndexOrThrow("value")
            val cardTypeIdx = cursor.getColumnIndexOrThrow("cardType")
            val frontIdx = cursor.getColumnIndexOrThrow("frontImagePath")
            val backIdx = cursor.getColumnIndexOrThrow("backImagePath")
            val pdfPathIdx = cursor.getColumnIndexOrThrow("pdfPath")
            val pdfNameIdx = cursor.getColumnIndexOrThrow("pdfName")
            val colorIdx = cursor.getColumnIndexOrThrow("color")
            val noteIdx = cursor.getColumnIndex("note")
            val orderIdx = cursor.getColumnIndexOrThrow("orderIndex")
            while (cursor.moveToNext()) {
                list.add(
                    IdentityCard(
                        id = cursor.getLong(idIdx),
                        name = crypto.decryptText(cursor.getString(nameIdx)) ?: "",
                        value = crypto.decryptText(cursor.getString(valueIdx)) ?: "",
                        cardType = crypto.decryptText(cursor.getString(cardTypeIdx)) ?: "Identity Card",
                        frontImagePath = cursor.getString(frontIdx),
                        backImagePath = cursor.getString(backIdx),
                        pdfPath = cursor.getString(pdfPathIdx),
                        pdfName = crypto.decryptText(cursor.getString(pdfNameIdx)),
                        color = cursor.getString(colorIdx),
                        note = if (noteIdx >= 0) crypto.decryptText(cursor.getString(noteIdx)) else null,
                        orderIndex = cursor.getInt(orderIdx)
                    )
                )
            }
        }
        return list
    }

    fun replaceAllData(
        wallets: List<WalletCard>,
        passes: List<PassCard>,
        identities: List<IdentityCard>
    ) {
        val db = writableDatabase
        val oldPaths = mutableListOf<String?>()
        oldPaths.addAll(queryAllAttachmentPaths(db, "wallets", arrayOf("frontImagePath", "backImagePath", "pdfPath")))
        oldPaths.addAll(
            queryAllAttachmentPaths(
                db,
                "passes",
                arrayOf("frontImagePath", "backImagePath", "stripImagePath", "thumbnailImagePath", "pdfPath", "logoImagePath")
            )
        )
        oldPaths.addAll(queryAllAttachmentPaths(db, "identities", arrayOf("frontImagePath", "backImagePath", "pdfPath")))

        db.beginTransaction()
        try {
            db.delete("wallets", null, null)
            db.delete("passes", null, null)
            db.delete("identities", null, null)
            wallets.forEach { insertWallet(it) }
            passes.forEach { insertPass(it) }
            identities.forEach { insertIdentity(it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val kept = buildSet {
            wallets.forEach {
                it.frontImagePath?.let(::add)
                it.backImagePath?.let(::add)
                it.pdfPath?.let(::add)
            }
            passes.forEach {
                it.frontImagePath?.let(::add)
                it.backImagePath?.let(::add)
                it.stripImagePath?.let(::add)
                it.thumbnailImagePath?.let(::add)
                it.pdfPath?.let(::add)
                it.logoImagePath?.let(::add)
            }
            identities.forEach {
                it.frontImagePath?.let(::add)
                it.backImagePath?.let(::add)
                it.pdfPath?.let(::add)
            }
        }
        deleteFiles(oldPaths.filter { it != null && it !in kept })
    }

    private fun queryAttachmentPaths(
        db: SQLiteDatabase,
        table: String,
        id: Long,
        columns: Array<String>
    ): List<String?> {
        val paths = mutableListOf<String?>()
        db.query(table, columns, "id = ?", arrayOf(id.toString()), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) {
                for (i in columns.indices) {
                    paths.add(cursor.getString(i))
                }
            }
        }
        return paths
    }

    private fun queryAllAttachmentPaths(
        db: SQLiteDatabase,
        table: String,
        columns: Array<String>
    ): List<String?> {
        val paths = mutableListOf<String?>()
        db.query(table, columns, null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                for (i in columns.indices) {
                    paths.add(cursor.getString(i))
                }
            }
        }
        return paths
    }

    private fun deleteFiles(paths: List<String?>) {
        val allowedDir = PathSafety.attachmentsDir(context)
        paths.forEach { path ->
            if (PathSafety.isPathWithinDirectory(path, allowedDir)) {
                try {
                    val file = File(path!!)
                    if (file.exists()) {
                        file.delete()
                    }
                } catch (_: Exception) {}
            }
        }
    }
}
