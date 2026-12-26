package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val peerId: String,
    val peerName: String,
    val peerIp: String,
    val text: String,
    val timestamp: Long,
    val isOutgoing: Boolean,
    val isDelivered: Boolean = true,
    val isRead: Boolean = true
)

@Entity(tableName = "known_peers")
data class KnownPeerEntity(
    @PrimaryKey val deviceId: String,
    val name: String,
    val ipAddress: String,
    val tcpPort: Int = SnopxPorts.TCP_CONTROL,
    val isManual: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis()
)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE peerId = :peerId ORDER BY timestamp ASC")
    fun observeMessagesForPeer(peerId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM messages ORDER BY timestamp DESC")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("UPDATE messages SET isDelivered = 1 WHERE id = :messageId")
    suspend fun markDelivered(messageId: String)

    @Query("UPDATE messages SET isRead = 1 WHERE peerId = :peerId")
    suspend fun markPeerRead(peerId: String)

    @Query("DELETE FROM messages WHERE peerId = :peerId")
    suspend fun deleteMessagesForPeer(peerId: String)

    @Query("DELETE FROM messages")
    suspend fun clearAllMessages()
}

@Dao
interface PeerDao {
    @Query("SELECT * FROM known_peers ORDER BY lastSeenMs DESC")
    fun observeKnownPeers(): Flow<List<KnownPeerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPeer(peer: KnownPeerEntity)

    @Query("DELETE FROM known_peers WHERE deviceId = :deviceId")
    suspend fun deletePeer(deviceId: String)
}

@Database(
    entities = [ChatMessageEntity::class, KnownPeerEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SnopxDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun peerDao(): PeerDao

    companion object {
        @Volatile
        private var INSTANCE: SnopxDatabase? = null

        fun getInstance(context: Context): SnopxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SnopxDatabase::class.java,
                    "snopx_local.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
