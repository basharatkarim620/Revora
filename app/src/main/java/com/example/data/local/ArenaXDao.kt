package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ArenaXDao {

    // --- Users & Profiles ---
    @Query("SELECT * FROM users WHERE isLoggedIn = 1 LIMIT 1")
    fun getCurrentUser(): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE isLoggedIn = 1 LIMIT 1")
    suspend fun getCurrentUserOnce(): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("UPDATE users SET isLoggedIn = 0")
    suspend fun logoutAllUsers()

    @Query("UPDATE users SET isLoggedIn = 1 WHERE id = :id")
    suspend fun loginUser(id: String)

    // --- Tournaments ---
    @Query("SELECT * FROM tournaments ORDER BY matchTimeMillis ASC")
    fun getAllTournaments(): Flow<List<TournamentEntity>>

    @Query("SELECT * FROM tournaments ORDER BY matchTimeMillis ASC")
    suspend fun getAllTournamentsOnce(): List<TournamentEntity>

    @Query("SELECT * FROM tournaments WHERE id = :id LIMIT 1")
    fun getTournamentById(id: String): Flow<TournamentEntity?>

    @Query("SELECT * FROM tournaments WHERE id = :id LIMIT 1")
    suspend fun getTournamentByIdOnce(id: String): TournamentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTournament(tournament: TournamentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTournaments(tournaments: List<TournamentEntity>)

    @Query("DELETE FROM tournaments")
    suspend fun clearAllTournaments()

    @Query("DELETE FROM tournaments WHERE id NOT IN (:ids)")
    suspend fun deleteTournamentsNotIn(ids: List<String>)

    @Query("DELETE FROM tournaments WHERE id = :tournamentId")
    suspend fun deleteTournamentById(tournamentId: String)

    @androidx.room.Transaction
    suspend fun reconcileTournaments(tournaments: List<TournamentEntity>) {
        if (tournaments.isEmpty()) {
            clearAllTournaments()
        } else {
            deleteTournamentsNotIn(tournaments.map { it.id })
            insertTournaments(tournaments)
        }
    }

    @Update
    suspend fun updateTournament(tournament: TournamentEntity)

    @Query("UPDATE tournaments SET status = :status WHERE id = :tournamentId")
    suspend fun updateTournamentStatus(tournamentId: String, status: String)

    @Query("UPDATE tournaments SET roomId = NULL, roomPassword = NULL, roomReleased = 0 WHERE id = :tournamentId")
    suspend fun clearTournamentRoomCredentials(tournamentId: String)

    @Query("UPDATE tournaments SET roomId = NULL, roomPassword = NULL, roomReleased = 0")
    suspend fun clearAllTournamentRoomCredentials()

    @Query("UPDATE tournament_matches SET status = :status WHERE id = :matchId")
    suspend fun updateMatchStatus(matchId: String, status: String)

    @Query("UPDATE tournament_matches SET status = :status WHERE tournamentId = :tournamentId")
    suspend fun updateMatchesStatusForTournament(tournamentId: String, status: String)

    @Query("UPDATE tournament_matches SET roomId = NULL, roomPassword = NULL, isRoomPublished = 0 WHERE tournamentId = :tournamentId")
    suspend fun clearMatchRoomCredentialsForTournament(tournamentId: String)

    @Query("UPDATE tournament_matches SET roomId = NULL, roomPassword = NULL, isRoomPublished = 0")
    suspend fun clearAllMatchRoomCredentials()

    @Query("UPDATE registrations SET status = 'CANCELLED', paymentStatus = CASE WHEN paymentStatus = 'FREE' OR entryFeePaid <= 0 THEN 'FREE' ELSE 'REFUNDED' END WHERE tournamentId = :tournamentId")
    suspend fun cancelTournamentRegistrations(tournamentId: String)

    @Query("SELECT COUNT(*) FROM tournaments")
    suspend fun getTournamentCount(): Int

    @Query("DELETE FROM tournaments WHERE id LIKE 'tour_%' OR id NOT LIKE '%-%-%-%-%'")
    suspend fun deleteLegacyTournaments()

    @Query("DELETE FROM tournament_matches WHERE id LIKE 'match_%' OR tournamentId LIKE 'tour_%' OR tournamentId NOT LIKE '%-%-%-%-%'")
    suspend fun deleteLegacyMatches()

    @Query("UPDATE registrations SET tournamentId = '4da1837c-e6f7-455d-beb6-d4e42404ea5e' WHERE tournamentId = 'tour_daily_booyah_cup'")
    suspend fun remapLegacyRegistrationsBooyah()

    @Query("UPDATE registrations SET tournamentId = '89748b90-0108-4053-b4d3-a6055e4d5e4c' WHERE tournamentId = 'tour_ff_scrims_s4'")
    suspend fun remapLegacyRegistrationsScrims()

    @Query("UPDATE registrations SET tournamentId = 'eece486b-33d5-4940-9b1e-d7371d68037c' WHERE tournamentId = 'tour_lone_wolf_duo'")
    suspend fun remapLegacyRegistrationsLoneWolf()

    @Query("UPDATE registrations SET tournamentId = '95cab462-4555-43c0-8d37-8b6838f0444e' WHERE tournamentId = 'tour_midnight_solo_snipers'")
    suspend fun remapLegacyRegistrationsSnipers()

    @Query("DELETE FROM registrations WHERE tournamentId LIKE 'tour_%' OR tournamentId NOT LIKE '%-%-%-%-%' OR userId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteInvalidRegistrations()

    @Query("DELETE FROM users WHERE id IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoUsers()

    @Query("UPDATE users SET teamName = '' WHERE LOWER(TRIM(teamName)) IN ('team phoenix', 'apex esports', 'team apex') AND id NOT IN (SELECT leaderUserId FROM teams)")
    suspend fun clearLegacyDefaultTeamNames()

    @Query("DELETE FROM teams WHERE id = 'team_01' OR leaderUserId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoTeams()

    @Query("DELETE FROM team_members WHERE teamId = 'team_01' OR id IN ('m1', 'm2', 'm3', 'm4')")
    suspend fun deleteSeededDemoTeamMembers()

    @Query("DELETE FROM chat_messages WHERE id IN ('c1', 'c2', 'c3', 'c4') OR senderId IN ('usr_main_player', 'usr_admin', 'usr_2', 'usr_3')")
    suspend fun deleteSeededDemoChatMessages()

    @Query("DELETE FROM support_tickets WHERE id = 't1' OR userId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoTickets()

    @Query("DELETE FROM tournament_results WHERE id IN ('r1', 'r2', 'r3')")
    suspend fun deleteSeededDemoResults()

    @Query("DELETE FROM wallet_accounts WHERE id = 'wal_usr_main' OR userId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoWallets()

    @Query("DELETE FROM wallet_ledger WHERE id IN ('tx_seed_01', 'tx_seed_02') OR userId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoLedger()

    @Query("DELETE FROM wallet_deposits WHERE id IN ('DEP-1001', 'DEP-1002') OR userId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoDeposits()

    @Query("DELETE FROM wallet_withdrawals WHERE id = 'WTH-2001' OR userId IN ('usr_main_player', 'usr_admin')")
    suspend fun deleteSeededDemoWithdrawals()

    @Query("DELETE FROM home_banners WHERE id IN ('banner_01', 'banner_02', 'banner_03')")
    suspend fun deleteSeededDemoBanners()

    @androidx.room.Transaction
    suspend fun purgeLegacyTournamentData() {
        remapLegacyRegistrationsBooyah()
        remapLegacyRegistrationsScrims()
        remapLegacyRegistrationsLoneWolf()
        remapLegacyRegistrationsSnipers()
        deleteInvalidRegistrations()
        deleteLegacyTournaments()
        deleteLegacyMatches()
        deleteSeededDemoUsers()
        deleteSeededDemoTeams()
        deleteSeededDemoTeamMembers()
        clearLegacyDefaultTeamNames()
        deleteSeededDemoChatMessages()
        deleteSeededDemoTickets()
        deleteSeededDemoResults()
        deleteSeededDemoWallets()
        deleteSeededDemoLedger()
        deleteSeededDemoDeposits()
        deleteSeededDemoWithdrawals()
        deleteSeededDemoBanners()
    }

    // --- Matches (Section 2 & 4) ---
    @Query("SELECT * FROM tournament_matches WHERE tournamentId = :tournamentId ORDER BY matchNumber ASC, startTimeMillis ASC")
    fun getMatchesForTournament(tournamentId: String): Flow<List<TournamentMatchEntity>>

    @Query("SELECT * FROM tournament_matches WHERE tournamentId = :tournamentId ORDER BY matchNumber ASC, startTimeMillis ASC")
    suspend fun getMatchesForTournamentOnce(tournamentId: String): List<TournamentMatchEntity>

    @Query("SELECT * FROM tournament_matches ORDER BY startTimeMillis ASC")
    fun getAllMatches(): Flow<List<TournamentMatchEntity>>

    @Query("SELECT * FROM tournament_matches WHERE id = :matchId LIMIT 1")
    suspend fun getMatchById(matchId: String): TournamentMatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatch(match: TournamentMatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatches(matches: List<TournamentMatchEntity>)

    @Query("DELETE FROM tournament_matches")
    suspend fun clearAllMatches()

    @Query("DELETE FROM tournament_matches WHERE id NOT IN (:ids)")
    suspend fun deleteMatchesNotIn(ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileMatches(matches: List<TournamentMatchEntity>) {
        if (matches.isEmpty()) {
            clearAllMatches()
        } else {
            deleteMatchesNotIn(matches.map { it.id })
            insertMatches(matches)
        }
    }

    @Query("DELETE FROM tournament_matches WHERE tournamentId = :tournamentId")
    suspend fun clearMatchesForTournament(tournamentId: String)

    @Query("DELETE FROM tournament_matches WHERE tournamentId = :tournamentId AND id NOT IN (:ids)")
    suspend fun deleteMatchesForTournamentNotIn(tournamentId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileTournamentMatches(tournamentId: String, matches: List<TournamentMatchEntity>) {
        if (matches.isEmpty()) {
            clearMatchesForTournament(tournamentId)
        } else {
            deleteMatchesForTournamentNotIn(tournamentId, matches.map { it.id })
            insertMatches(matches)
        }
    }

    @Update
    suspend fun updateMatch(match: TournamentMatchEntity)

    @Query("DELETE FROM tournament_matches WHERE id = :matchId")
    suspend fun deleteMatch(matchId: String)

    @Query("UPDATE tournament_matches SET roomId = :roomId, roomPassword = :roomPassword, isRoomPublished = :isPublished, roomCreationStatus = :status WHERE id = :matchId")
    suspend fun updateMatchRoom(matchId: String, roomId: String?, roomPassword: String?, isPublished: Boolean, status: String)

    // --- Registrations ---
    @Query("SELECT * FROM registrations WHERE userId = :userId ORDER BY registeredAt DESC")
    fun getRegistrationsForUser(userId: String): Flow<List<RegistrationEntity>>

    @Query("SELECT * FROM registrations ORDER BY registeredAt DESC")
    suspend fun getAllRegistrationsOnce(): List<RegistrationEntity>

    @Query("SELECT * FROM registrations WHERE tournamentId = :tournamentId ORDER BY slotNumber ASC")
    fun getRegistrationsForTournament(tournamentId: String): Flow<List<RegistrationEntity>>

    @Query("SELECT * FROM registrations WHERE tournamentId = :tournamentId ORDER BY slotNumber ASC")
    suspend fun getRegistrationsForTournamentOnce(tournamentId: String): List<RegistrationEntity>

    @Query("SELECT * FROM registrations WHERE tournamentId = :tournamentId AND userId = :userId LIMIT 1")
    suspend fun getRegistration(tournamentId: String, userId: String): RegistrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRegistration(registration: RegistrationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRegistrations(registrations: List<RegistrationEntity>)

    @Query("DELETE FROM registrations WHERE tournamentId = :tournamentId")
    suspend fun clearRegistrationsForTournament(tournamentId: String)

    @Query("DELETE FROM registrations WHERE tournamentId = :tournamentId AND id NOT IN (:ids)")
    suspend fun deleteRegistrationsForTournamentNotIn(tournamentId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileTournamentRegistrations(tournamentId: String, registrations: List<RegistrationEntity>) {
        if (registrations.isEmpty()) {
            clearRegistrationsForTournament(tournamentId)
        } else {
            deleteRegistrationsForTournamentNotIn(tournamentId, registrations.map { it.id })
            insertRegistrations(registrations)
        }
    }

    @Query("DELETE FROM registrations WHERE userId = :userId")
    suspend fun clearRegistrationsForUser(userId: String)

    @Query("DELETE FROM registrations WHERE userId = :userId AND id NOT IN (:ids)")
    suspend fun deleteRegistrationsForUserNotIn(userId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileUserRegistrations(userId: String, registrations: List<RegistrationEntity>) {
        if (registrations.isEmpty()) {
            clearRegistrationsForUser(userId)
        } else {
            deleteRegistrationsForUserNotIn(userId, registrations.map { it.id })
            insertRegistrations(registrations)
        }
    }

    @Query("SELECT COUNT(*) FROM registrations WHERE tournamentId = :tournamentId")
    suspend fun getRegistrationCount(tournamentId: String): Int

    // --- Teams & Members ---
    @Query("SELECT * FROM teams ORDER BY createdAt DESC")
    fun getAllTeams(): Flow<List<TeamEntity>>

    @Query("SELECT * FROM teams ORDER BY createdAt DESC")
    suspend fun getAllTeamsOnce(): List<TeamEntity>

    @Query("SELECT * FROM teams WHERE leaderUserId = :leaderUserId ORDER BY createdAt DESC")
    suspend fun getTeamsByLeaderOnce(leaderUserId: String): List<TeamEntity>

    @Query("SELECT * FROM teams WHERE id = :teamId LIMIT 1")
    fun getTeamById(teamId: String): Flow<TeamEntity?>

    @Query("SELECT * FROM teams WHERE id = :teamId LIMIT 1")
    suspend fun getTeamByIdOnce(teamId: String): TeamEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeam(team: TeamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeams(teams: List<TeamEntity>)

    @Query("DELETE FROM teams WHERE id = :teamId")
    suspend fun deleteTeamById(teamId: String)

    @Query("DELETE FROM teams")
    suspend fun clearAllTeams()

    @Query("DELETE FROM teams WHERE id NOT IN (:ids)")
    suspend fun deleteTeamsNotIn(ids: List<String>)

    @Query("DELETE FROM teams WHERE leaderUserId = :leaderUserId")
    suspend fun deleteTeamsByLeader(leaderUserId: String)

    @Query("DELETE FROM team_members WHERE teamId = :teamId")
    suspend fun deleteTeamMembersByTeamId(teamId: String)

    @Query("DELETE FROM team_members WHERE teamId = :teamId AND id NOT IN (:ids)")
    suspend fun deleteTeamMembersNotIn(teamId: String, ids: List<String>)

    @Query("DELETE FROM team_members WHERE teamId NOT IN (SELECT id FROM teams)")
    suspend fun deleteOrphanedTeamMembers()

    @Query("UPDATE team_members SET teamId = :newTeamId WHERE teamId = :oldTeamId")
    suspend fun migrateTeamMembersTeamId(oldTeamId: String, newTeamId: String)

    @Query("UPDATE chat_messages SET channelId = :newChannelId WHERE channelType = 'TEAM' AND channelId = :oldChannelId")
    suspend fun migrateTeamChatChannelId(oldChannelId: String, newChannelId: String)

    @androidx.room.Transaction
    suspend fun reconcileLeaderTeamId(leaderUserId: String, authoritativeTeam: TeamEntity) {
        val existingLeaderTeams = getTeamsByLeaderOnce(leaderUserId)
        for (oldTeam in existingLeaderTeams) {
            if (oldTeam.id != authoritativeTeam.id) {
                migrateTeamMembersTeamId(oldTeam.id, authoritativeTeam.id)
                migrateTeamChatChannelId(oldTeam.id, authoritativeTeam.id)
                deleteTeamById(oldTeam.id)
            }
        }
        insertTeam(authoritativeTeam)
    }

    @androidx.room.Transaction
    suspend fun deleteTeamsAndMembersByLeader(leaderUserId: String) {
        val existingLeaderTeams = getTeamsByLeaderOnce(leaderUserId)
        for (oldTeam in existingLeaderTeams) {
            deleteTeamMembersByTeamId(oldTeam.id)
            deleteTeamById(oldTeam.id)
        }
    }

    @androidx.room.Transaction
    suspend fun reconcileAllTeams(teams: List<TeamEntity>) {
        if (teams.isEmpty()) {
            clearAllTeams()
            deleteOrphanedTeamMembers()
        } else {
            deleteTeamsNotIn(teams.map { it.id })
            insertTeams(teams)
            deleteOrphanedTeamMembers()
        }
    }

    @androidx.room.Transaction
    suspend fun reconcileTeamMembers(teamId: String, members: List<TeamMemberEntity>) {
        if (members.isEmpty()) {
            deleteTeamMembersByTeamId(teamId)
        } else {
            deleteTeamMembersNotIn(teamId, members.map { it.id })
            insertTeamMembers(members)
        }
    }

    @Query("SELECT * FROM team_members")
    fun getAllTeamMembers(): Flow<List<TeamMemberEntity>>

    @Query("SELECT * FROM team_members")
    suspend fun getAllTeamMembersOnce(): List<TeamMemberEntity>

    @Query("SELECT * FROM team_members WHERE teamId = :teamId")
    fun getTeamMembers(teamId: String): Flow<List<TeamMemberEntity>>

    @Query("SELECT * FROM team_members WHERE teamId = :teamId")
    suspend fun getTeamMembersOnce(teamId: String): List<TeamMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamMember(member: TeamMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamMembers(members: List<TeamMemberEntity>)

    @Query("DELETE FROM team_members WHERE id = :memberId")
    suspend fun removeTeamMember(memberId: String)

    // --- Chat Messages (ZEGOCLOUD / Realtime backed) ---
    @Query("SELECT * FROM chat_messages WHERE channelType = :type AND channelId = :channelId ORDER BY timestamp ASC")
    fun getMessages(type: String, channelId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelType = :type ORDER BY timestamp ASC")
    fun getMessagesByType(type: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId LIMIT 1")
    suspend fun getChatMessageByIdOnce(messageId: String): ChatMessageEntity?

    @Query("SELECT * FROM chat_messages WHERE isDeleted = 1")
    suspend fun getDeletedChatMessagesOnce(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessages(messages: List<ChatMessageEntity>)

    @Query("UPDATE chat_messages SET isDeleted = 1, message = :placeholder, imageUrl = NULL, thumbnailUrl = NULL, deletedAt = :deletedAt, deletedBy = :deletedBy WHERE id = :messageId")
    suspend fun markChatMessageDeleted(
        messageId: String,
        deletedAt: Long = System.currentTimeMillis(),
        deletedBy: String? = null,
        placeholder: String = "This message was deleted by the user."
    )

    @Query("DELETE FROM chat_messages WHERE id = :messageId")
    suspend fun deleteChatMessageById(messageId: String)

    // --- Support Tickets ---
    @Query("SELECT * FROM support_tickets WHERE id = :ticketId LIMIT 1")
    suspend fun getTicketByIdOnce(ticketId: String): SupportTicketEntity?

    @Query("SELECT * FROM support_tickets WHERE userId = :userId ORDER BY updatedAt DESC")
    fun getUserTickets(userId: String): Flow<List<SupportTicketEntity>>

    @Query("SELECT * FROM support_tickets ORDER BY updatedAt DESC")
    fun getAllTickets(): Flow<List<SupportTicketEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTicket(ticket: SupportTicketEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTickets(tickets: List<SupportTicketEntity>)

    @Query("DELETE FROM support_tickets")
    suspend fun clearAllTickets()

    @Query("DELETE FROM support_tickets WHERE id NOT IN (:ids)")
    suspend fun deleteTicketsNotIn(ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileAllTickets(tickets: List<SupportTicketEntity>) {
        if (tickets.isEmpty()) {
            clearAllTickets()
        } else {
            deleteTicketsNotIn(tickets.map { it.id })
            insertTickets(tickets)
        }
    }

    @Query("DELETE FROM support_tickets WHERE userId = :userId")
    suspend fun clearUserTickets(userId: String)

    @Query("DELETE FROM support_tickets WHERE userId = :userId AND id NOT IN (:ids)")
    suspend fun deleteUserTicketsNotIn(userId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileUserTickets(userId: String, tickets: List<SupportTicketEntity>) {
        if (tickets.isEmpty()) {
            clearUserTickets(userId)
        } else {
            deleteUserTicketsNotIn(userId, tickets.map { it.id })
            insertTickets(tickets)
        }
    }

    @Query("UPDATE support_tickets SET status = :status, updatedAt = :updatedAt WHERE id = :ticketId")
    suspend fun updateTicketStatus(ticketId: String, status: String, updatedAt: Long = System.currentTimeMillis())

    // --- Tournament Results & Per-Kill Rewards (Section 3) ---
    @Query("SELECT * FROM tournament_results WHERE tournamentId = :tournamentId ORDER BY rank ASC")
    fun getResultsForTournament(tournamentId: String): Flow<List<TournamentResultEntity>>

    @Query("SELECT * FROM tournament_results ORDER BY rank ASC")
    fun getAllResults(): Flow<List<TournamentResultEntity>>

    @Query("SELECT * FROM tournament_results ORDER BY rank ASC")
    suspend fun getAllResultsOnce(): List<TournamentResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResults(results: List<TournamentResultEntity>)

    @Query("DELETE FROM tournament_results WHERE verificationStatus != 'DRAFT'")
    suspend fun clearNonDraftResults()

    @Query("DELETE FROM tournament_results WHERE verificationStatus != 'DRAFT' AND id NOT IN (:ids)")
    suspend fun deleteNonDraftResultsNotIn(ids: List<String>)

    @Query("DELETE FROM tournament_results WHERE tournamentId NOT IN (SELECT id FROM tournaments)")
    suspend fun deleteOrphanedTournamentResults()

    @androidx.room.Transaction
    suspend fun reconcileResults(results: List<TournamentResultEntity>) {
        deleteOrphanedTournamentResults()
        if (results.isEmpty()) {
            clearNonDraftResults()
        } else {
            deleteNonDraftResultsNotIn(results.map { it.id })
            insertResults(results)
        }
    }

    // --- Wallet Accounts & ArenaX Coins (AC) ---
    @Query("SELECT * FROM wallet_accounts WHERE userId = :userId AND currencyCode = 'AC' LIMIT 1")
    fun getWalletAccount(userId: String): Flow<WalletAccountEntity?>

    @Query("SELECT * FROM wallet_accounts WHERE userId = :userId AND currencyCode = 'AC' LIMIT 1")
    suspend fun getWalletAccountOnce(userId: String): WalletAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWalletAccount(account: WalletAccountEntity)

    @Update
    suspend fun updateWalletAccount(account: WalletAccountEntity)

    // --- Wallet Ledger (Immutable Transactions) ---
    @Query("SELECT * FROM wallet_ledger WHERE userId = :userId ORDER BY createdAt DESC")
    fun getWalletLedger(userId: String): Flow<List<WalletLedgerEntity>>

    @Query("SELECT * FROM wallet_ledger ORDER BY createdAt DESC")
    fun getAllLedgerTransactions(): Flow<List<WalletLedgerEntity>>

    @Query("SELECT * FROM wallet_ledger WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getLedgerByIdempotency(key: String): WalletLedgerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerTransaction(tx: WalletLedgerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerTransactions(txs: List<WalletLedgerEntity>)

    @Query("DELETE FROM wallet_ledger WHERE userId = :userId")
    suspend fun clearUserLedger(userId: String)

    @Query("DELETE FROM wallet_ledger WHERE userId = :userId AND id NOT IN (:ids)")
    suspend fun deleteUserLedgerNotIn(userId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileUserLedger(userId: String, txs: List<WalletLedgerEntity>) {
        if (txs.isEmpty()) {
            clearUserLedger(userId)
        } else {
            deleteUserLedgerNotIn(userId, txs.map { it.id })
            insertLedgerTransactions(txs)
        }
    }

    // --- Wallet Deposits (Manual UPI & Payment Records) ---
    @Query("SELECT * FROM wallet_deposits WHERE userId = :userId ORDER BY createdAt DESC")
    fun getWalletDeposits(userId: String): Flow<List<WalletDepositEntity>>

    @Query("SELECT * FROM wallet_deposits ORDER BY createdAt DESC")
    fun getAllDeposits(): Flow<List<WalletDepositEntity>>

    @Query("SELECT * FROM wallet_deposits WHERE id = :id LIMIT 1")
    suspend fun getDepositById(id: String): WalletDepositEntity?

    @Query("SELECT * FROM wallet_deposits WHERE utrNumber = :utr LIMIT 1")
    suspend fun getDepositByUtr(utr: String): WalletDepositEntity?

    @Query("SELECT * FROM wallet_deposits WHERE providerOrderId = :orderId LIMIT 1")
    suspend fun getDepositByOrderId(orderId: String): WalletDepositEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeposit(deposit: WalletDepositEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeposits(deposits: List<WalletDepositEntity>)

    @Query("DELETE FROM wallet_deposits")
    suspend fun clearAllDeposits()

    @Query("DELETE FROM wallet_deposits WHERE id NOT IN (:ids)")
    suspend fun deleteDepositsNotIn(ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileAllDeposits(deposits: List<WalletDepositEntity>) {
        if (deposits.isEmpty()) {
            clearAllDeposits()
        } else {
            deleteDepositsNotIn(deposits.map { it.id })
            insertDeposits(deposits)
        }
    }

    @Query("DELETE FROM wallet_deposits WHERE userId = :userId")
    suspend fun clearUserDeposits(userId: String)

    @Query("DELETE FROM wallet_deposits WHERE userId = :userId AND id NOT IN (:ids)")
    suspend fun deleteUserDepositsNotIn(userId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileUserDeposits(userId: String, deposits: List<WalletDepositEntity>) {
        if (deposits.isEmpty()) {
            clearUserDeposits(userId)
        } else {
            deleteUserDepositsNotIn(userId, deposits.map { it.id })
            insertDeposits(deposits)
        }
    }

    @Update
    suspend fun updateDeposit(deposit: WalletDepositEntity)

    // --- Wallet Withdrawals ---
    @Query("SELECT * FROM wallet_withdrawals WHERE userId = :userId ORDER BY createdAt DESC")
    fun getUserWithdrawals(userId: String): Flow<List<WalletWithdrawalEntity>>

    @Query("SELECT * FROM wallet_withdrawals ORDER BY createdAt DESC")
    fun getAllWithdrawals(): Flow<List<WalletWithdrawalEntity>>

    @Query("SELECT * FROM wallet_withdrawals WHERE id = :id LIMIT 1")
    suspend fun getWithdrawalById(id: String): WalletWithdrawalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWithdrawal(withdrawal: WalletWithdrawalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWithdrawals(withdrawals: List<WalletWithdrawalEntity>)

    @Query("DELETE FROM wallet_withdrawals")
    suspend fun clearAllWithdrawals()

    @Query("DELETE FROM wallet_withdrawals WHERE id NOT IN (:ids)")
    suspend fun deleteWithdrawalsNotIn(ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileAllWithdrawals(withdrawals: List<WalletWithdrawalEntity>) {
        if (withdrawals.isEmpty()) {
            clearAllWithdrawals()
        } else {
            deleteWithdrawalsNotIn(withdrawals.map { it.id })
            insertWithdrawals(withdrawals)
        }
    }

    @Query("DELETE FROM wallet_withdrawals WHERE userId = :userId")
    suspend fun clearUserWithdrawals(userId: String)

    @Query("DELETE FROM wallet_withdrawals WHERE userId = :userId AND id NOT IN (:ids)")
    suspend fun deleteUserWithdrawalsNotIn(userId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileUserWithdrawals(userId: String, withdrawals: List<WalletWithdrawalEntity>) {
        if (withdrawals.isEmpty()) {
            clearUserWithdrawals(userId)
        } else {
            deleteUserWithdrawalsNotIn(userId, withdrawals.map { it.id })
            insertWithdrawals(withdrawals)
        }
    }

    @Update
    suspend fun updateWithdrawal(withdrawal: WalletWithdrawalEntity)

    // --- Wallet Settings ---
    @Query("SELECT * FROM wallet_settings WHERE id = 'default' LIMIT 1")
    fun getWalletSettings(): Flow<WalletSettingsEntity?>

    @Query("SELECT * FROM wallet_settings WHERE id = 'default' LIMIT 1")
    suspend fun getWalletSettingsOnce(): WalletSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWalletSettings(settings: WalletSettingsEntity)

    @Update
    suspend fun updateWalletSettings(settings: WalletSettingsEntity)

    // --- Refund Requests ---
    @Query("SELECT * FROM refund_requests WHERE id = :id LIMIT 1")
    suspend fun getRefundRequestById(id: String): RefundRequestEntity?

    @Query("SELECT * FROM refund_requests WHERE userId = :userId ORDER BY createdAt DESC")
    fun getUserRefundRequests(userId: String): Flow<List<RefundRequestEntity>>

    @Query("SELECT * FROM refund_requests ORDER BY createdAt DESC")
    fun getAllRefundRequests(): Flow<List<RefundRequestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRefundRequest(request: RefundRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRefundRequests(requests: List<RefundRequestEntity>)

    @Query("DELETE FROM refund_requests")
    suspend fun clearAllRefundRequests()

    @Query("DELETE FROM refund_requests WHERE id NOT IN (:ids)")
    suspend fun deleteRefundRequestsNotIn(ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileAllRefundRequests(requests: List<RefundRequestEntity>) {
        if (requests.isEmpty()) {
            clearAllRefundRequests()
        } else {
            deleteRefundRequestsNotIn(requests.map { it.id })
            insertRefundRequests(requests)
        }
    }

    @Query("DELETE FROM refund_requests WHERE userId = :userId")
    suspend fun clearUserRefundRequests(userId: String)

    @Query("DELETE FROM refund_requests WHERE userId = :userId AND id NOT IN (:ids)")
    suspend fun deleteUserRefundRequestsNotIn(userId: String, ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileUserRefundRequests(userId: String, requests: List<RefundRequestEntity>) {
        if (requests.isEmpty()) {
            clearUserRefundRequests(userId)
        } else {
            deleteUserRefundRequestsNotIn(userId, requests.map { it.id })
            insertRefundRequests(requests)
        }
    }

    @Update
    suspend fun updateRefundRequest(request: RefundRequestEntity)

    @Query("DELETE FROM wallet_accounts WHERE userId != :userId")
    suspend fun deleteWalletAccountsNotOwnedBy(userId: String)

    @Query("DELETE FROM wallet_ledger WHERE userId != :userId")
    suspend fun deleteLedgerNotOwnedBy(userId: String)

    @Query("DELETE FROM wallet_deposits WHERE userId != :userId")
    suspend fun deleteDepositsNotOwnedBy(userId: String)

    @Query("DELETE FROM wallet_withdrawals WHERE userId != :userId")
    suspend fun deleteWithdrawalsNotOwnedBy(userId: String)

    @Query("DELETE FROM refund_requests WHERE userId != :userId")
    suspend fun deleteRefundRequestsNotOwnedBy(userId: String)

    @Query("DELETE FROM support_tickets WHERE userId != :userId")
    suspend fun deleteTicketsNotOwnedBy(userId: String)

    @Query("DELETE FROM chat_messages WHERE channelType = 'SUPPORT' AND channelId NOT IN (SELECT id FROM support_tickets WHERE userId = :userId)")
    suspend fun deleteSupportMessagesNotOwnedBy(userId: String)

    @Query("DELETE FROM chat_messages WHERE channelType = 'DIRECT' AND senderId != :userId AND LOWER(channelId) NOT LIKE '%' || LOWER(:userId) || '%'")
    suspend fun deleteDirectMessagesNotOwnedBy(userId: String)

    @Query("DELETE FROM user_notifications WHERE userId != :userId")
    suspend fun deleteNotificationsNotOwnedBy(userId: String)

    @androidx.room.Transaction
    suspend fun purgeNonOwnedUserRecords(userId: String) {
        deleteWalletAccountsNotOwnedBy(userId)
        deleteLedgerNotOwnedBy(userId)
        deleteDepositsNotOwnedBy(userId)
        deleteWithdrawalsNotOwnedBy(userId)
        deleteRefundRequestsNotOwnedBy(userId)
        deleteTicketsNotOwnedBy(userId)
        deleteSupportMessagesNotOwnedBy(userId)
        deleteDirectMessagesNotOwnedBy(userId)
        deleteNotificationsNotOwnedBy(userId)
    }

    // --- User Notifications ---
    @Query("SELECT * FROM user_notifications WHERE userId = :userId ORDER BY createdAt DESC")
    fun getUserNotifications(userId: String): Flow<List<UserNotificationEntity>>

    @Query("SELECT * FROM user_notifications WHERE userId = :userId ORDER BY createdAt DESC")
    suspend fun getUserNotificationsOnce(userId: String): List<UserNotificationEntity>

    @Query("SELECT COUNT(*) FROM user_notifications WHERE userId = :userId AND isRead = 0")
    fun getUnreadNotificationCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotifications(notifications: List<UserNotificationEntity>)

    @Query("UPDATE user_notifications SET isRead = 1, readAt = :readAt WHERE id = :id")
    suspend fun markNotificationAsRead(id: String, readAt: Long = System.currentTimeMillis())

    @Query("UPDATE user_notifications SET isRead = 1, readAt = :readAt WHERE userId = :userId AND isRead = 0")
    suspend fun markAllNotificationsAsRead(userId: String, readAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM user_notifications WHERE userId = :userId")
    suspend fun clearUserNotifications(userId: String)

    @Query("DELETE FROM user_notifications WHERE id = :id")
    suspend fun deleteNotificationById(id: String)

    @Query("DELETE FROM user_notifications")
    suspend fun clearAllNotifications()


    // --- Home Banners ---
    @Query("SELECT * FROM home_banners WHERE isActive = 1 ORDER BY displayOrder ASC")
    fun getActiveHomeBanners(): Flow<List<HomeBannerEntity>>

    @Query("SELECT * FROM home_banners ORDER BY displayOrder ASC")
    fun getAllHomeBanners(): Flow<List<HomeBannerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHomeBanner(banner: HomeBannerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHomeBanners(banners: List<HomeBannerEntity>)

    @Update
    suspend fun updateHomeBanner(banner: HomeBannerEntity)

    @Query("DELETE FROM home_banners WHERE id = :id")
    suspend fun deleteHomeBanner(id: String)

    @Query("DELETE FROM home_banners")
    suspend fun clearAllHomeBanners()

    @Query("DELETE FROM home_banners WHERE id NOT IN (:ids)")
    suspend fun deleteHomeBannersNotIn(ids: List<String>)

    @androidx.room.Transaction
    suspend fun reconcileHomeBanners(banners: List<HomeBannerEntity>) {
        if (banners.isEmpty()) {
            clearAllHomeBanners()
        } else {
            deleteHomeBannersNotIn(banners.map { it.id })
            insertHomeBanners(banners)
        }
    }
}

