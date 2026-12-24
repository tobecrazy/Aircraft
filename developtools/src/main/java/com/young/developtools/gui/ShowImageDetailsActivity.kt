package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.young.developtools.R
import com.young.developtools.data.ImageDetails
import com.young.developtools.data.ImageDetailsIntentContract
import com.young.developtools.data.ImageDetailsSource
import com.young.developtools.ui.maxContentWidth
import com.young.developtools.viewmodel.ImageDetailsEvent
import com.young.developtools.viewmodel.ShowImageDetailsUiState
import com.young.developtools.utils.DataUriUtils
import com.young.developtools.viewmodel.ShowImageDetailsViewModel
import com.young.supperbanner.SupperBannerImage
import com.young.supperbanner.SupperBannerItem
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.HeaderBackground
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.TextBright
import com.young.developtools.ui.theme.AircraftTheme

class ShowImageDetailsActivity : BaseAircraftActivity() {

    private lateinit var viewModel: ShowImageDetailsViewModel

    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        if (uri != null) viewModel.saveImage(uri)
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (ImageDetailsIntentContract.fromIntent(intent) == null) {
            finish()
            return
        }
        viewModel = ViewModelProvider(
            this,
            ShowImageDetailsViewModel.Factory(this, intent)
        )[ShowImageDetailsViewModel::class.java]
    }

    override fun initializeUI() {
        supportActionBar?.hide()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            AircraftTheme {
                val uiState by viewModel.uiState.collectAsState()
                ImageDetailsScreen(
                    uiState = uiState,
                    onBack = { finish() },
                    onDownload = { createDocumentLauncher.launch(uiState.details.downloadFileName) }
                )
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is ImageDetailsEvent.SaveCompleted -> {
                            ThemedMessage.makeText(
                                this@ShowImageDetailsActivity,
                                if (event.saved) FoundationR.string.banner_details_save_success else FoundationR.string.banner_details_save_failed,
                                ThemedMessage.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun createIntent(context: Context, item: SupperBannerItem): Intent =
            Intent(context, ShowImageDetailsActivity::class.java).apply {
                putExtra(ImageDetailsIntentContract.EXTRA_NAME, item.name)
                putExtra(
                    ImageDetailsIntentContract.EXTRA_DESCRIPTION,
                    ImageDetailsIntentContract.toIntentExtra(item.description)
                )
                when (val image = item.image) {
                    is SupperBannerImage.Local -> {
                        putExtra(ImageDetailsIntentContract.EXTRA_SOURCE_TYPE, ImageDetailsIntentContract.SOURCE_LOCAL)
                        putExtra(ImageDetailsIntentContract.EXTRA_RES_ID, image.resId)
                    }
                    is SupperBannerImage.Network -> {
                        putExtra(ImageDetailsIntentContract.EXTRA_SOURCE_TYPE, ImageDetailsIntentContract.SOURCE_NETWORK)
                        putExtra(
                            ImageDetailsIntentContract.EXTRA_URL,
                            ImageDetailsIntentContract.toIntentExtra(image.url)
                        )
                    }
                }
            }

        /**
         * Opens details for an image the app rendered itself (e.g. a QR code),
         * carried inline as a base64 `data:` URI. [name] doubles as the download
         * file name, so keep its extension.
         */
        fun createIntent(context: Context, name: String, description: String, dataUri: String): Intent =
            Intent(context, ShowImageDetailsActivity::class.java).apply {
                putExtra(ImageDetailsIntentContract.EXTRA_NAME, name)
                putExtra(
                    ImageDetailsIntentContract.EXTRA_DESCRIPTION,
                    ImageDetailsIntentContract.toIntentExtra(description)
                )
                putExtra(
                    ImageDetailsIntentContract.EXTRA_SOURCE_TYPE,
                    ImageDetailsIntentContract.SOURCE_GENERATED
                )
                putExtra(
                    ImageDetailsIntentContract.EXTRA_URL,
                    ImageDetailsIntentContract.toIntentExtra(dataUri)
                )
            }
    }
}

private val DetailsPanelStrong = Color(0xFF171D29)
private val DetailsSubText = Color(0xFFAAB4C8)
private val DetailsBorder = Color(0x3300FF88)

// Upper bound on the longest edge of the decoded preview bitmap. Coil downsamples larger
// sources to fit, keeping memory bounded (2048px ARGB_8888 ≈ 16 MB worst case).
private const val MAX_DECODE_DIMENSION_PX = 2048

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageDetailsScreen(
    uiState: ShowImageDetailsUiState,
    onBack: () -> Unit,
    onDownload: () -> Unit
) {
    // Skill Step 5: hide the app bar on scroll down, show immediately on scroll up.
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = BackgroundDark,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
        ),
        topBar = {
            DetailsTopBar(
                isSaving = uiState.isSaving,
                onBack = onBack,
                onDownload = onDownload,
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        // Wide windows (tablet / unfolded foldable / desktop): image + summary share
        // one row instead of stacking, so the detail reads as a two-pane layout.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val wide = maxWidth >= 840.dp
            LazyColumn(
                modifier = if (wide) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .maxContentWidth()
                },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (wide) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(modifier = Modifier.weight(1.15f)) {
                                FullImagePanel(imageModel = uiState.imageModel, contentDescription = uiState.details.name)
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                DetailsSummaryPanel(uiState = uiState, onDownload = onDownload)
                            }
                        }
                    }
                } else {
                    item {
                        FullImagePanel(imageModel = uiState.imageModel, contentDescription = uiState.details.name)
                    }
                    item {
                        DetailsSummaryPanel(uiState = uiState, onDownload = onDownload)
                    }
                }
                item {
                    if (uiState.isSaving) {
                        SavingPanel()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsTopBar(
    isSaving: Boolean,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior
) {
    var expanded by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(
                text = stringResource(FoundationR.string.banner_details_title),
                color = AccentGreen,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_header_back),
                    contentDescription = stringResource(FoundationR.string.history_back),
                    tint = AccentGreen
                )
            }
        },
        actions = {
            IconButton(
                enabled = !isSaving,
                onClick = { expanded = true }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_qr_save),
                    contentDescription = stringResource(FoundationR.string.banner_details_menu),
                    tint = if (isSaving) DetailsSubText else AccentGreen
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(FoundationR.string.banner_details_download)) },
                    onClick = {
                        expanded = false
                        onDownload()
                    }
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = HeaderBackground),
        scrollBehavior = scrollBehavior
    )
}

@Composable
private fun FullImagePanel(
    imageModel: Any,
    contentDescription: String
) {
    val context = LocalContext.current
    val resolvedImageModel = resolveImageDetailsModel(imageModel)
    val imageLoader = remember(context) {
        context.imageLoader.newBuilder()
            .components {
                add(SvgDecoder.Factory())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DetailsBorder, RoundedCornerShape(8.dp)),
        color = DetailsPanelStrong,
        shape = RoundedCornerShape(8.dp)
    ) {
        SubcomposeAsyncImage(
            imageLoader = imageLoader,
            model = ImageRequest.Builder(context)
                .data(resolvedImageModel)
                .crossfade(true)
                // Cap decoded dimensions so an oversized source (e.g. a large embedded base64
                // image) downsamples instead of allocating a huge bitmap and risking OOM.
                .size(MAX_DECODE_DIMENSION_PX)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = contentDescription,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit,
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 420.dp)
                        .background(DetailsPanelStrong),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentGreen)
                }
            },
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 420.dp)
                        .background(DetailsPanelStrong)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(FoundationR.string.banner_details_image_failed),
                        color = DetailsSubText,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        )
    }
}

internal fun resolveImageDetailsModel(model: Any): Any {
    if (model !is String) return model
    if (DataUriUtils.isBase64DataUri(model)) {
        val bytes = DataUriUtils.decodeBytes(model)
        if (bytes != null) return ByteBuffer.wrap(bytes)
    }
    return normalizeGithubBlobImageUrl(model)
}

internal fun normalizeGithubBlobImageUrl(url: String): String {
    val githubBlobPrefix = "https://github.com/"
    val marker = "/blob/"
    if (!url.startsWith(githubBlobPrefix) || !url.contains(marker)) return url

    val path = url.removePrefix(githubBlobPrefix)
    val ownerAndRepo = path.substringBefore(marker)
    val remainder = path.substringAfter(marker)
    val branch = remainder.substringBefore('/')
    val filePath = remainder.substringAfter('/', "")
    if (ownerAndRepo.isBlank() || branch.isBlank() || filePath.isBlank()) return url

    val query = url.substringAfter('?', "")
    val suffix = if (query.isBlank()) "" else "?$query"
    return "https://raw.githubusercontent.com/$ownerAndRepo/$branch/$filePath$suffix"
}

@Composable
private fun DetailsSummaryPanel(
    uiState: ShowImageDetailsUiState,
    onDownload: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = DetailsPanelStrong,
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = uiState.details.name,
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = uiState.details.description,
                color = DetailsSubText,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
            HorizontalDivider(color = DetailsBorder)
            MetadataRow(uiState = uiState)
            Button(
                enabled = !uiState.isSaving,
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = BackgroundDark,
                    disabledContainerColor = Color(0xFF26352F),
                    disabledContentColor = DetailsSubText
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_qr_save),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (uiState.isSaving) FoundationR.string.banner_details_saving
                        else FoundationR.string.banner_details_download
                    ),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MetadataRow(uiState: ShowImageDetailsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailChip(
            label = stringResource(FoundationR.string.banner_details_source_label),
            value = stringResource(
                when (uiState.details.source) {
                    is ImageDetailsSource.Local -> FoundationR.string.banner_details_source_local
                    is ImageDetailsSource.Network -> FoundationR.string.banner_details_source_network
                    is ImageDetailsSource.Generated -> FoundationR.string.banner_details_source_generated
                }
            )
        )
        DetailChip(
            label = stringResource(FoundationR.string.banner_details_filename_label),
            value = uiState.details.downloadFileName
        )
    }
}

@Composable
private fun DetailChip(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x161B2D25), RoundedCornerShape(8.dp))
            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = DetailsSubText,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelSmall
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            color = TextBright,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun SavingPanel() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF111722),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(FoundationR.string.banner_details_saving),
                color = TextBright,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = AccentGreen,
                trackColor = Color(0xFF24362F)
            )
        }
    }
}
@Preview(name = "Image details", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 900)
@Composable
private fun ImageDetailsScreenPreview() {
    val context = LocalContext.current
    val details = ImageDetails(
        name = "background.jpg",
        description = "Preview",
        source = ImageDetailsSource.Local(R.drawable.background)
    )
    AircraftTheme {
        ImageDetailsScreen(
            uiState = ShowImageDetailsUiState(
                details = details,
                imageModel = details.toImageModel(context)
            ),
            onBack = {},
            onDownload = {}
        )
    }
}
