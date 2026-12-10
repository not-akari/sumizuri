package com.sumizuri.sync.server.db

import com.sumizuri.sync.core.Role
import org.jetbrains.exposed.v1.core.ResultRow

// The role of an account as its row keeps it, read in any case of letters.
internal fun roleOf(row: ResultRow): Role = Role.entries.first { it.name.equals(row[Users.role], ignoreCase = true) }
