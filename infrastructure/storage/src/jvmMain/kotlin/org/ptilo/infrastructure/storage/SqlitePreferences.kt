package org.ptilo.infrastructure.storage

internal object SqlitePreferences {
    fun read(key: String): String? = PtiloDatabase.getConnection().use { connection ->
        connection.prepareStatement("SELECT pref_value FROM app_preferences WHERE pref_key = ?").use { statement ->
            statement.setString(1, key)
            statement.executeQuery().use { result -> if (result.next()) result.getString(1) else null }
        }
    }

    fun write(key: String, value: String) {
        val sql = """
            INSERT INTO app_preferences (pref_key, pref_value, updated_at)
            VALUES (?, ?, ?)
            ON CONFLICT(pref_key) DO UPDATE SET
                pref_value = excluded.pref_value,
                updated_at = excluded.updated_at
        """.trimIndent()
        PtiloDatabase.getConnection().use { connection ->
            connection.prepareStatement(sql).use { statement ->
                statement.setString(1, key)
                statement.setString(2, value)
                statement.setLong(3, System.currentTimeMillis())
                statement.executeUpdate()
            }
        }
    }
}
