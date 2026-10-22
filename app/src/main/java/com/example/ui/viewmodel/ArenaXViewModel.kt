package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChatMessageEntity
import com.example.data.local.RefundRequestEntity
import com.example.data.local.RegistrationEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletAccountEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletLedgerEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.data.repository.ArenaXRepository
import com.example.util.ParticipantResultState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class ArenaXViewModel(private val repository: ArenaXRepository) : ViewModel() {

    val currentUser: StateFlow<UserEntity?> = repository.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allTournaments: StateFlow<List<TournamentEntity>> = repository.allTournaments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMatches: StateFlow<List<TournamentMatchEntity>> = repository.allMatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTeams: StateFlow<List<TeamEntity>> = repository.allTeams
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTickets: StateFlow<List<SupportTicketEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allTickets else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allResults: StateFlow<List<TournamentResultEntity>> = repository.allResults
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val walletSettings: StateFlow<WalletSettingsEntity?> = repository.walletSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allLedgerTransactions: StateFlow<List<WalletLedgerEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allLedgerTransactions else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDeposits: StateFlow<List<WalletDepositEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allDeposits else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allWithdrawals: StateFlow<List<WalletWithdrawalEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allWithdrawals else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRefundRequests: StateFlow<List<RefundRequestEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allRefundRequests else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHomeBanners: StateFlow<List<com.example.data.local.HomeBannerEntity>> = repository.allHomeBanners
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user wallet account
    val walletAccount: StateFlow<WalletAccountEntity?> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getWalletAccount(user.id) else flowOf(null)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Logged in user wallet transactions
    val walletLedger: StateFlow<List<WalletLedgerEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getWalletLedger(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user deposit history
    val walletDeposits: StateFlow<List<WalletDepositEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getWalletDeposits(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user withdrawal history
    val userWithdrawals: StateFlow<List<WalletWithdrawalEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserWithdrawals(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user refund requests
    val userRefundRequests: StateFlow<List<RefundRequestEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserRefundRequests(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Wallet Ledger Filter: ALL, DEPOSIT, ENTRY, PRIZE, KILL, REFUND, PENDING, FAILED
    val walletTxFilter = MutableStateFlow("ALL")
    val selectedLedgerTx = MutableStateFlow<WalletLedgerEntity?>(null)
    val showDepositDialog = MutableStateFlow(false)
    val showWithdrawDialog = MutableStateFlow(false)
    val tournamentToResumeAfterDeposit = MutableStateFlow<TournamentEntity?>(null)

    val filteredWalletLedger: StateFlow<List<WalletLedgerEntity>> = combine(
        walletLedger,
        walletTxFilter
    ) { transactions, filter ->
        when (filter) {
            "DEPOSIT" -> transactions.filter { it.transactionType.contains("DEPOSIT") }
            "WITHDRAW" -> transactions.filter { it.transactionType.contains("WITHDRAW") }
            "ENTRY" -> transactions.filter { it.transactionType == "TOURNAMENT_ENTRY" }
            "PRIZE" -> transactions.filter { it.transactionType == "TOURNAMENT_PRIZE" }
            "KILL" -> transactions.filter { it.transactionType == "PER_KILL_REWARD" }
            "REFUND" -> transactions.filter { it.transactionType == "REFUND" }
            "PENDING" -> transactions.filter { it.status == "PENDING" }
            "FAILED" -> transactions.filter { it.status == "FAILED" }
            else -> transactions
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Bottom Navigation tab: 0=Home, 1=Tournaments, 2=Wallet, 3=My Games, 4=Squad & Chat, 5=Profile & Admin
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    // Filters for tournament discovery
    val searchQuery = MutableStateFlow("")
    val modeFilter = MutableStateFlow("ALL") // ALL, SOLO, DUO, SQUAD
    val feeFilter = MutableStateFlow("ALL") // ALL, FREE, PAID
    val statusFilter = MutableStateFlow("ALL") // ALL, OPEN, ONGOING, COMPLETED

    // Filtered tournaments
    val filteredTournaments: StateFlow<List<TournamentEntity>> = combine(
        allTournaments,
        searchQuery,
        modeFilter,
        feeFilter,
        statusFilter
    ) { tournaments, query, mode, fee, status ->
        tournaments.filter { t ->
            val matchesQuery = query.isBlank() || t.name.contains(query, ignoreCase = true) || t.mapName.contains(query, ignoreCase = true)
            val matchesMode = mode == "ALL" || t.mode.equals(mode, ignoreCase = true)
            val matchesFee = when (fee) {
                "FREE" -> t.entryFee == 0.0
                "PAID" -> t.entryFee > 0.0
                else -> true
            }
            val matchesStatus = when (status) {
                "OPEN" -> t.status == "REGISTRATION_OPEN"
                "ONGOING" -> t.status == "ONGOING"
                "COMPLETED" -> t.status == "COMPLETED" || t.status == "FINISHED"
                "ALL" -> t.status != "CANCELLED" && t.status != "ABANDONED" && t.status != "COMPLETED" && t.status != "FINISHED"
                else -> true
            }
            matchesQuery && matchesMode && matchesFee && matchesStatus
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Registrations for the logged in user
    val userRegistrations: StateFlow<List<RegistrationEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserRegistrations(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // User's Support Tickets
    val userTickets: StateFlow<List<SupportTicketEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserTickets(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Team & Team Members
    private val _activeTeamId = MutableStateFlow("")
    val activeTeamId: StateFlow<String> = _activeTeamId.asStateFlow()

    val currentTeamMembers: StateFlow<List<TeamMemberEntity>> = _activeTeamId
        .flatMapLatest { teamId ->
            repository.getTeamMembers(teamId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Global Team Chat Messages (Universal community chat for authenticated users)
    val currentTeamMessages: StateFlow<List<ChatMessageEntity>> = repository.getMessages("GLOBAL", "global_community")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatInitialSubTab = MutableStateFlow(0) // 0: Team Chat, 1: Support Desk

    // Active Support Ticket for conversation
    private val _selectedTicketId = MutableStateFlow<String?>(null)
    val selectedTicketId: StateFlow<String?> = _selectedTicketId.asStateFlow()

    val currentTicketMessages: StateFlow<List<ChatMessageEntity>> = _selectedTicketId
        .flatMapLatest { ticketId ->
            if (ticketId != null) repository.getMessages("SUPPORT", ticketId) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Modals and Sheets
    val selectedTournamentForDetail = MutableStateFlow<TournamentEntity?>(null)
    val tournamentToJoin = MutableStateFlow<TournamentEntity?>(null)
    val tournamentForRoomAccess = MutableStateFlow<TournamentEntity?>(null)
    val showCreateTournamentDialog = MutableStateFlow(false)
    val showCreateTicketDialog = MutableStateFlow(false)
    val showCreateTeamDialog = MutableStateFlow(false)

    // Dedicated Auth UI States
    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _authSuccessMessage = MutableStateFlow<String?>(null)
    val authSuccessMessage: StateFlow<String?> = _authSuccessMessage.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    fun clearAuthMessages() {
        _authError.value = null
        _authSuccessMessage.value = null
    }

    // Dedicated Custom Room & Match Sheets (Section 2 & 4)
    val selectedMatchForRoom = MutableStateFlow<TournamentMatchEntity?>(null)
    val selectedMatchForReschedule = MutableStateFlow<TournamentMatchEntity?>(null)
    val selectedTournamentForMatches = MutableStateFlow<TournamentEntity?>(null)

    // Snackbar notifications
    private val _snackbarEvent = MutableSharedFlow<String>()
    val snackbarEvent: SharedFlow<String> = _snackbarEvent.asSharedFlow()

    fun selectTab(tab: Int) {
        _selectedTab.value = tab
        if (tab == 4) {
            refreshTeamChatMessages()
        }
        if (tab == 5 && repository.isAuthorizedAdmin(currentUser.value)) {
            refreshAdminFinancialData()
        }
    }

    fun openSupportDesk() {
        chatInitialSubTab.value = 1
        selectTab(4)
    }

    fun openTeamChat() {
        chatInitialSubTab.value = 0
        selectTab(4)
    }

    fun refreshAdminFinancialData() {
        if (!repository.isAuthorizedAdmin(currentUser.value)) return
        viewModelScope.launch {
            repository.syncAdminFinancialData()
            repository.syncAdminTickets()
        }
    }

    fun selectTicket(ticketId: String?) {
        _selectedTicketId.value = ticketId
        if (ticketId != null) {
            viewModelScope.launch {
                repository.syncChatMessages("SUPPORT", ticketId)
            }
        }
    }

    fun postNotification(message: String) {
        viewModelScope.launch {
            _snackbarEvent.emit(message)
        }
    }

    fun getMatchesForTournament(tournamentId: String): Flow<List<TournamentMatchEntity>> {
        return repository.getMatchesForTournament(tournamentId)
    }

    fun openRoomAccess(tournament: TournamentEntity) {
        tournamentForRoomAccess.value = null
        viewModelScope.launch {
            val res = repository.getTournamentRoomAccess(tournament.id)
            if (res.isSuccess) {
                val (roomId, roomPass) = res.getOrThrow()
                if (roomId.isNotBlank()) {
                    tournamentForRoomAccess.value = tournament.copy(
                        roomId = roomId,
                        roomPassword = roomPass,
                        roomReleased = true
                    )
                } else {
                    postNotification("Room credentials have not been published yet.")
                }
            } else {
                tournamentForRoomAccess.value = null
                postNotification(
                    res.exceptionOrNull()?.message
                        ?: "Only confirmed registered players can view room credentials."
                )
            }
        }
    }

    // --- Authentication Actions ---
    fun login(email: String, pass: String, onDone: (Boolean) -> Unit = {}) {
        Log.d("ArenaX_Auth", "ViewModel login initiated for email: ${com.example.data.remote.supabase.maskEmail(email)}")
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                when (val res = repository.login(email, pass)) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        Log.d("ArenaX_Auth", "ViewModel login succeeded for user ID: ${res.user.id}")
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty().ifBlank { res.user.username.orEmpty() }.ifBlank { "Player" }
                        postNotification("Welcome back, $displayName!")
                        onDone(true)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        Log.d("ArenaX_Auth", "ViewModel login received confirmation pending")
                        _authError.value = null
                        _authSuccessMessage.value = res.message
                        onDone(false)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        Log.w("ArenaX_Auth", "ViewModel login received error: ${res.message}")
                        _authError.value = res.message
                        _authSuccessMessage.value = null
                        onDone(false)
                    }
                }
            } catch (e: Exception) {
                Log.e("ArenaX_Auth", "Unexpected exception during login: ${e.message}", e)
                _authError.value = "An unexpected error occurred during login. Please try again."
                onDone(false)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun signup(
        fullName: String,
        username: String,
        email: String,
        pass: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String = "",
        onDone: (Boolean) -> Unit = {}
    ) {
        Log.d("ArenaX_Auth", "ViewModel signup initiated for email: ${com.example.data.remote.supabase.maskEmail(email)}")
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                if (ign.isBlank() || uid.isBlank()) {
                    _authError.value = "Free Fire IGN and UID are required!"
                    onDone(false)
                    return@launch
                }
                if (email.isBlank() || pass.isBlank()) {
                    _authError.value = "Email and password are required!"
                    onDone(false)
                    return@launch
                }
                val hasMinLength = pass.length >= 6
                val hasUpperCase = pass.any { it.isUpperCase() }
                val hasLowerCase = pass.any { it.isLowerCase() }
                val hasDigit = pass.any { it.isDigit() }
                if (!hasMinLength || !hasUpperCase || !hasLowerCase || !hasDigit) {
                    _authError.value = "Password must be at least 6 characters and include at least one uppercase letter (A-Z), one lowercase letter (a-z), and one number (0-9)."
                    onDone(false)
                    return@launch
                }
                when (val res = repository.signup(fullName, username, email, ign, uid, mode, teamName, pass, mobileNumber)) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        Log.d("ArenaX_Auth", "ViewModel signup succeeded for user ID: ${res.user.id}")
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty().ifBlank { res.user.username.orEmpty() }.ifBlank { "Player" }
                        postNotification("Account registered! Welcome to Revora, $displayName!")
                        onDone(true)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        Log.d("ArenaX_Auth", "ViewModel signup received confirmation pending message")
                        _authError.value = null
                        _authSuccessMessage.value = res.message
                        onDone(false)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        Log.w("ArenaX_Auth", "ViewModel signup received error: ${res.message}")
                        _authError.value = res.message
                        _authSuccessMessage.value = null
                        onDone(false)
                    }
                }
            } catch (e: Exception) {
                Log.e("ArenaX_Auth", "Unexpected exception during signup: ${e.message}", e)
                _authError.value = "An unexpected error occurred during registration. Please try again."
                onDone(false)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            tournamentForRoomAccess.value = null
            repository.logout()
            postNotification("Logged out successfully")
        }
    }

    fun handleAuthCallbackIntent(intent: android.content.Intent?) {
        if (intent == null || !repository.isAuthCallbackIntent(intent)) return
        val callbackIntent = android.content.Intent(intent)
        intent.data = null
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                when (val res = repository.handleAuthDeepLink(callbackIntent)) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty()
                            .ifBlank { res.user.username.orEmpty() }
                            .ifBlank { "Player" }
                        val msg = "Email verified! Welcome to Revora, $displayName!"
                        _authSuccessMessage.value = msg
                        postNotification(msg)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        _authError.value = null
                        _authSuccessMessage.value = res.message
                        postNotification(res.message)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        _authError.value = res.message
                        _authSuccessMessage.value = null
                        postNotification(res.message)
                    }
                }
            } catch (e: Exception) {
                Log.e("ArenaX_Auth", "Unexpected error handling auth callback intent: ${e.message}", e)
                val msg = "Failed to verify email link. Please try logging in."
                _authError.value = msg
                postNotification(msg)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun updateProfile(ign: String, uid: String, mode: String, team: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val updated = user.copy(
                freeFireIgn = ign,
                freeFireUid = uid,
                preferredMode = mode,
                teamName = team
            )
            repository.updateUserProfile(updated)
            postNotification("Player profile updated!")
        }
    }

    fun switchUserRole(newRole: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.switchUserRole(user.id, newRole)
            if (res.isSuccess) {
                postNotification("Switched view mode to $newRole")
            } else {
                val msg = res.exceptionOrNull()?.message ?: "Role change requires admin authorization"
                postNotification(msg)
            }
        }
    }

    // --- Tournament Registration Action ---
    fun joinTournament(
        tournament: TournamentEntity,
        playerIgn: String,
        playerUid: String,
        teamName: String,
        teammates: String,
        paymentMethod: String,
        onSuccess: () -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.registerForTournament(
                tournamentId = tournament.id,
                user = user,
                playerIgn = playerIgn,
                playerUid = playerUid,
                teamName = teamName,
                teammateList = teammates,
                paymentMethod = paymentMethod
            )
            if (res.isSuccess) {
                val reg = res.getOrThrow()
                postNotification("Slot #${reg.slotNumber} Confirmed! Ref: ${reg.transactionRef}")
                tournamentToJoin.value = null
                onSuccess()
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Registration failed")
            }
        }
    }

    // --- Messaging ---
    private var lastTeamMessageTimestamp = 0L

    fun refreshTeamChatMessages() {
        viewModelScope.launch {
            repository.syncChatMessages("GLOBAL", "global_community")
        }
    }

    fun sendTeamMessage(text: String) {
        val user = currentUser.value ?: return
        val cleanText = text.trim()
        if (cleanText.isBlank()) return
        if (cleanText.length > 500) {
            postNotification("Message is too long (maximum 500 characters).")
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastTeamMessageTimestamp < 800L) {
            postNotification("Please wait a moment before sending another message.")
            return
        }
        lastTeamMessageTimestamp = now

        viewModelScope.launch {
            val res = repository.sendChatMessage("GLOBAL", "global_community", user, cleanText)
            if (res.isFailure) {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to deliver message.")
            }
        }
    }

    fun sendTicketMessage(ticketId: String, text: String) {
        val user = currentUser.value ?: return
        val cleanText = text.trim()
        if (cleanText.isBlank()) return
        if (cleanText.length > 1000) {
            postNotification("Message is too long (maximum 1000 characters).")
            return
        }
        viewModelScope.launch {
            val res = repository.sendChatMessage("SUPPORT", ticketId, user, cleanText)
            if (res.isFailure) {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to deliver message.")
            }
        }
    }

    // --- Support Tickets ---
    fun createTicket(category: String, title: String, description: String) {
        val user = currentUser.value ?: return
        if (title.isBlank() || description.isBlank()) {
            postNotification("Please fill in title and description")
            return
        }
        viewModelScope.launch {
            val res = repository.createSupportTicket(user, category, title, description)
            if (res.isSuccess) {
                val ticket = res.getOrThrow()
                _selectedTicketId.value = ticket.id
                showCreateTicketDialog.value = false
                postNotification("Support ticket #${ticket.id.takeLast(4)} submitted!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to submit support ticket.")
            }
        }
    }

    fun updateTicketStatus(ticketId: String, status: String) {
        viewModelScope.launch {
            val res = repository.updateTicketStatus(ticketId, status)
            if (res.isSuccess) {
                postNotification("Ticket marked as $status")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update ticket status.")
            }
        }
    }

    // --- Teams ---
    fun createTeam(name: String, tag: String) {
        val user = currentUser.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val res = repository.createTeam(name, tag, user)
            if (res.isSuccess) {
                val team = res.getOrThrow()
                _activeTeamId.value = team.id
                showCreateTeamDialog.value = false
                postNotification("Squad ${team.name} created!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to create squad.")
            }
        }
    }

    fun addTeammate(ign: String, uid: String) {
        if (ign.isBlank() || uid.isBlank()) return
        viewModelScope.launch {
            val res = repository.addTeamMember(_activeTeamId.value, ign, uid)
            if (res.isSuccess) {
                postNotification("Teammate $ign added to roster!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to add teammate.")
            }
        }
    }

    fun removeTeammate(memberId: String) {
        viewModelScope.launch {
            val res = repository.removeTeamMember(memberId)
            if (res.isSuccess) {
                postNotification("Member removed")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to remove member.")
            }
        }
    }

    // --- Tournament & Multiple Matches Creation (Section 2, 3, 4) ---
    fun createTournamentWithMatches(
        tournament: TournamentEntity,
        matches: List<TournamentMatchEntity>
    ) {
        viewModelScope.launch {
            val res = repository.createTournamentWithMatches(tournament, matches)
            if (res.isSuccess) {
                showCreateTournamentDialog.value = false
                postNotification("Tournament '${tournament.name}' and ${matches.size} match(es) published!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to publish tournament.")
            }
        }
    }

    fun updateTournament(
        tournament: TournamentEntity,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.updateTournament(tournament)
            if (res.isSuccess) {
                val updated = res.getOrThrow()
                if (selectedTournamentForDetail.value?.id == tournament.id ||
                    selectedTournamentForDetail.value?.id == updated.id
                ) {
                    selectedTournamentForDetail.value = updated
                }
                if (selectedTournamentForMatches.value?.id == tournament.id ||
                    selectedTournamentForMatches.value?.id == updated.id
                ) {
                    selectedTournamentForMatches.value = updated
                }
                val msg = "Tournament '${updated.name}' updated!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update tournament."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun addMatch(match: TournamentMatchEntity) {
        viewModelScope.launch {
            val res = repository.addMatchToTournament(match)
            if (res.isSuccess) {
                postNotification("Match #${match.matchNumber} added to schedule!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to add match.")
            }
        }
    }

    fun updateMatch(match: TournamentMatchEntity) {
        viewModelScope.launch {
            val res = repository.updateMatch(match)
            if (res.isSuccess) {
                postNotification("Match #${match.matchNumber} updated!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update match.")
            }
        }
    }

    fun updateMatchStatus(matchId: String, status: String) {
        viewModelScope.launch {
            val res = repository.updateMatchStatus(matchId, status)
            if (res.isSuccess) {
                postNotification("Match status updated to $status")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update match status.")
            }
        }
    }

    fun deleteMatch(matchId: String) {
        viewModelScope.launch {
            val res = repository.deleteMatch(matchId)
            if (res.isSuccess) {
                postNotification("Match removed from schedule.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to delete match.")
            }
        }
    }

    fun rescheduleMatch(matchId: String, newStartTime: Long, newEndTime: Long?) {
        viewModelScope.launch {
            val res = repository.rescheduleMatch(matchId, newStartTime, newEndTime)
            if (res.isSuccess) {
                postNotification("Match schedule updated in IST. Participants notified.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to reschedule match.")
            }
        }
    }

    fun cancelTournament(
        tournamentId: String,
        reason: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.cancelTournament(tournamentId, reason)
            if (res.isSuccess) {
                val msg = res.getOrNull() ?: "Tournament cancelled."
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to cancel tournament."
                postNotification("Error: $err")
                onResult(false, err)
            }
        }
    }

    fun cancelMatch(
        matchId: String,
        tournamentId: String,
        reason: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.cancelTournamentMatch(matchId, tournamentId, reason)
            if (res.isSuccess) {
                val msg = res.getOrNull() ?: "Match cancelled."
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to cancel match."
                postNotification("Error: $err")
                onResult(false, err)
            }
        }
    }

    // --- Custom Room Management (Section 4) ---
    fun updateMatchRoom(
        matchId: String,
        roomId: String?,
        roomPassword: String?,
        isPublished: Boolean,
        status: String = "READY"
    ) {
        viewModelScope.launch {
            val res = repository.updateMatchRoom(matchId, roomId, roomPassword, isPublished, status)
            if (res.isSuccess) {
                val action = if (isPublished) "published to verified players" else "saved as private draft"
                postNotification("Match room credentials $action!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update match room credentials.")
            }
        }
    }

    fun publishRoom(tournamentId: String, roomId: String, pass: String) {
        if (roomId.isBlank() || pass.isBlank()) {
            postNotification("Please provide both Room ID and Password")
            return
        }
        viewModelScope.launch {
            val res = repository.publishRoomCredentials(tournamentId, roomId, pass)
            if (res.isSuccess) {
                postNotification("Custom Room credentials released to verified players!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to publish room credentials.")
            }
        }
    }

    fun updateTournamentStatus(tournamentId: String, status: String) {
        viewModelScope.launch {
            val res = repository.updateTournamentStatus(tournamentId, status)
            if (res.isSuccess) {
                selectedTournamentForDetail.value?.let { current ->
                    if (current.id == tournamentId) {
                        selectedTournamentForDetail.value = current.copy(status = status)
                    }
                }
                selectedTournamentForMatches.value?.let { current ->
                    if (current.id == tournamentId) {
                        selectedTournamentForMatches.value = current.copy(status = status)
                    }
                }
                postNotification("Tournament status updated to $status")
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update tournament status."
                postNotification(err)
            }
        }
    }

    fun getRegistrationsForTournament(tournamentId: String): Flow<List<RegistrationEntity>> =
        repository.getRegistrationsForTournament(tournamentId)

    fun syncRegistrationsForTournament(tournamentId: String) {
        viewModelScope.launch {
            repository.syncRegistrationsForTournament(tournamentId)
        }
    }

    fun getTournamentResults(tournamentId: String): Flow<List<TournamentResultEntity>> =
        repository.getResultsForTournament(tournamentId)

    fun saveMatchResultsDraft(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveMatchResultsDraft(tournamentId, matchId, results)
            postNotification("Match results draft saved locally.")
            onComplete()
        }
    }

    fun distributeMatchResultsAndRewards(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>,
        onComplete: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.distributeMatchResultsAndRewards(tournamentId, matchId, results)
            if (res.isSuccess) {
                val report = res.getOrNull()
                postNotification(report?.message ?: "Results published and rewards distributed!")
                onComplete(true, report?.message ?: "Rewards distributed successfully.")
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to distribute rewards."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun recordTournamentResults(
        tournamentId: String,
        matchId: String?,
        results: List<TournamentResultEntity>
    ) {
        viewModelScope.launch {
            repository.recordTournamentResults(tournamentId, matchId, results)
            postNotification("Official match results and per-kill rewards recorded!")
        }
    }

    // --- Wallet & Coins Actions ---

    fun openDepositDialog(forTournament: TournamentEntity? = null) {
        tournamentToResumeAfterDeposit.value = forTournament
        showDepositDialog.value = true
    }

    fun openWithdrawDialog() {
        showWithdrawDialog.value = true
    }

    fun submitManualDeposit(
        amountInr: Int,
        utrNumber: String,
        payerUpiId: String = "",
        screenshotUri: String? = null,
        onResult: (Boolean, String, WalletDepositEntity?) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.submitManualUpiDeposit(
                userId = user.id,
                amountInr = amountInr,
                utrNumber = utrNumber,
                payerUpiId = payerUpiId,
                screenshotUri = screenshotUri
            )
            if (res.isSuccess) {
                val deposit = res.getOrThrow()
                postNotification("Deposit request submitted! UTR: ${deposit.utrNumber} under verification.")
                onResult(true, "Deposit verification request submitted successfully.", deposit)
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "Deposit submission failed"
                postNotification(errMsg)
                onResult(false, errMsg, null)
            }
        }
    }

    fun approveDeposit(depositId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.approveDeposit(depositId, admin.id)
            if (res.isSuccess) {
                val (deposit, _) = res.getOrThrow()
                postNotification("Deposit ${deposit.id} approved! +${deposit.coinAmount} AC credited to player.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Deposit approval failed")
            }
        }
    }

    fun rejectDeposit(depositId: String, reason: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.rejectDeposit(depositId, admin.id, reason)
            if (res.isSuccess) {
                postNotification("Deposit request rejected. Reason: $reason")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Deposit rejection failed")
            }
        }
    }

    fun submitWithdrawal(
        amountAc: Int,
        receivingUpiId: String,
        onResult: (Boolean, String, WalletWithdrawalEntity?) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.submitWithdrawalRequest(
                userId = user.id,
                amountAc = amountAc,
                receivingUpiId = receivingUpiId
            )
            if (res.isSuccess) {
                val withdrawal = res.getOrThrow()
                postNotification("Withdrawal of ${withdrawal.coinAmount} AC reserved. Payout pending admin review.")
                onResult(true, "Withdrawal request submitted successfully.", withdrawal)
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "Withdrawal request failed"
                postNotification(errMsg)
                onResult(false, errMsg, null)
            }
        }
    }

    fun markWithdrawalProcessing(withdrawalId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.markWithdrawalProcessing(withdrawalId, admin.id)
            if (res.isSuccess) {
                postNotification("Withdrawal $withdrawalId marked as PROCESSING.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update withdrawal")
            }
        }
    }

    fun completeWithdrawalPayout(withdrawalId: String, payoutUtr: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.approveAndCompleteWithdrawalPayout(withdrawalId, admin.id, payoutUtr)
            if (res.isSuccess) {
                postNotification("Withdrawal payout completed! UTR: $payoutUtr recorded.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Withdrawal payout completion failed")
            }
        }
    }

    fun rejectWithdrawal(withdrawalId: String, reason: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.rejectWithdrawal(withdrawalId, admin.id, reason)
            if (res.isSuccess) {
                postNotification("Withdrawal rejected. Reserved funds refunded to player.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Withdrawal rejection failed")
            }
        }
    }

    fun initiateDeposit(
        amountInr: Int,
        onOrderCreated: (WalletDepositEntity) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.initiateDepositOrder(user.id, amountInr)
            if (res.isSuccess) {
                val order = res.getOrThrow()
                onOrderCreated(order)
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Deposit initiation failed")
            }
        }
    }

    fun verifyDeposit(
        orderId: String,
        paymentId: String,
        signature: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.verifyAndCreditDeposit(orderId, paymentId, signature)
            if (res.isSuccess) {
                postNotification("Payment verified and credited.")
                showDepositDialog.value = false
                onSuccess()
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Payment verification failed")
            }
        }
    }

    fun requestRefund(
        tournamentId: String,
        tournamentName: String,
        registrationId: String,
        amountAc: Int,
        reason: String
    ) {
        val user = currentUser.value ?: return
        if (reason.isBlank()) {
            postNotification("Please provide a reason for the refund request.")
            return
        }
        viewModelScope.launch {
            val res = repository.requestRefund(user.id, tournamentId, tournamentName, registrationId, amountAc, reason)
            if (res.isSuccess) {
                postNotification("Refund request submitted for review ($amountAc AC)")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Refund submission failed")
            }
        }
    }

    fun approveRefund(requestId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.approveRefund(requestId, admin.id)
            if (res.isSuccess) {
                postNotification("Refund approved and credited back to player's wallet!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Refund approval failed")
            }
        }
    }

    fun updateWalletSettings(settings: WalletSettingsEntity) {
        viewModelScope.launch {
            val res = repository.updateWalletSettings(settings)
            if (res.isSuccess) {
                postNotification("Wallet economy settings updated!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update wallet settings.")
            }
        }
    }

    private val _isUploadingImage = MutableStateFlow(false)
    val isUploadingImage: StateFlow<Boolean> = _isUploadingImage.asStateFlow()

    fun uploadImageFromUri(
        context: android.content.Context,
        uri: android.net.Uri,
        folder: String,
        onUploaded: (String) -> Unit
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isUploadingImage.value = true
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    val userId = currentUser.value?.id ?: "anon"
                    val fileName = "${userId}_${System.currentTimeMillis()}.jpg"
                    val res = repository.uploadPaymentOrQrImage(folder, fileName, bytes)
                    if (res.isSuccess) {
                        val publicUrl = res.getOrThrow()
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            onUploaded(publicUrl)
                            postNotification("Image uploaded to cloud storage!")
                        }
                    } else {
                        // Persist a local copy in cacheDir so AsyncImage can render it reliably even if cloud bucket is offline
                        val localFile = java.io.File(context.cacheDir, fileName)
                        localFile.writeBytes(bytes)
                        val fallbackUri = localFile.toURI().toString()
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            onUploaded(fallbackUri)
                            postNotification("Image attached locally")
                        }
                    }
                } else {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onUploaded(uri.toString())
                    }
                }
            } catch (e: Exception) {
                Log.w("ArenaXViewModel", "Error reading/uploading image URI: ${e.message}")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onUploaded(uri.toString())
                }
            } finally {
                _isUploadingImage.value = false
            }
        }
    }

    init {
        viewModelScope.launch {
            combine(currentUser, allTeams, repository.allTeamMembers) { user, teams, members ->
                if (user != null) {
                    val cleanUserTeam = user.teamName.trim().takeIf {
                        it.isNotEmpty() &&
                            !it.equals("Team Phoenix", ignoreCase = true) &&
                            !it.equals("Team Phoenix Esports", ignoreCase = true) &&
                            !it.equals("apex eSports", ignoreCase = true)
                    }
                    val memberTeamIds = members.filter {
                        it.userId == user.id ||
                            (user.freeFireUid.isNotBlank() && it.uid.equals(user.freeFireUid, ignoreCase = true))
                    }.map { it.teamId }.toSet()

                    val userTeam = teams.firstOrNull { it.leaderUserId == user.id }
                        ?: teams.firstOrNull { it.id in memberTeamIds }
                        ?: teams.firstOrNull { cleanUserTeam != null && it.name.equals(cleanUserTeam, ignoreCase = true) }

                    userTeam?.id ?: ""
                } else {
                    ""
                }
            }.collect { resolvedId ->
                _activeTeamId.value = resolvedId
            }
        }
        viewModelScope.launch {
            userTickets.collect { tickets ->
                if (_selectedTicketId.value == null && tickets.isNotEmpty()) {
                    _selectedTicketId.value = tickets.first().id
                }
            }
        }
    }

    // --- Home Banner Actions ---
    fun createHomeBanner(banner: com.example.data.local.HomeBannerEntity) {
        viewModelScope.launch {
            val res = repository.createHomeBanner(banner)
            if (res.isSuccess) {
                postNotification("Banner '${banner.title}' added!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to create banner.")
            }
        }
    }

    fun updateHomeBanner(banner: com.example.data.local.HomeBannerEntity) {
        viewModelScope.launch {
            val res = repository.updateHomeBanner(banner)
            if (res.isSuccess) {
                postNotification("Banner '${banner.title}' updated!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update banner.")
            }
        }
    }

    fun toggleHomeBannerActive(banner: com.example.data.local.HomeBannerEntity) {
        viewModelScope.launch {
            val updated = banner.copy(isActive = !banner.isActive)
            val res = repository.updateHomeBanner(updated)
            if (res.isSuccess) {
                val stateLabel = if (updated.isActive) "enabled" else "disabled"
                postNotification("Banner '${banner.title}' $stateLabel")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update banner status.")
            }
        }
    }

    fun moveHomeBannerOrder(banner: com.example.data.local.HomeBannerEntity, delta: Int) {
        viewModelScope.launch {
            val newOrder = (banner.displayOrder + delta).coerceAtLeast(1)
            val res = repository.updateHomeBanner(banner.copy(displayOrder = newOrder))
            if (res.isSuccess) {
                postNotification("Banner '${banner.title}' order set to #$newOrder")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to reorder banner.")
            }
        }
    }

    fun deleteHomeBanner(bannerId: String) {
        viewModelScope.launch {
            val res = repository.deleteHomeBanner(bannerId)
            if (res.isSuccess) {
                postNotification("Banner removed")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to remove banner.")
            }
        }
    }
}


