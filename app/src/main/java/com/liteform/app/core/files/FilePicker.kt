package com.liteform.app.core.files

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

@Composable
fun rememberSingleImagePicker(
    onPicked: (Uri?) -> Unit
): ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?> {
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onPicked
    )
}

@Composable
fun rememberMultipleImagePicker(
    onPicked: (List<Uri>) -> Unit
): ManagedActivityResultLauncher<PickVisualMediaRequest, List<Uri>> {
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
        onResult = onPicked
    )
}

@Composable
fun rememberSinglePdfPicker(
    onPicked: (Uri?) -> Unit
): ManagedActivityResultLauncher<Array<String>, Uri?> {
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onPicked
    )
}

@Composable
fun rememberMultiplePdfPicker(
    onPicked: (List<Uri>) -> Unit
): ManagedActivityResultLauncher<Array<String>, List<Uri>> {
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = onPicked
    )
}

fun imagePickerRequest(): PickVisualMediaRequest {
    return PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
}

val pdfMimeTypes: Array<String> = arrayOf("application/pdf")
