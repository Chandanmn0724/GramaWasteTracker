package com.chandanmn.gramawastetracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.storage.FirebaseStorage
import java.io.ByteArrayOutputStream

class FirebaseRepository {
    private val database = FirebaseDatabase.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private val tractorRef = database.reference.child("tractor").child("live")
    private val reportsRef = database.reference.child("reports")
    private val tokensRef = database.reference.child("deviceTokens")

    fun observeTractor(
        onUpdate: (TractorLocation?) -> Unit,
        onError: (String) -> Unit
    ): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onUpdate(snapshot.getValue(TractorLocation::class.java))
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        tractorRef.addValueEventListener(listener)
        return listener
    }

    fun removeTractorListener(listener: ValueEventListener) {
        tractorRef.removeEventListener(listener)
    }

    fun observeReports(
        onUpdate: (List<WasteReport>) -> Unit,
        onError: (String) -> Unit
    ): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val reports = snapshot.children.mapNotNull { child ->
                    child.getValue(WasteReport::class.java)
                }.sortedByDescending { it.createdAt }
                onUpdate(reports)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        reportsRef.addValueEventListener(listener)
        return listener
    }

    fun removeReportsListener(listener: ValueEventListener) {
        reportsRef.removeEventListener(listener)
    }

    fun publishTractorLocation(
        location: TractorLocation,
        onResult: (Boolean, String) -> Unit
    ) {
        tractorRef.setValue(location)
            .addOnSuccessListener { onResult(true, "Live tractor location updated") }
            .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not update tractor") }
    }

    fun submitReport(
        context: Context,
        report: WasteReport,
        photoUri: Uri?,
        onResult: (Boolean, String) -> Unit
    ) {
        val reportId = reportsRef.push().key ?: "report_${System.currentTimeMillis()}"
        val now = System.currentTimeMillis()
        val baseReport = report.copy(id = reportId, createdAt = now, updatedAt = now)

        if (photoUri == null) {
            saveReport(baseReport, onResult)
            return
        }

        // Image Compression Step
        val compressedData = compressImage(context, photoUri)
        if (compressedData == null) {
            onResult(false, "Could not process image")
            return
        }

        val photoRef = storage.reference
            .child("blackspot_reports")
            .child("$reportId.jpg")

        photoRef.putBytes(compressedData)
            .continueWithTask { uploadTask ->
                if (!uploadTask.isSuccessful) {
                    throw uploadTask.exception ?: IllegalStateException("Photo upload failed")
                }
                photoRef.downloadUrl
            }
            .addOnSuccessListener { downloadUrl ->
                saveReport(baseReport.copy(photoUrl = downloadUrl.toString()), onResult)
            }
            .addOnFailureListener {
                onResult(false, it.localizedMessage ?: "Could not upload photo")
            }
    }

    private fun compressImage(context: Context, uri: Uri): ByteArray? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val originalBitmap = BitmapFactory.decodeStream(inputStream)
            val outputStream = ByteArrayOutputStream()
            
            // Compress to 70% quality to balance speed and visibility
            originalBitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
            outputStream.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    fun updateReportStatus(
        reportId: String,
        status: String,
        onResult: (Boolean, String) -> Unit
    ) {
        reportsRef.child(reportId)
            .child("status")
            .setValue(status)
            .addOnSuccessListener { onResult(true, "Report marked $status") }
            .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not update report") }
    }

    fun registerFcmToken() {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            val key = token.replace(".", "_")
                .replace("#", "_")
                .replace("\$", "_")
                .replace("[", "_")
                .replace("]", "_")
            tokensRef.child(key).setValue(
                mapOf(
                    "token" to token,
                    "updatedAt" to System.currentTimeMillis(),
                    "platform" to "android"
                )
            )
        }
    }

    private fun saveReport(
        report: WasteReport,
        onResult: (Boolean, String) -> Unit
    ) {
        reportsRef.child(report.id)
            .setValue(report)
            .addOnSuccessListener { onResult(true, "Blackspot report sent to Panchayat") }
            .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not submit report") }
    }
}
