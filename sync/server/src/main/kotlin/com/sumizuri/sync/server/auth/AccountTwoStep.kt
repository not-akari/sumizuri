package com.sumizuri.sync.server.auth

import com.sumizuri.sync.core.ErrorCodes
import com.sumizuri.sync.core.TwoStepConfirm
import com.sumizuri.sync.core.TwoStepOff
import com.sumizuri.sync.core.TwoStepSecret
import com.sumizuri.sync.core.TwoStepStart
import com.sumizuri.sync.server.ApiException
import com.sumizuri.sync.server.ChangeLog
import com.sumizuri.sync.server.db.Users
import io.ktor.http.HttpStatusCode
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update

// Starts turning on two-step sign in for a signed in person, with a new secret that waits until a code from it is confirmed, so an app that was never set up cannot lock the person out.
fun Accounts.startTwoStep(session: Session, change: TwoStepStart, serverName: String): TwoStepSecret {
    val row = userRow(session.userId)
    if (row[Users.twoStepSecret] != null) {
        throw ApiException(
            HttpStatusCode.Conflict,
            ErrorCodes.NotAllowed,
            "Two-step sign in is on already. Turn it off first to set up a new app.",
        )
    }
    checkCurrent(session, change.currentProof, null)
    val secret = Totp.newSecret()
    transaction(db) { Users.update({ Users.id eq session.userId }) { it[twoStepPending] = secret } }
    return TwoStepSecret(secret, Totp.link(secret, "Sumizuri", "${session.username} ($serverName)"))
}

// The first code from the app turns two-step sign in on.
fun Accounts.confirmTwoStep(session: Session, change: TwoStepConfirm) {
    val row = userRow(session.userId)
    val pending = row[Users.twoStepPending]
        ?: throw ApiException(
            HttpStatusCode.Conflict,
            ErrorCodes.NotAllowed,
            "Start turning on two-step sign in first.",
        )
    val step = Totp.step(pending, change.code, 0) ?: throw wrongTwoStep()
    transaction(db) {
        Users.update({ Users.id eq session.userId }) {
            it[twoStepSecret] = pending
            it[twoStepPending] = null
            it[twoStepUsed] = step
        }
        ChangeLog.record(session.username, "turned on two-step sign in")
    }
}

// Turns two-step sign in off, given the password and a code.
fun Accounts.turnOffTwoStep(session: Session, change: TwoStepOff) {
    val row = checkCurrent(session, change.currentProof, change.code)
    if (row[Users.twoStepSecret] == null && row[Users.twoStepPending] == null) return
    transaction(db) {
        Users.update({ Users.id eq session.userId }) {
            it[twoStepSecret] = null
            it[twoStepPending] = null
        }
        ChangeLog.record(session.username, "turned off two-step sign in")
    }
}
