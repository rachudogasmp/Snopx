package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SnopxRepository(
    private val messageDao: MessageDao,
    private val peerDao: PeerDao,
    val preferencesRepository: PreferencesRepository
) {
    val allMessages: Flow<List<ChatMessageEntity>> = messageDao.observeAllMessages()
    val knownPeers: Flow<List<KnownPeerEntity>> = peerDao.observeKnownPeers()
    val preferences: Flow<AppPreferences> = preferencesRepository.preferencesFlow

    fun observeMessages(peerId: String): Flow<List<ChatMessageEntity>> =
        messageDao.observeMessagesForPeer(peerId)

    fun observeConversations(onlinePeers: Map<String, PeerDevice>): Flow<List<ConversationSummary>> {
        return allMessages.map { messages ->
            messages.groupBy { it.peerId }.map { (peerId, list) ->
                val latest = list.maxByOrNull { it.timestamp } ?: list.first()
                val online = onlinePeers[peerId]
                val unread = list.count { !it.isOutgoing && !it.isRead }
                ConversationSummary(
                    peerId = peerId,
                    peerName = online?.name ?: latest.peerName,
                    lastMessage = latest.text,
                    lastTimestamp = latest.timestamp,
                    peerIp = online?.ipAddress ?: latest.peerIp,
                    unreadCount = unread,
                    isOnline = online != null
                )
            }.sortedByDescending { it.lastTimestamp }
        }
    }

    suspend fun saveMessage(message: ChatMessageEntity) {
        messageDao.insertMessage(message)
    }

    suspend fun markDelivered(messageId: String) {
        messageDao.markDelivered(messageId)
    }

    suspend fun markRead(peerId: String) {
        messageDao.markPeerRead(peerId)
    }

    suspend fun deleteChat(peerId: String) {
        messageDao.deleteMessagesForPeer(peerId)
    }

    suspend fun clearAllChats() {
        messageDao.clearAllMessages()
    }

    suspend fun upsertKnownPeer(peer: KnownPeerEntity) {
        peerDao.upsertPeer(peer)
    }

    suspend fun removeKnownPeer(deviceId: String) {
        peerDao.deletePeer(deviceId)
    }
}
