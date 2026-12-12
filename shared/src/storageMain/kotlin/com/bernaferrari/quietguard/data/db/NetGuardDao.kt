package com.bernaferrari.quietguard.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import com.bernaferrari.quietguard.Packet
import com.bernaferrari.quietguard.Usage
import kotlinx.coroutines.flow.Flow

@Dao
interface NetGuardDao {
    @Insert suspend fun insertLog(entity: LogEntity): Long

    // Match the original admission, even for a slow handshake. Concurrent connections
    // to the same server must keep their own rows, as must unrelated denied attempts.
    @Query(
        """
        DELETE FROM log WHERE ID = (
            SELECT ID FROM log
            WHERE time = :at AND allowed = 1 AND protocol = 6 AND flags LIKE 'S%'
              AND version = :version AND uid = :uid
              AND saddr = :saddr AND sport = :sport
              AND daddr = :daddr AND dport = :dport
            ORDER BY ID DESC LIMIT 1
        )
        """
    )
    suspend fun deleteAdmittedSyn(
        at: Long,
        version: Int?,
        uid: Int?,
        saddr: String?,
        sport: Int?,
        daddr: String?,
        dport: Int?,
    ): Int

    @Transaction
    suspend fun insertLogEntry(entity: LogEntity, replacesSynAt: Long?) {
        if (replacesSynAt != null && entity.protocol == 6 && entity.allowed == 0) {
            deleteAdmittedSyn(
                at = replacesSynAt,
                version = entity.version,
                uid = entity.uid,
                saddr = entity.saddr,
                sport = entity.sport,
                daddr = entity.daddr,
                dport = entity.dport,
            )
        }
        insertLog(entity)
    }

    @Query("SELECT COUNT(*) FROM log WHERE allowed = 0 AND time BETWEEN :start AND :now")
    suspend fun countBlocked(start: Long, now: Long): Long

    @Query("DELETE FROM log WHERE :uid < 0 OR uid = :uid") suspend fun deleteLogs(uid: Int)

    @Query("DELETE FROM log WHERE time < :time") suspend fun deleteLogsBefore(time: Long): Int

    @Query(
        """
        SELECT ID, time, version, protocol, flags, saddr, sport, daddr, dport, dname, uid, data, allowed, connection, interactive
        FROM log
        WHERE ((:udp = 1 AND protocol = 17)
            OR (:tcp = 1 AND protocol = 6)
            OR (:other = 1 AND (protocol IS NULL OR (protocol <> 6 AND protocol <> 17))))
          AND ((:allowed = 1 AND allowed = 1) OR (:blocked = 1 AND allowed = 0))
        ORDER BY time DESC
        LIMIT :limit
        """
    )
    suspend fun getLogs(
        udp: Int,
        tcp: Int,
        other: Int,
        allowed: Int,
        blocked: Int,
        limit: Int,
    ): List<LogEntity>

    @Query(
        """
        SELECT ID, time, version, protocol, flags, saddr, sport, daddr, dport, dname, uid, data, allowed, connection, interactive
        FROM log
        WHERE ((:udp = 1 AND protocol = 17)
            OR (:tcp = 1 AND protocol = 6)
            OR (:other = 1 AND (protocol IS NULL OR (protocol <> 6 AND protocol <> 17))))
          AND ((:allowed = 1 AND allowed = 1) OR (:blocked = 1 AND allowed = 0))
        ORDER BY time DESC
        LIMIT :limit
        """
    )
    fun observeLogs(
        udp: Int,
        tcp: Int,
        other: Int,
        allowed: Int,
        blocked: Int,
        limit: Int,
    ): Flow<List<LogEntity>>

    @Query(
        """
        SELECT ID, time, version, protocol, flags, saddr, sport, daddr, dport, dname, uid, data, allowed, connection, interactive
        FROM log
        WHERE daddr LIKE '%' || :find || '%'
           OR dname LIKE '%' || :find || '%'
           OR CAST(dport AS TEXT) = :find
           OR CAST(uid AS TEXT) = :find
        ORDER BY time DESC
        """
    )
    suspend fun searchLogs(find: String): List<LogEntity>

    @Query(
        """
        SELECT * FROM access
        WHERE uid = :uid AND version = :version AND protocol = :protocol AND daddr = :daddr AND dport = :dport
        LIMIT 1
        """
    )
    suspend fun getAccessByKey(
        uid: Int,
        version: Int,
        protocol: Int,
        daddr: String,
        dport: Int,
    ): AccessEntity?

    @Update suspend fun updateAccessEntity(entity: AccessEntity): Int

    @Insert suspend fun insertAccess(entity: AccessEntity): Long

    @Transaction
    suspend fun upsertAccess(
        packet: Packet,
        dname: String?,
        block: Int,
    ): Boolean {
        val keyDaddr = dname ?: packet.daddr ?: return false
        val existing =
            getAccessByKey(
                uid = packet.uid,
                version = packet.version,
                protocol = packet.protocol,
                daddr = keyDaddr,
                dport = packet.dport,
            )
        val allowed = if (packet.allowed) 1 else 0
        if (existing != null) {
            updateAccessEntity(
                existing.copy(
                    time = packet.time,
                    allowed = allowed,
                    block = if (block >= 0) block else existing.block,
                )
            )
            return false
        }
        insertAccess(
            AccessEntity(
                uid = packet.uid,
                version = packet.version,
                protocol = packet.protocol,
                daddr = keyDaddr,
                dport = packet.dport,
                time = packet.time,
                allowed = allowed,
                block = block,
                sent = null,
                received = null,
                connections = null,
            )
        )
        return true
    }

    @Transaction
    suspend fun updateUsageEntry(usage: Usage, dname: String?) {
        val keyDaddr = dname ?: usage.DAddr ?: return
        val existing =
            getAccessByKey(
                uid = usage.Uid,
                version = usage.Version,
                protocol = usage.Protocol,
                daddr = keyDaddr,
                dport = usage.DPort,
            ) ?: return
        updateAccessEntity(
            existing.copy(
                sent = (existing.sent ?: 0L) + usage.Sent,
                received = (existing.received ?: 0L) + usage.Received,
                connections = (existing.connections ?: 0) + 1,
            )
        )
    }

    @Query("UPDATE access SET block = :block, allowed = -1 WHERE ID = :id")
    suspend fun setAccessBlock(id: Long, block: Int): Int

    @Query("DELETE FROM access WHERE block < 0 AND time < :cutoff")
    suspend fun pruneAccessHistory(cutoff: Long): Int

    @Query("DELETE FROM access") suspend fun deleteAllAccess()

    @Query("DELETE FROM access WHERE uid = :uid AND block < 0")
    suspend fun deleteAccessRules(uid: Int)

    @Query("DELETE FROM access WHERE uid = :uid") suspend fun deleteAccessForUid(uid: Int)

    @Query(
        "UPDATE access SET sent = NULL, received = NULL, connections = NULL WHERE :uid < 0 OR uid = :uid"
    )
    suspend fun resetUsage(uid: Int)

    @Query("SELECT * FROM access WHERE uid = :uid ORDER BY time DESC, ID DESC LIMIT :limit")
    suspend fun getAccessForUid(uid: Int, limit: Int): List<AccessEntity>

    @Query("SELECT * FROM access WHERE uid = :uid ORDER BY time DESC, ID DESC LIMIT :limit")
    fun observeAccessForUid(uid: Int, limit: Int): Flow<List<AccessEntity>>

    @Query("SELECT * FROM access WHERE block >= 0 ORDER BY uid")
    suspend fun getBlockedAccess(): List<AccessEntity>

    @Query(
        """
        SELECT MAX(time) AS time, daddr, allowed
        FROM access
        WHERE uid = :uid AND block < 0 AND time >= :since
        GROUP BY daddr, allowed
        ORDER BY time DESC
        LIMIT :limit
        """
    )
    suspend fun getAccessUnset(uid: Int, limit: Int, since: Long): List<AccessUnsetRow>

    @Query("SELECT uid, COUNT(*) AS count FROM access WHERE block >= 0 GROUP BY uid")
    suspend fun getHostCounts(): List<HostCount>

    @Query(
        """
        SELECT * FROM dns
        WHERE qname = :qname AND aname = :aname AND resource = :resource
        LIMIT 1
        """
    )
    suspend fun getDnsRecord(qname: String, aname: String, resource: String): DnsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDns(entity: DnsEntity): Long

    @Update suspend fun updateDns(entity: DnsEntity): Int

    @Transaction
    suspend fun upsertDns(entity: DnsEntity): Boolean {
        val existing = getDnsRecord(entity.qname, entity.aname, entity.resource)
        return if (existing == null) {
            insertDns(entity) >= 0
        } else {
            updateDns(entity.copy(id = existing.id)) == 1
        }
    }

    @Query("DELETE FROM dns WHERE time + ttl <= :now") suspend fun cleanupDns(now: Long): Int

    @Query("DELETE FROM dns") suspend fun deleteAllDns()

    @Query(
        """
        WITH fresh AS (
            SELECT qname, CASE WHEN :uid >= 0 AND uid = :uid THEN 1 ELSE 0 END AS same_app
            FROM dns
            WHERE resource = :resource AND time <= :at AND time + ttl > :at
        )
        SELECT CASE WHEN COUNT(DISTINCT qname) = 1 THEN MIN(qname) END
        FROM fresh
        WHERE same_app = (SELECT MAX(same_app) FROM fresh)
        """
    )
    suspend fun getQName(uid: Int, resource: String, at: Long): String?

    @Query(
        """
        SELECT DISTINCT d2.qname AS qname
        FROM dns d1
        JOIN dns d2 ON d2.resource = d1.resource AND d2.ID <> d1.ID
        WHERE d1.qname = :qname
        ORDER BY d2.qname
        """
    )
    suspend fun getAlternateQNames(qname: String): List<String>

    @Query("SELECT ID, time, qname, aname, resource, ttl, uid FROM dns ORDER BY resource, qname")
    suspend fun getAllDns(): List<DnsEntity>

    @Query("SELECT ID, time, qname, aname, resource, ttl, uid FROM dns ORDER BY resource, qname")
    fun observeAllDns(): Flow<List<DnsEntity>>

    @Query(
        """
        SELECT a.uid, a.version, a.protocol, a.daddr, d.aname, d.resource, a.dport, a.block, d.time, d.ttl
        FROM access AS a
        LEFT JOIN dns AS d ON d.qname = a.daddr AND d.time + d.ttl > :now
        WHERE a.block >= 0
        """
    )
    suspend fun getAccessDns(now: Long): List<AccessDnsRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertForward(entity: ForwardEntity): Long

    @Query("DELETE FROM forward") suspend fun deleteAllForwards()

    @Query("DELETE FROM forward WHERE protocol = :protocol AND dport = :dport")
    suspend fun deleteForward(protocol: Int, dport: Int)

    @Query("SELECT ID, protocol, dport, raddr, rport, ruid FROM forward ORDER BY dport")
    suspend fun getAllForwards(): List<ForwardEntity>

    @Query("SELECT ID, protocol, dport, raddr, rport, ruid FROM forward ORDER BY dport")
    fun observeAllForwards(): Flow<List<ForwardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertApp(entity: AppEntity): Long

    @Query("SELECT * FROM app WHERE package = :packageName LIMIT 1")
    suspend fun getApp(packageName: String): AppEntity?

    @Query("DELETE FROM app") suspend fun deleteAllApps()
}

data class HostCount(val uid: Int, val count: Long)
