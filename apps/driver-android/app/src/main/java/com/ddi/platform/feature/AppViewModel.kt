package com.ddi.platform.feature

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ddi.platform.core.data.OutboxRepository
import com.ddi.platform.core.data.local.PendingOperationEntity
import com.ddi.platform.core.di.AppContainer
import com.ddi.platform.core.domain.Assignment
import com.ddi.platform.core.domain.Availability
import com.ddi.platform.core.domain.Capability
import com.ddi.platform.core.sync.SyncScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One shared ViewModel for the scaffold (§31.4 UDF: immutable StateFlow out,
 * events in). Split per feature when screens grow their own state; the
 * repository boundary already keeps that refactor local.
 *
 * [capability] is a LOCAL PREVIEW of the role-scoped modules (§26.4). In
 * production it comes from the server-granted capability set after sign-in
 * and workspace resolution (SH-GEN-001); switching it here grants nothing.
 */
class AppViewModel(
    private val repository: OutboxRepository,
    private val appContext: Context,
) : ViewModel() {

    private val _capability = MutableStateFlow(Capability.DRIVER)
    val capability: StateFlow<Capability> = _capability.asStateFlow()

    private val _availability = MutableStateFlow(Availability.OFFLINE)
    val availability: StateFlow<Availability> = _availability.asStateFlow()

    /** True once a mutation has been queued and not yet acknowledged. */
    private val _queuedNoticeVisible = MutableStateFlow(false)
    val queuedNoticeVisible: StateFlow<Boolean> = _queuedNoticeVisible.asStateFlow()

    val assignments: StateFlow<List<Assignment>> = repository.assignments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingOperations: StateFlow<List<PendingOperationEntity>> =
        repository.pendingOperations
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingCount: StateFlow<Int> = repository.pendingCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val conflictCount: StateFlow<Int> = repository.conflictCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun selectCapability(capability: Capability) {
        _capability.value = capability
    }

    fun setAvailability(availability: Availability) {
        _availability.value = availability
        enqueue { repository.enqueueAvailability(availability) }
    }

    fun decideAssignment(assignmentId: String, accept: Boolean) {
        enqueue { repository.enqueueAssignmentDecision(assignmentId, accept) }
    }

    fun confirmPickup(deliveryJobId: String, packageCount: Int, conditionCode: String) {
        enqueue {
            repository.enqueuePickupConfirmation(deliveryJobId, packageCount, conditionCode)
        }
    }

    fun submitProofOfDelivery(
        deliveryJobId: String,
        recipientName: String,
        recipientOtp: String?,
        conditionNotes: String?,
    ) {
        enqueue {
            repository.enqueueProofOfDelivery(
                deliveryJobId, recipientName, recipientOtp, conditionNotes,
            )
        }
    }

    fun submitCargoRequest(
        categoryCode: String,
        pickupArea: String,
        dropoffArea: String,
        description: String,
    ) {
        enqueue {
            repository.enqueueCargoRequest(categoryCode, pickupArea, dropoffArea, description)
        }
    }

    // ---- v1.2 local state: cart + language (not server-confirmed) ----
    private val _cartQuantities = MutableStateFlow<Map<String, Int>>(emptyMap())
    val cartQuantities: StateFlow<Map<String, Int>> = _cartQuantities.asStateFlow()

    fun setCartQuantity(itemId: String, quantity: Int) {
        _cartQuantities.value = if (quantity <= 0) {
            _cartQuantities.value - itemId
        } else {
            _cartQuantities.value + (itemId to quantity)
        }
    }

    private val _languageCode = MutableStateFlow("en")
    val languageCode: StateFlow<String> = _languageCode.asStateFlow()

    fun selectLanguage(code: String) {
        // Only SupportedLanguages may be selected (Sec. 39.3); applying the
        // locale app-wide lands with per-app language wiring.
        if (code in listOf("en", "ar", "fr")) _languageCode.value = code
    }

    fun submitCheckout(
        lines: List<Pair<String, Int>>,
        totalDecimal: String,
        currencyCode: String,
        deliveryAddress: String,
    ) {
        enqueue {
            repository.enqueueCheckout(lines, totalDecimal, currencyCode, deliveryAddress)
        }
        _cartQuantities.value = emptyMap()
    }

    fun submitSupportCase(subject: String, message: String) {
        enqueue { repository.enqueueSupportCase(subject, message) }
    }

    fun toggleCatalogItem(itemId: String, publish: Boolean) {
        enqueue { repository.enqueueCatalogToggle(itemId, publish) }
    }

    fun merchantOrderAction(orderId: String, action: String) {
        enqueue { repository.enqueueMerchantOrderAction(orderId, action) }
    }

    fun submitVehicleInspection(answers: Map<String, Boolean>, outcome: String) {
        enqueue { repository.enqueueVehicleInspection(answers, outcome) }
    }

    fun syncNow() = SyncScheduler.syncNow(appContext)

    fun dismissQueuedNotice() {
        _queuedNoticeVisible.value = false
    }

    private fun enqueue(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            _queuedNoticeVisible.value = true
            // Kick the sync engine; the network constraint holds it until
            // connectivity exists, so this is safe while offline (§31.6).
            SyncScheduler.syncNow(appContext)
        }
    }

    companion object {
        fun factory(container: AppContainer, context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AppViewModel(container.outboxRepository, context.applicationContext) as T
            }
    }
}
