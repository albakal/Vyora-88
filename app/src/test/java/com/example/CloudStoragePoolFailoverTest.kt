package com.example

import com.example.data.model.CloudStoragePool
import com.example.data.remote.StorageMediaRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudStoragePoolFailoverTest {

    @Test
    fun `orderCandidatePools skips full and disabled pools and fails over in priority order`() {
        val fullCloudinary = CloudStoragePool(
            id = "p1",
            label = "Cloudinary #1",
            provider = "cloudinary",
            cloudName = "demo1",
            uploadPreset = "preset1",
            usedBytes = 24_995_000_000L,
            capacityBytes = 25_000_000_000L,
            status = "active",
            priority = 1
        )
        val pausedSupabase = CloudStoragePool(
            id = "p_paused",
            label = "Supabase Paused",
            provider = "supabase",
            endpointUrl = "https://paused.supabase.co",
            anonKey = "anon_key_1",
            bucketName = "vyora-media",
            usedBytes = 0L,
            capacityBytes = 1_000_000_000L,
            status = "disabled",
            priority = 2
        )
        val activeSupabase = CloudStoragePool(
            id = "p2",
            label = "Supabase Free #1",
            provider = "supabase",
            endpointUrl = "https://free1.supabase.co",
            anonKey = "anon_key_2",
            bucketName = "vyora-media",
            usedBytes = 200_000_000L,
            capacityBytes = 1_000_000_000L,
            status = "active",
            priority = 3
        )
        val backupCloudinary = CloudStoragePool(
            id = "p3",
            label = "Cloudinary #2",
            provider = "cloudinary",
            cloudName = "demo2",
            uploadPreset = "preset2",
            usedBytes = 0L,
            capacityBytes = 25_000_000_000L,
            status = "active",
            priority = 4
        )

        val candidates = StorageMediaRepository.orderCandidatePools(
            pools = listOf(backupCloudinary, pausedSupabase, fullCloudinary, activeSupabase),
            incomingBytes = 12_000_000L,
            autoFailover = true
        )

        assertEquals(listOf("p2", "p3"), candidates.map { it.id })
    }

    @Test
    fun `orderCandidatePools limits to first active pool when autoFailover is disabled`() {
        val poolA = CloudStoragePool(
            id = "a",
            label = "Primary",
            provider = "cloudinary",
            cloudName = "cloudA",
            uploadPreset = "presetA",
            usedBytes = 100L,
            capacityBytes = 25_000_000_000L,
            status = "active",
            priority = 1
        )
        val poolB = CloudStoragePool(
            id = "b",
            label = "Secondary",
            provider = "supabase",
            endpointUrl = "https://sec.supabase.co",
            anonKey = "k",
            bucketName = "media",
            usedBytes = 0L,
            capacityBytes = 1_000_000_000L,
            status = "active",
            priority = 2
        )

        val single = StorageMediaRepository.orderCandidatePools(
            pools = listOf(poolB, poolA),
            incomingBytes = 5_000_000L,
            autoFailover = false
        )
        assertEquals(listOf("a"), single.map { it.id })
    }

    @Test
    fun `orderCandidatePools falls back to configured virtual pools when Firestore pool list is empty`() {
        val virtual = StorageMediaRepository.orderCandidatePools(
            pools = emptyList(),
            incomingBytes = 4_000_000L,
            autoFailover = true,
            preferredBackendMode = "cloudinary",
            fallbackCloudName = "cloud_free",
            fallbackUploadPreset = "unsigned_free",
            fallbackWorkerUrl = "https://worker.example.workers.dev"
        )
        assertEquals(listOf("virtual_cloudinary", "virtual_worker_s3"), virtual.map { it.id })
    }

    @Test
    fun `isQuotaOrCapacityError detects capacity HTTP codes and quota messages`() {
        assertTrue(StorageMediaRepository.isQuotaOrCapacityError(402, null))
        assertTrue(StorageMediaRepository.isQuotaOrCapacityError(413, null))
        assertTrue(StorageMediaRepository.isQuotaOrCapacityError(429, null))
        assertTrue(StorageMediaRepository.isQuotaOrCapacityError(507, null))
        assertTrue(StorageMediaRepository.isQuotaOrCapacityError(400, "Maximum storage limit exceeded"))
        assertTrue(StorageMediaRepository.isQuotaOrCapacityError(500, "QUOTA_GUARDRAIL_REACHED"))
        assertFalse(StorageMediaRepository.isQuotaOrCapacityError(404, "Not found"))
        assertFalse(StorageMediaRepository.isQuotaOrCapacityError(500, "Temporary network timeout"))
    }

    @Test
    fun `orderCandidatePools routes around primary at alertThresholdPercent and auto-returns when under threshold`() {
        val primaryAt85 = CloudStoragePool(
            id = "p1_primary",
            label = "Cloudinary Primary",
            provider = "cloudinary",
            cloudName = "demo_primary",
            uploadPreset = "preset_primary",
            usedBytes = 860_000_000L,
            capacityBytes = 1_000_000_000L,
            status = "active",
            priority = 1,
            alertThresholdPercent = 85
        )
        val vyoraBackup = CloudStoragePool(
            id = "p2_backup",
            label = "VYORA Backup Server",
            provider = "vyora_backup",
            endpointUrl = "https://vyora-worker.example.workers.dev",
            usedBytes = 100_000_000L,
            capacityBytes = 50_000_000_000L,
            status = "active",
            priority = 2,
            alertThresholdPercent = 90
        )

        assertTrue(primaryAt85.isThresholdReached(10_000_000L))
        assertFalse(vyoraBackup.isThresholdReached(10_000_000L))

        val rerouted = StorageMediaRepository.orderCandidatePools(
            pools = listOf(vyoraBackup, primaryAt85),
            incomingBytes = 10_000_000L,
            autoFailover = true
        )
        // Under-threshold backup is tried first; primary remains last resort before 100% hard cap
        assertEquals(listOf("p2_backup", "p1_primary"), rerouted.map { it.id })

        // Once primary drops cleanly below alertThresholdPercent (e.g. cleanup/expansion), uploads automatically return to P1
        val primaryHealthyAgain = primaryAt85.copy(usedBytes = 400_000_000L)
        assertFalse(primaryHealthyAgain.isThresholdReached(10_000_000L))

        val recovered = StorageMediaRepository.orderCandidatePools(
            pools = listOf(vyoraBackup, primaryHealthyAgain),
            incomingBytes = 10_000_000L,
            autoFailover = true
        )
        assertEquals(listOf("p1_primary", "p2_backup"), recovered.map { it.id })
    }
}
