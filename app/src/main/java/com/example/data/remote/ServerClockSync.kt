package com.example.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicLong

class ServerClockSync(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private val offsetMs = AtomicLong(0L)
    private val _serverOffsetFlow = MutableStateFlow(0L)
    val serverOffsetFlow: StateFlow<Long> = _serverOffsetFlow.asStateFlow()

    fun serverNowMs(): Long = System.currentTimeMillis() + offsetMs.get()

    suspend fun refreshOffset(): Long {
        val uid = auth.currentUser?.uid ?: return offsetMs.get()
        return runCatching {
            val docRef = db.collection("users").document(uid)
                .collection("private").document("clock_sync")
            val t0 = System.currentTimeMillis()
            docRef.set(mapOf("ts" to FieldValue.serverTimestamp())).await()
            val snap = docRef.get(Source.SERVER).await()
            val t1 = System.currentTimeMillis()
            val serverTs = snap.getTimestamp("ts")?.toDate()?.time ?: return@runCatching offsetMs.get()
            val midpoint = (t0 + t1) / 2L
            val computed = serverTs - midpoint
            offsetMs.set(computed)
            _serverOffsetFlow.value = computed
            computed
        }.getOrDefault(offsetMs.get())
    }
}
