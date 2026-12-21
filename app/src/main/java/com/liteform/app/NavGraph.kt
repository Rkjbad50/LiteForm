package com.liteform.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.feature.home.HomeScreen
import com.liteform.app.feature.imagecompress.ImageCompressScreen
import com.liteform.app.feature.imageconvert.ImageConvertScreen
import com.liteform.app.feature.imagetopdf.ImagesToPdfScreen
import com.liteform.app.feature.pdfcompress.PdfCompressScreen
import com.liteform.app.feature.pdfunlock.PdfUnlockScreen
import com.liteform.app.feature.pdfnup.PdfNUpScreen
import com.liteform.app.feature.texttools.TextToolsScreen
import com.liteform.app.feature.presets.PresetsScreen

object AppRoutes {
    const val HOME = "home"
    const val IMAGE_COMPRESS = "image_compress"
    const val IMAGE_CONVERT = "image_convert"
    const val IMAGE_TO_PDF = "image_to_pdf"
    const val PDF_COMPRESS = "pdf_compress"
    const val PDF_UNLOCK = "pdf_unlock"
    const val PDF_NUP = "pdf_nup"
    const val TEXT_TOOLS = "text_tools"
    const val PRESETS = "presets"
}

@Composable
fun LiteFormNavGraph(
    navController: NavHostController = rememberNavController()
) {
    val navigateBack: () -> Unit = {
        navController.popBackStack()
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME
    ) {
        composable(AppRoutes.HOME) {
            HomeScreen(
                onToolClick = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(AppRoutes.IMAGE_COMPRESS) {
            ImageCompressScreen(onBack = navigateBack)
        }
        composable(AppRoutes.IMAGE_CONVERT) {
            ImageConvertScreen(onBack = navigateBack)
        }
        composable(AppRoutes.IMAGE_TO_PDF) {
            ImagesToPdfScreen(onBack = navigateBack)
        }
        composable(AppRoutes.PDF_COMPRESS) {
            PdfCompressScreen(onBack = navigateBack)
        }
        composable(AppRoutes.PDF_UNLOCK) {
            PdfUnlockScreen(onBack = navigateBack)
        }
        composable(AppRoutes.PDF_NUP) {
            PdfNUpScreen(onBack = navigateBack)
        }
        composable(AppRoutes.TEXT_TOOLS) {
            TextToolsScreen(onBack = navigateBack)
        }
        composable(AppRoutes.PRESETS) {
            PresetsScreen(onBack = navigateBack)
        }
    }
}

@Composable
fun PlaceholderScreen(
    toolName: String,
    onBack: () -> Unit
) {
    ToolScaffold(
        title = toolName,
        subtitle = "Coming soon",
        onBack = onBack
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Construction,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = toolName,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "This tool is scheduled for the next update.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 24.dp)
            )
            Button(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = "Back to Home")
            }
        }
    }
}
