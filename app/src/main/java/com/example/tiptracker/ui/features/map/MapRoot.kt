package com.example.tiptracker.ui.features.map

import com.example.tiptracker.ui.components.FLOATING_BUTTON_HEIGHT
import com.example.tiptracker.ui.components.FLOATING_BUTTON_ELEVATION
import com.example.tiptracker.ui.theme.card
import com.example.tiptracker.ui.theme.floating
import androidx.annotation.DrawableRes
import com.example.tiptracker.utils.formatDateRelative
import com.example.tiptracker.utils.formatTipPercent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.google.maps.android.compose.MapEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.android.gms.maps.GoogleMap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.example.tiptracker.R
import com.example.tiptracker.data.repository.PlaceDetails
import com.example.tiptracker.ui.components.ListCard
import com.example.tiptracker.ui.components.PlaceAddress
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.MapPlace
import com.example.tiptracker.utils.formatMoney
import com.example.tiptracker.utils.currentLocale
import com.example.tiptracker.utils.formatDateNumeric
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.clustering.Cluster
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.clustering.ClusterManager
import com.google.maps.android.clustering.view.ClusterRenderer
import com.google.maps.android.clustering.view.DefaultClusterRenderer
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.clustering.Clustering
import com.google.maps.android.compose.clustering.ClusteringMarkerProperties
import com.google.maps.android.compose.rememberCameraPositionState
import org.koin.androidx.compose.koinViewModel
import com.example.tiptracker.data.repository.GoogleAccess
import com.example.tiptracker.ui.features.premium.LocalOpenPaywall
import com.example.tiptracker.ui.features.premium.collectGoogleAccess
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.pow
import kotlin.math.sin

private class PlaceMarker(val place: MapPlace, val selected: Boolean) : ClusterItem {
    override val position = LatLng(place.coordinates!!.latitude, place.coordinates.longitude)
    override val title: String = place.name
    override val snippet: String? = null
    // Set in the marker's content instead; the Compose renderer ignores this
    override val zIndex: Float? = null
}

/**
 * Full-screen map of the user's linked places. Tapping a marker centers the map on it and slides
 * up a sheet summarizing the place; dragging the sheet up lists its visits, and tapping a visit
 * opens it. With nothing selected, the sheet lists the visits with no location linked instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapRoot(
    onBack: () -> Unit,
    onLogClick: (Int) -> Unit,
    viewModel: MapViewModel = koinViewModel()
) = BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val deviceLocation by viewModel.deviceLocation.collectAsStateWithLifecycle()
    val unlinkedVisits by viewModel.unlinkedVisits.collectAsStateWithLifecycle()
    val groupPins by viewModel.groupPins.collectAsStateWithLifecycle()
    val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()
    // The map is free; addresses are Premium after the trial
    val addressLocked = collectGoogleAccess() == GoogleAccess.Locked
    val openPaywall = LocalOpenPaywall.current
    val selectedPlace = uiState.selectedPlace
    // Markers are drawn to images, so a change of selection makes new ones to redraw
    val markers = remember(uiState.markers, uiState.selectedPlaceId) {
        uiState.markers.map { PlaceMarker(it, selected = it.placeId == uiState.selectedPlaceId) }
    }
    // The sheet keeps showing the last place while it slides away
    val sheetPlace = rememberLastNonNull(selectedPlace)
    val sheetVisits = rememberLastNonNull(uiState.selectedVisits.takeIf { selectedPlace != null })
        .orEmpty()

    // Creating the map is heavy, and doing it while the page slid in made the slide stutter, so
    // it waits for the slide to finish, over a plain background in the map's color
    val pageTransition = LocalNavAnimatedContentScope.current.transition
    var slideFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { pageTransition.isRunning }.first { !it }
        slideFinished = true
    }
    val darkMap = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val sheetMaxHeight = maxHeight * SHEET_MAX_HEIGHT_FRACTION
    val scope = rememberCoroutineScope()
    val snapshotter = remember { MapSnapshotter() }
    // Partly open on the visits with no location linked, if there are any. Selecting a place
    // swaps in that place; without either, it's hidden.
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val showsUnlinked = selectedPlace == null && unlinkedVisits.isNotEmpty()
    val density = LocalDensity.current
    var summaryHeightPx by rememberSaveable { mutableIntStateOf(0) }
    val summaryHeight = with(density) { summaryHeightPx.toDp() }
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Shows the drag handle and the place's summary, above the navigation bar
    val peekHeight = DRAG_HANDLE_HEIGHT + summaryHeight + navigationBarHeight

    // The sheet follows the selection, and swiping it away clears the selection
    LaunchedEffect(selectedPlace != null, unlinkedVisits.isNotEmpty()) {
        if (selectedPlace == null && unlinkedVisits.isEmpty()) {
            sheetState.hide()
        } else if (sheetState.targetValue == SheetValue.Hidden) {
            // Only when it's hidden or hiding: on returning to the page it's as it was left
            sheetState.partialExpand()
        }
    }
    LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.currentValue }.collect { value ->
            if (value == SheetValue.Hidden) viewModel.onAction(MapAction.SelectPlace(null))
        }
    }
    BackHandler(enabled = selectedPlace != null || sheetState.currentValue == SheetValue.Expanded) {
        if (sheetState.currentValue == SheetValue.Expanded) {
            scope.launch { sheetState.partialExpand() }
        } else {
            viewModel.onAction(MapAction.SelectPlace(null))
        }
    }

    BottomSheetScaffold(
        scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState),
        sheetPeekHeight = peekHeight,
        // The Logs tab's page color, so visits show as cards the same way logs do there
        sheetContainerColor = MaterialTheme.colorScheme.background,
        sheetDragHandle = { DragHandle() },
        sheetContent = {
            // Pictures the map first, to show while it's rebuilt on return
            val openLog = { logId: Int ->
                snapshotter.take { snapshot ->
                    viewModel.mapSnapshot = snapshot
                    onLogClick(logId)
                }
            }
            val toggleSheet = {
                scope.launch {
                    if (sheetState.currentValue == SheetValue.Expanded) {
                        sheetState.partialExpand()
                    } else {
                        sheetState.expand()
                    }
                }
                Unit
            }
            if (showsUnlinked) {
                UnlinkedSheet(
                    visits = unlinkedVisits,
                    onSummaryClick = toggleSheet,
                    onSummaryMeasured = { summaryHeightPx = it },
                    onLogClick = openLog,
                    modifier = Modifier.heightIn(max = sheetMaxHeight)
                )
            } else sheetPlace?.let { place ->
                PlaceSheet(
                    place = place,
                    visits = sheetVisits,
                    address = uiState.selectedAddress,
                    isLoadingAddress = uiState.isLoadingAddress,
                    addressFailed = uiState.addressFailed,
                    addressLocked = addressLocked,
                    onShowAddress = if (addressLocked) openPaywall else {
                        { viewModel.onAction(MapAction.ShowAddress) }
                    },
                    onSummaryClick = toggleSheet,
                    onSummaryMeasured = { summaryHeightPx = it },
                    onLogClick = openLog,
                    // Leaves some map showing above it
                    modifier = Modifier.heightIn(max = sheetMaxHeight)
                )
            }
        }
    ) {
        // Full screen: the map runs under the status bar, with floating controls kept clear of it
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (darkMap) DARK_MAP_PLACEHOLDER else LIGHT_MAP_PLACEHOLDER)
        ) {
            viewModel.mapSnapshot?.let { snapshot ->
                Image(
                    bitmap = snapshot,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Built once the places have loaded, so it opens already framed on them
            if (!uiState.isLoading && slideFinished) {
                PlacesMap(
                    markers = markers,
                    snapshotter = snapshotter,
                    snapshot = viewModel.mapSnapshot,
                    onShown = { viewModel.mapSnapshot = null },
                    selectedPosition = markers.find { it.selected }?.position,
                    deviceLocation = deviceLocation?.let { LatLng(it.latitude, it.longitude) },
                    groupPins = groupPins,
                    // Google's logo and the centering keep clear of the sheet
                    bottomInset = if (sheetState.targetValue != SheetValue.Hidden) peekHeight else navigationBarHeight,
                    onPlaceClick = { viewModel.onAction(MapAction.SelectPlace(it.placeId)) },
                    onMapClick = { viewModel.onAction(MapAction.SelectPlace(null)) }
                )
            }

            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.floating,
                shadowElevation = FLOATING_BUTTON_ELEVATION,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .size(BACK_BUTTON_SIZE)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = "Back",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            MapOptions(
                groupPins = groupPins,
                onGroupPinsChange = { viewModel.onAction(MapAction.GroupPins(it)) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
            )

            MapStatus(
                uiState = uiState,
                isOffline = isOffline,
                onRetry = { viewModel.onAction(MapAction.RetryLocating) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    // Centered, between the back and options buttons
                    .padding(top = 12.dp, start = STATUS_SIDE_INSET, end = STATUS_SIDE_INSET)
            )
        }
    }
}

/** Takes pictures of the map, once it's built. */
private class MapSnapshotter {
    var map: GoogleMap? = null

    /** Calls [onDone] with a picture of the map, or null without one. */
    fun take(onDone: (ImageBitmap?) -> Unit) {
        val map = map ?: return onDone(null)
        map.snapshot { onDone(it?.asImageBitmap()) }
    }
}

/** [value], or while it's null, the last non-null value it had. */
@Composable
private fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    return value ?: last.value
}

// Clustering is marked experimental in maps-compose
@OptIn(MapsComposeExperimentalApi::class)
@Composable
private fun PlacesMap(
    markers: List<PlaceMarker>,
    snapshotter: MapSnapshotter,
    // A picture of the map to cover it until it's drawn, instead of a plain color
    snapshot: ImageBitmap?,
    // Called once the map shows
    onShown: () -> Unit,
    selectedPosition: LatLng?,
    // Where the phone is, if known: the map opens on the user's places nearby
    deviceLocation: LatLng?,
    // Off, every place gets its own pin, however close
    groupPins: Boolean,
    bottomInset: Dp,
    onPlaceClick: (MapPlace) -> Unit,
    onMapClick: () -> Unit
) = BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    // Opens framed on the places it has (see openingFrame), instead of the whole world zooming in
    val initialFrame = remember { openingFrame(markers, deviceLocation, maxWidth.value) }
    val cameraPositionState = rememberCameraPositionState {
        position = framing(initialFrame, maxWidth.value, maxHeight.value)
            ?: CameraPosition.fromLatLngZoom(LatLng(0.0, 0.0), 1f)
    }
    val density = LocalDensity.current
    val edgePadding = with(density) { EDGE_PADDING.roundToPx() }
    // Keeps Google's logo and the centering clear of the status bar and buttons along the top,
    // and whatever covers the bottom (the navigation bar, or the sheet)
    val systemBars = WindowInsets.systemBars.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val padding = with(density) {
        MapPadding(
            left = systemBars.calculateLeftPadding(layoutDirection).roundToPx(),
            top = (systemBars.calculateTopPadding() + TOP_CONTROLS_HEIGHT).roundToPx(),
            right = systemBars.calculateRightPadding(layoutDirection).roundToPx(),
            bottom = bottomInset.roundToPx()
        )
    }
    var appliedPadding by remember { mutableStateOf<MapPadding?>(null) }
    // Back from a visit, with the map as it was left: only then is there a picture of it
    val returning = remember { snapshot != null }
    // Where the camera pointed as the map opened, kept while the padding settles
    var openingTarget by remember { mutableStateOf<LatLng?>(null) }
    // The place the camera last glided to; saved, so returning to the page doesn't glide again
    var centeredOn by rememberSaveable { mutableStateOf<LatLng?>(null) }
    DisposableEffect(snapshotter) { onDispose { snapshotter.map = null } }
    val scope = rememberCoroutineScope()

    // The library animates replaced markers into the nearest cluster, so selecting a place sent
    // nearby ones flying into clusters. Animations are only on while zooming.
    var clusterRenderer by remember { mutableStateOf<ClusterRenderer<PlaceMarker>?>(null) }
    DisposableEffect(markers) {
        clusterRenderer?.setAnimation(false)
        onDispose { }
    }
    LaunchedEffect(clusterRenderer) {
        val renderer = clusterRenderer ?: return@LaunchedEffect
        snapshotFlow { cameraPositionState.position.zoom }
            .drop(1)
            .collect { renderer.setAnimation(true) }
    }
    val clusteredBy = remember { arrayOfNulls<ClusterManager<PlaceMarker>>(1) }
    val clusters = remember { PlaceClusters<PlaceMarker>(if (groupPins) CLUSTER_DISTANCE_DP else 0) }
    // A distance of 0 only groups places at the very same spot
    LaunchedEffect(groupPins) {
        val distance = if (groupPins) CLUSTER_DISTANCE_DP else 0
        if (clusters.distanceDp != distance) {
            clusters.distanceDp = distance
            clusteredBy[0]?.cluster()
        }
    }
    // Where the latest touch began, for telling which marker was meant. Not state: nothing
    // is drawn from it.
    val lastTouch = remember { arrayOfNulls<Offset>(1) }

    // The marker or cluster a tap was for. The map takes taps for a marker from about three times
    // its size, over its neighbours, so this works it out: on a drawn circle, the one drawn on top
    // there (where markers overlap, the one the finger can see); otherwise the nearest to the
    // finger within a normal touch target, or null for the map itself. Without a touch (a screen
    // reader's click), it's [clicked], the one the map reports.
    fun tapped(clicked: Cluster<PlaceMarker>?): Cluster<PlaceMarker>? {
        val touch = lastTouch[0] ?: return clicked
        lastTouch[0] = null
        val projection = cameraPositionState.projection ?: return clicked
        val near = clusters.shown
            .map { cluster ->
                val point = projection.toScreenLocation(cluster.position)
                cluster to (Offset(point.x.toFloat(), point.y.toFloat()) - touch).getDistance()
            }
            .filter { (_, distance) -> distance <= with(density) { TAP_RADIUS.toPx() } }
        val grouped = { cluster: Cluster<PlaceMarker> -> cluster.size >= MIN_CLUSTER_SIZE }
        val onCircle = near.filter { (cluster, distance) ->
            val size = if (grouped(cluster)) CLUSTER_BUBBLE_SIZE else MARKER_SIZE
            distance <= with(density) { size.toPx() } / 2
        }
        // The same order they're drawn in (see the z-indexes below)
        return onCircle
            .maxWithOrNull(
                compareBy<Pair<Cluster<PlaceMarker>, Float>>(
                    { (cluster, _) -> !grouped(cluster) && cluster.items.first().selected },
                    { (cluster, _) -> grouped(cluster) },
                    { (cluster, _) -> cluster.items.first().place.averageRating }
                )
            )
            ?.first
            ?: near.minByOrNull { (_, distance) -> distance }?.first
    }

    // Zooms in just until every place in the cluster stands on its own, or as far as they all
    // still fit on screen if some are too close together for that
    fun zoomInto(cluster: Cluster<PlaceMarker>) {
        val positions = cluster.items.map { it.position }
        val bounds = LatLngBounds.builder().apply { positions.forEach(::include) }.build()
        val fits = zoomToFit(
            positions,
            widthDp = maxWidth.value - (padding.left + padding.right) / density.density,
            heightDp = maxHeight.value - (padding.top + padding.bottom) / density.density
        )
        val zoom = minOf(zoomToSeparate(positions), fits, MAX_ZOOM.toDouble()).toFloat()
        scope.launch {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(bounds.center, zoom))
        }
    }

    fun onTap(cluster: Cluster<PlaceMarker>?) = when {
        cluster == null -> onMapClick()
        cluster.size >= MIN_CLUSTER_SIZE -> zoomInto(cluster)
        else -> onPlaceClick(cluster.items.first().place)
    }

    val context = LocalContext.current
    // Follows the app's theme (its own dark mode setting, not only the system's)
    val darkMap = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val mapStyle = remember(darkMap) {
        MapStyleOptions.loadRawResourceStyle(
            context,
            if (darkMap) R.raw.map_style_dark else R.raw.map_style
        )
    }
    var mapLoaded by remember { mutableStateOf(false) }
    // Until the user moves the map themselves, it reframes when places are located after opening
    // or the phone's location comes in, if that changes which places it opens on
    var userMovedMap by remember { mutableStateOf(false) }
    var framed by remember { mutableStateOf(initialFrame.toSet()) }

    LaunchedEffect(cameraPositionState.isMoving) {
        if (cameraPositionState.isMoving &&
            cameraPositionState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE
        ) {
            userMovedMap = true
        }
    }
    LaunchedEffect(mapLoaded, markers.size, deviceLocation) {
        if (!mapLoaded || userMovedMap || markers.isEmpty()) return@LaunchedEffect
        val frame = openingFrame(markers, deviceLocation, maxWidth.value)
        if (frame.toSet() == framed) return@LaunchedEffect
        framed = frame.toSet()
        val update = if (frame.size == 1) {
            CameraUpdateFactory.newLatLngZoom(frame.first(), SINGLE_PLACE_ZOOM)
        } else {
            val bounds = LatLngBounds.builder().apply { frame.forEach(::include) }.build()
            CameraUpdateFactory.newLatLngBounds(bounds, edgePadding)
        }
        cameraPositionState.animate(update)
    }

    val placeholder = if (darkMap) DARK_MAP_PLACEHOLDER else LIGHT_MAP_PLACEHOLDER
    // Until the map has drawn with its style, it shows the SDK's own light background and map,
    // a white flash in dark mode. A cover in the map's color hides that, then fades out. The
    // fallback is for when the map never reports loaded (e.g. offline tiles).
    var mapShown by remember { mutableStateOf(false) }
    LaunchedEffect(mapLoaded) {
        if (!mapLoaded) {
            delay(MAP_COVER_FALLBACK_MS)
        } else if (snapshot != null) {
            // Markers are added just after the map loads; the picture already has them
            delay(MARKERS_SETTLE_MS)
        }
        mapShown = true
    }
    val coverAlpha by animateFloatAsState(
        targetValue = if (mapShown) 0f else 1f,
        animationSpec = tween(MAP_COVER_FADE_MS),
        label = "mapCover"
    )

    GoogleMap(
        modifier = Modifier
            .fillMaxSize()
            // Only notes where touches start; the map still gets them all
            .pointerInput(Unit) {
                awaitEachGesture {
                    lastTouch[0] = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
                }
            },
        cameraPositionState = cameraPositionState,
        // Drawn before the tiles and style load, so start in the map's own color
        googleMapOptionsFactory = { GoogleMapOptions().backgroundColor(placeholder.toArgb()) },
        // The SDK's base map otherwise follows the system's dark mode, not the app's setting
        mapColorScheme = if (darkMap) ComposeMapColorScheme.DARK else ComposeMapColorScheme.LIGHT,
        // The user's places are the point, so the map stays quiet: no markers or names of
        // Google's for places, stations or buildings (only areas, roads and parks), and muted colors so the badges stand out. The light style
        // leaves the land as it is: between zooms 16 and 17, Google tints any land a style
        // changes, which turned the light map gray-green.
        properties = MapProperties(mapStyleOptions = mapStyle),
        uiSettings = MapUiSettings(mapToolbarEnabled = false, zoomControlsEnabled = false),
        onMapLoaded = { mapLoaded = true },
        onMapClick = { onTap(tapped(clicked = null)) }
    ) {
        MapEffect(Unit) { map -> snapshotter.map = map }

        // Padding is set here rather than through contentPadding to control the camera around
        // it. New padding keeps what's on screen and moves the camera's target to the new
        // center, which is what's wanted once the map shows (the sheet sliding up doesn't move
        // the map). Before then, the map is opening with a camera whose target belongs at the
        // center of the padding (the initial framing, or the camera saved on leaving the page),
        // while the padding settles (the sheet measures itself after the map is built), so the
        // target is put back after each change.
        // Freshly opened and untouched, though, the places are framed again in the room left
        // (the sheet of visits with no location linked can slide up as the map opens).
        MapEffect(padding, selectedPosition) { map ->
            if (appliedPadding != padding) {
                val reframe = !returning && !userMovedMap && selectedPosition == null && markers.isNotEmpty()
                val target = if (mapShown || reframe) {
                    null
                } else {
                    openingTarget ?: map.cameraPosition.target.also { openingTarget = it }
                }
                map.setPadding(padding.left, padding.top, padding.right, padding.bottom)
                target?.let { map.moveCamera(CameraUpdateFactory.newLatLng(it)) }
                appliedPadding = padding
                if (reframe) {
                    val frame = openingFrame(markers, deviceLocation, maxWidth.value)
                    framed = frame.toSet()
                    framing(
                        frame,
                        widthDp = maxWidth.value - (padding.left + padding.right) / density.density,
                        heightDp = maxHeight.value - (padding.top + padding.bottom) / density.density
                    )?.let { position ->
                        val update = CameraUpdateFactory.newCameraPosition(position)
                        if (mapShown) cameraPositionState.animate(update) else map.moveCamera(update)
                    }
                }
            }
            // Glides to a newly selected place, keeping the zoom. Marked done only once there:
            // the sheet sliding up changes the padding, which restarts this mid-glide
            if (selectedPosition == null) {
                centeredOn = null
            } else if (selectedPosition != centeredOn) {
                cameraPositionState.animate(CameraUpdateFactory.newLatLng(selectedPosition))
                centeredOn = selectedPosition
            }
        }

        Clustering(
            items = markers,
            onClusterClick = { cluster ->
                onTap(tapped(clicked = cluster))
                true
            },
            onClusterItemClick = { marker ->
                onTap(tapped(clicked = clusters.shown.find { marker in it.items }))
                true // No default info window; the sheet shows the place
            },
            clusterItemContent = { marker ->
                // The selected place draws over everything it overlaps
                // Better-rated places draw over worse ones they overlap, below groups
                ClusteringMarkerProperties(
                    zIndex = if (marker.selected) {
                        SELECTED_Z_INDEX
                    } else {
                        (marker.place.averageRating / 10 * RATED_Z_RANGE).toFloat()
                    }
                )
                RatingMarker(marker.place.averageRating, marker.place.visitCount, marker.selected)
            },
            clusterContent = { cluster -> ClusterBubble(cluster.size) },
            // Where a place's badge or halo reaches a cluster, the cluster sits on top
            clusterContentZIndex = CLUSTER_Z_INDEX,
            // Centered on the place, since they're badges rather than pins
            clusterItemContentAnchor = Offset(0.5f, 0.5f),
            clusterContentAnchor = Offset(0.5f, 0.5f),
            onClusterManager = { manager ->
                // Called on every recomposition; setting it copies the manager's places over
                if (clusteredBy[0] !== manager) {
                    clusteredBy[0] = manager
                    manager.algorithm = clusters
                }
                // Even just two places group (the library's default is 4)
                (manager.renderer as? DefaultClusterRenderer<*>)?.minClusterSize = MIN_CLUSTER_SIZE
                clusterRenderer = manager.renderer
            }
        )
    }

    LaunchedEffect(coverAlpha == 0f) { if (coverAlpha == 0f) onShown() }
    // Drawn over the map; it doesn't take touches, so the map is usable as it fades
    if (coverAlpha > 0f) {
        if (snapshot != null) {
            Image(
                bitmap = snapshot,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = coverAlpha }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = coverAlpha }
                    .background(placeholder)
            )
        }
    }
}

/**
 * A place's marker: its average rating in a circle colored by how good it is, with a white ring
 * so it stands out from the map. Selected, a soft halo in its rating's color surrounds it; the
 * circle itself never changes, so its color keeps meaning the rating. With more than one log, a
 * count badge sits on its top-right edge.
 */
@Composable
private fun RatingMarker(rating: Double, logCount: Int, selected: Boolean) {
    val (ratingColor, ratingText) = ratingColors(rating)
    // The marker is drawn into a bitmap the size of this box, so the badge needs room inside it.
    // The room is even on all sides, keeping the circle centered on the place.
    // The room also fits the halo, so selecting a place doesn't change the marker's size
    Box(modifier = Modifier.padding(MARKER_BADGE_ROOM)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(MARKER_SIZE)
                // Drawn past the circle, into the room around it, and before the shadow's clip
                .drawBehind {
                    if (selected) {
                        drawCircle(
                            color = ratingColor.copy(alpha = HALO_ALPHA),
                            radius = size.minDimension / 2 + HALO_WIDTH.toPx()
                        )
                    }
                }
                .background(ratingColor, CircleShape)
                // A darker edge in its own color, so overlapping markers stay apart
                .border(MARKER_OUTLINE_WIDTH, ratingColor.outlined(), CircleShape)
        ) {
            // White on yellow is faint, so a soft shadow lifts it there, keeping it white like the
            // other colors' text
            val density = LocalDensity.current.density
            val shadow = if (rating > 5.0 && rating < 8.0) {
                Shadow(
                    color = Color.Black.copy(alpha = YELLOW_TEXT_SHADOW_ALPHA),
                    offset = Offset(0f, 1f * density),
                    blurRadius = 3f * density
                )
            } else {
                null
            }
            Text(
                text = String.format(currentLocale(), "%.1f", rating),
                color = ratingText,
                style = MaterialTheme.typography.labelLarge.copy(shadow = shadow),
                fontWeight = FontWeight.Bold
            )
        }
        if (logCount > 1) {
            LogCountBadge(
                count = logCount,
                outline = ratingColor.outlined(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = BADGE_OVERHANG, y = -BADGE_OVERHANG)
            )
        }
    }
}

/** How many logs a place has: dark, so it doesn't read as a rating color. */
@Composable
private fun LogCountBadge(count: Int, outline: Color, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .background(MARKER_DARK, CircleShape)
            // Edged like its marker, so it still stands apart from the circle under it
            .border(MARKER_OUTLINE_WIDTH, outline, CircleShape)
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private val MARKER_SIZE = 36.dp
private val CLUSTER_BUBBLE_SIZE = 40.dp
// Space around a marker's circle for its badge to overhang, and its halo when selected
private val MARKER_BADGE_ROOM = 8.dp
// How far the selected halo reaches past the circle (within MARKER_BADGE_ROOM), and how solid
private val HALO_WIDTH = 7.dp
private const val HALO_ALPHA = 0.4f
// How far the badge sticks out past the circle's bounding square
private val BADGE_OVERHANG = 6.dp

private val MARKER_DARK = Color(0xFF202124)
private val MARKER_OUTLINE_WIDTH = 1.5.dp
private const val YELLOW_TEXT_SHADOW_ALPHA = 0.45f
// How much darker a marker's outline is than its rating color
private const val MARKER_OUTLINE_DARKEN = 0.35f

private fun Color.outlined() = lerp(this, Color.Black, MARKER_OUTLINE_DARKEN)

// Red at 5 or below, yellow below 8, green from 8 (ratings are 0-10), all with white text
private fun ratingColors(rating: Double): Pair<Color, Color> = when {
    rating <= 5.0 -> Color(0xFFD93025) to Color.White
    rating < 8.0 -> Color(0xFFF9AB00) to Color.White
    else -> Color(0xFF1E8E3E) to Color.White
}

/** A group of nearby places: white with a dark outline, so it doesn't read as a rating. */
@Composable
private fun ClusterBubble(count: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(CLUSTER_BUBBLE_SIZE)
            .shadow(3.dp, CircleShape)
            .background(Color.White, CircleShape)
            .border(2.dp, MARKER_DARK, CircleShape)
    ) {
        Text(
            text = count.toString(),
            color = MARKER_DARK,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

/** The map's options, behind a button like the back button: for now, grouping nearby pins. */
@Composable
private fun MapOptions(groupPins: Boolean, onGroupPinsChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.floating,
            shadowElevation = FLOATING_BUTTON_ELEVATION,
            modifier = Modifier.size(BACK_BUTTON_SIZE)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.layers),
                    contentDescription = "Map options",
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Group nearby pins") },
                onClick = { onGroupPinsChange(!groupPins) },
                trailingIcon = {
                    // The whole row toggles it, so the switch itself is only for show
                    Switch(checked = groupPins, onCheckedChange = null)
                }
            )
        }
    }
}

/** What the map is doing, when some places aren't on it. */
@Composable
private fun MapStatus(
    uiState: MapUiState,
    isOffline: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Online with places still missing, the lookups failed: tapping the chip tries again
    val canRetry = !uiState.isLoading && uiState.locatingCount == 0 && uiState.unlocatedCount > 0 &&
        !isOffline
    val text = when {
        uiState.isLoading -> null
        uiState.places.isEmpty() ->
            "No linked places yet. Pick a restaurant from the suggestions when logging to see it here."
        uiState.locatingCount > 0 -> "Locating ${places(uiState.locatingCount)}…"
        // Short enough to fit between the buttons on a 360dp screen
        uiState.unlocatedCount > 0 && isOffline -> "Offline · ${places(uiState.unlocatedCount)} can't load"
        uiState.unlocatedCount > 0 -> "${places(uiState.unlocatedCount)} didn't load · "
        else -> null
    } ?: return
    // Styled like the back button beside it: same surface, shadow and height
    Surface(
        shape = RoundedCornerShape(BACK_BUTTON_SIZE / 2),
        color = MaterialTheme.colorScheme.floating,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = FLOATING_BUTTON_ELEVATION,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(if (canRetry) Modifier.clickable(onClickLabel = "Retry", onClick = onRetry) else Modifier)
                .heightIn(min = BACK_BUTTON_SIZE)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            val shown = if (canRetry) {
                buildAnnotatedString {
                    append(text)
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)) {
                        append("Retry")
                    }
                }
            } else {
                AnnotatedString(text)
            }
            Text(text = shown, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

private fun places(count: Int) = if (count == 1) "1 place" else "$count places"

@Composable
private fun DragHandle() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(DRAG_HANDLE_HEIGHT)
    ) {
        Box(
            modifier = Modifier
                .size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
        )
    }
}

/**
 * The selected place: a summary (what the collapsed sheet shows; tapping it expands or collapses
 * the sheet), then its visits, newest first. Tapping a visit opens it.
 */
@Composable
private fun PlaceSheet(
    place: MapPlace,
    visits: List<Log>,
    address: PlaceDetails?,
    isLoadingAddress: Boolean,
    addressFailed: Boolean,
    addressLocked: Boolean,
    onShowAddress: () -> Unit,
    onSummaryClick: () -> Unit,
    onSummaryMeasured: (heightPx: Int) -> Unit,
    onLogClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        PlaceSummary(
            place = place,
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onSummaryMeasured(it.height) }
                .clickable(onClick = onSummaryClick)
                .padding(start = SHEET_INSET, end = SHEET_INSET, bottom = 16.dp)
        )
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(horizontal = SHEET_INSET)
        )
        // Cards inset their text, so it lines up with the summary's
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                start = SHEET_INSET - ROW_INSET,
                end = SHEET_INSET - ROW_INSET,
                top = 8.dp,
                bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        ) {
            item {
                PlaceAddress(
                    details = address,
                    isLoading = isLoadingAddress,
                    failed = addressFailed,
                    locked = addressLocked,
                    onShow = onShowAddress,
                    modifier = Modifier.padding(horizontal = ROW_INSET)
                )
            }
            items(visits, key = { it.id }) { log ->
                VisitRow(log = log, onClick = { onLogClick(log.id) })
            }
        }
    }
}

/**
 * The visits with no location linked (typed in, not picked from Google Maps), which the map
 * can't show: a summary, then the visits, newest first, each with its restaurant's name.
 */
@Composable
private fun UnlinkedSheet(
    visits: List<Log>,
    onSummaryClick: () -> Unit,
    onSummaryMeasured: (heightPx: Int) -> Unit,
    onLogClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onSummaryMeasured(it.height) }
                .clickable(onClick = onSummaryClick)
                .padding(start = SHEET_INSET, end = SHEET_INSET, bottom = 16.dp)
        ) {
            // What's missing, then why
            Text(
                text = "${if (visits.size == 1) "1 visit" else "${visits.size} visits"} not on the map",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "No location linked",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(horizontal = SHEET_INSET)
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                start = SHEET_INSET - ROW_INSET,
                end = SHEET_INSET - ROW_INSET,
                top = 8.dp,
                bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        ) {
            items(visits, key = { it.id }) { log ->
                VisitRow(log = log, onClick = { onLogClick(log.id) }, showName = true)
            }
        }
    }
}

/** The place's name, when the user was last there, and their habits there. */
@Composable
private fun PlaceSummary(place: MapPlace, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = place.name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = lastVisited(place),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            // Averages across the visits, styled like the stats on each visit below
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlaceStat(
                        icon = R.drawable.money,
                        text = formatMoney(place.averagePerPerson),
                        description = "Average spent per person"
                    )
                    PlaceStat(
                        icon = R.drawable.hand_meal,
                        text = "${formatTipPercent(place.averageTipPercent)}%",
                        description = "Average tip"
                    )
                    PlaceStat(
                        icon = R.drawable.person,
                        text = formatAverage(place.averagePartySize, currentLocale()),
                        description = "Average party size"
                    )
                }
            }
        }
    }
}

/**
 * One visit, a card like a log in the Logs tab, on one line when the place is already known:
 * when, its tip, party size and rating, then the total. With [showName], the restaurant's name
 * goes above, when it has one.
 */
@Composable
private fun VisitRow(log: Log, onClick: () -> Unit, showName: Boolean = false) {
    ListCard(onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = ROW_INSET, vertical = 12.dp)) {
            if (showName && log.restaurantName.isNotBlank()) {
                Text(
                    text = log.restaurantName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDateNumeric(log.date),
                    // Equal-width digits, so every date is the same width and the stats line up
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.width(12.dp))
                // Weighted, so it's measured last: the total always gets its full width
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    VisitStat(R.drawable.hand_meal, "${log.tipPercent.roundToInt()}%")
                    VisitStat(R.drawable.person, "${log.partySize}")
                    VisitStat(R.drawable.star, String.format(currentLocale(), "%.1f", log.rating))
                }
                Text(
                    text = formatMoney(log.total),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** A stat in the summary: like [VisitStat], a size up, with what it is for screen readers. */
@Composable
private fun PlaceStat(@DrawableRes icon: Int, text: String, description: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$description: $text" }
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

// 2.5, or 2 rather than 2.0
private fun formatAverage(value: Double, locale: Locale): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(locale, "%.1f", value)

@Composable
private fun VisitStat(@DrawableRes icon: Int, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(14.dp)
        )
        Text(text = text, style = MaterialTheme.typography.labelMedium)
    }
}

private fun lastVisited(place: MapPlace): String {
    val last = formatDateRelative(place.lastVisited)
    return if (last == "Today" || last == "Yesterday") {
        "Last visited ${last.lowercase()}"
    } else {
        "Last visited $last"
    }
}

/** Map padding in pixels. */
private data class MapPadding(val left: Int, val top: Int, val right: Int, val bottom: Int)

// Map math works in "world" coordinates: Web Mercator scaled to a 0-1 square, which at zoom z
// spans 256 * 2^z dp on screen

private fun worldX(position: LatLng) = position.longitude / 360 + 0.5

private fun worldY(position: LatLng): Double {
    val sinLat = sin(Math.toRadians(position.latitude)).coerceIn(-0.9999, 0.9999)
    return 0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)
}

/**
 * The places to open on. All of them when they fit at FRAME_MIN_ZOOM or closer. Otherwise
 * framing them all would zoom out to oceans and continents, or past the farthest the map goes,
 * so it frames one area instead: places join an area when they're within about one such screen
 * of another place in it. The area the phone is in wins (one with a place within a screen of
 * [deviceLocation]); otherwise, or with none there, the area with the most visits, then the one
 * with the latest visit. Panning or zooming out shows the rest.
 */
private fun openingFrame(
    markers: List<PlaceMarker>,
    deviceLocation: LatLng?,
    widthDp: Float
): List<LatLng> {
    val positions = markers.map { it.position }
    if (positions.size < 2) return positions
    // How much of the world one screen shows at FRAME_MIN_ZOOM, within the edge padding
    val screen = (widthDp - 2 * EDGE_PADDING.value) / (256 * 2.0.pow(FRAME_MIN_ZOOM))
    if (spanX(positions) <= screen && spanY(positions) <= screen) return positions
    fun near(a: LatLng, b: LatLng) =
        abs(worldX(a) - worldX(b)) <= screen && abs(worldY(a) - worldY(b)) <= screen

    // Areas: places linked through neighbours closer than a screen in both directions
    val area = IntArray(markers.size) { it }
    fun root(i: Int): Int = if (area[i] == i) i else root(area[i]).also { area[i] = it }
    for (i in markers.indices) for (j in i + 1 until markers.size) {
        if (near(positions[i], positions[j])) area[root(i)] = root(j)
    }
    val areas = markers.indices.groupBy(::root).values
    // Areas with a place near the phone, if any
    val here = deviceLocation?.let { location ->
        areas.filter { members -> members.any { near(positions[it], location) } }
    }.orEmpty()
    val best = here.ifEmpty { areas }.maxWith(
        compareBy<List<Int>> { members -> members.sumOf { markers[it].place.visitCount } }
            .thenBy { members -> members.maxOf { markers[it].place.lastVisited } }
    )
    return best.map { positions[it] }
}

private fun spanX(positions: List<LatLng>) = positions.maxOf(::worldX) - positions.minOf(::worldX)

private fun spanY(positions: List<LatLng>) = positions.maxOf(::worldY) - positions.minOf(::worldY)

/**
 * A camera showing all [positions] in a [widthDp] by [heightDp] map, inset by EDGE_PADDING.
 * Null without positions.
 */
private fun framing(positions: List<LatLng>, widthDp: Float, heightDp: Float): CameraPosition? {
    if (positions.isEmpty()) return null
    val bounds = LatLngBounds.builder().apply { positions.forEach(::include) }.build()
    if (positions.size == 1) return CameraPosition.fromLatLngZoom(bounds.center, SINGLE_PLACE_ZOOM)
    val zoom = minOf(zoomToFit(positions, widthDp, heightDp), SINGLE_PLACE_ZOOM.toDouble())
    return CameraPosition.fromLatLngZoom(bounds.center, zoom.toFloat())
}

/**
 * The closest zoom that shows all [positions], centered, in a [widthDp] by [heightDp] map,
 * inset by EDGE_PADDING. Unlimited when they're all at one spot.
 */
private fun zoomToFit(positions: List<LatLng>, widthDp: Float, heightDp: Float): Double {
    val spanX = spanX(positions)
    val spanY = spanY(positions)
    val usableWidth = widthDp - 2 * EDGE_PADDING.value
    val usableHeight = heightDp - 2 * EDGE_PADDING.value
    return minOf(
        if (spanX > 0) log2(usableWidth / (256 * spanX)) else Double.MAX_VALUE,
        if (spanY > 0) log2(usableHeight / (256 * spanY)) else Double.MAX_VALUE
    )
}

/**
 * The zoom just past which none of [positions] group: places group within half of
 * CLUSTER_DISTANCE_DP of each other in each direction (see PlaceClusters), so it's set by the
 * closest two. Unlimited when two are at one spot.
 */
private fun zoomToSeparate(positions: List<LatLng>): Double {
    val closest = positions.indices.minOf { i ->
        (i + 1 until positions.size).minOfOrNull { j ->
            maxOf(
                abs(worldX(positions[i]) - worldX(positions[j])),
                abs(worldY(positions[i]) - worldY(positions[j]))
            )
        } ?: Double.MAX_VALUE
    }
    if (closest <= 0.0) return Double.MAX_VALUE
    // Apart when closest > (distance / 256 / 2^z) / 2
    return log2(CLUSTER_DISTANCE_DP / (512 * closest)) + SEPARATE_MARGIN
}

private const val SINGLE_PLACE_ZOOM = 15f
// The farthest out the map opens: about 800 km across on a phone, enough for a region like Ohio
// and southern Ontario together
private const val FRAME_MIN_ZOOM = 5.0
private const val MAX_ZOOM = 21f
// How close places must be on screen to group. Places left apart are more than half this apart
// (38dp), so their 36dp circles never overlap
private const val CLUSTER_DISTANCE_DP = 76
// Covers PlaceClusters measuring in whole dp
private const val SEPARATE_MARGIN = 0.05
// How far from a marker's center a tap still counts: a standard 48dp touch target
private val TAP_RADIUS = 24.dp
private const val MIN_CLUSTER_SIZE = 2
// Places are at 0
private const val CLUSTER_Z_INDEX = 1f
// Places stack by rating within 0 up to this, under groups (CLUSTER_Z_INDEX)
private const val RATED_Z_RANGE = 0.9
private const val SELECTED_Z_INDEX = 2f
private val EDGE_PADDING = 64.dp
// Roughly the land color of each map style, shown until the map is created
private const val MAP_COVER_FADE_MS = 200
private const val MAP_COVER_FALLBACK_MS = 1_500L
private const val MARKERS_SETTLE_MS = 300L
private val LIGHT_MAP_PLACEHOLDER = Color(0xFFEEF0F1)
private val DARK_MAP_PLACEHOLDER = Color(0xFF1F2123)
private val BACK_BUTTON_SIZE = FLOATING_BUTTON_HEIGHT
private val DRAG_HANDLE_HEIGHT = 24.dp
// Where the sheet's text starts from either edge
private val SHEET_INSET = 24.dp
// How far inside a visit row its text starts
private val ROW_INSET = 8.dp
// How much of the screen the expanded sheet may cover, leaving some map above it
private const val SHEET_MAX_HEIGHT_FRACTION = 0.85f
// The back button plus its margin, so the centered status chip never runs under it
private val STATUS_SIDE_INSET = 68.dp
// The row of buttons along the top, below the status bar, that the map keeps places clear of
private val TOP_CONTROLS_HEIGHT = BACK_BUTTON_SIZE + 12.dp
