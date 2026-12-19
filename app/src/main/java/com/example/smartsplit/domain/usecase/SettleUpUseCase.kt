package com.example.smartsplit.domain.usecase

import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ActivityLog
import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SplitValidationError
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.repository.SmartSplitRepository
import java.util.UUID
import javax.inject.Inject

class SettleUpUseCase @Inject constructor(
    private val repository: SmartSplitRepository
) {
    data class Params(
        val groupId: String,
        val fromUserId: String,
        val fromName: String,
        val toUserId: String,
        val toName: String,
        val amountMinor: Long,
        val currency: String = "INR",
        val method: PaymentMethod = PaymentMethod.UPI,
        val referenceNote: String? = null,
        val createdBy: String = fromUserId
    )

    suspend operator fun invoke(params: Params): AppResult<Settlement> {
        if (params.fromUserId == params.toUserId || params.amountMinor <= 0L) {
            return AppResult.Failure(SplitValidationError.InvalidSettlement())
        }
        val now = System.currentTimeMillis()
        val settlement = Settlement(
            id = UUID.randomUUID().toString(),
            groupId = params.groupId,
            fromUserId = params.fromUserId,
            toUserId = params.toUserId,
            amountMinor = params.amountMinor,
            currency = params.currency,
            method = params.method,
            referenceNote = params.referenceNote?.trim()?.takeIf { it.isNotEmpty() },
            dateMillis = now,
            createdBy = params.createdBy,
            updatedAt = now,
            isDeleted = false,
            syncStatus = SyncStatus.PENDING_CREATE
        )
        val log = ActivityLog(
            id = UUID.randomUUID().toString(),
            groupId = params.groupId,
            entityId = settlement.id,
            actorUserId = params.createdBy,
            action = ActivityAction.SETTLEMENT_RECORDED,
            summary = "${params.fromName} paid ${params.toName} ${MoneyFormatter.format(params.amountMinor, params.currency)} (${params.method.name})",
            timestampMillis = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_CREATE
        )
        repository.saveSettlement(settlement, log)
        return AppResult.Success(settlement)
    }
}
