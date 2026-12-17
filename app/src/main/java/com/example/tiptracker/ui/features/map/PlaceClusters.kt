package com.example.tiptracker.ui.features.map

import com.google.maps.android.clustering.Cluster
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.clustering.algo.NonHierarchicalDistanceBasedAlgorithm
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Groups items within half of [distanceDp] of each other on screen, in each direction.
 *
 * The library measures this at the zoom rounded down, where everything is up to twice as close
 * together, so at zoom 14.9 it grouped items nearly twice as far apart as at 14. Here the
 * distance shrinks to make up for that, so it's the same on screen at every zoom.
 */
class PlaceClusters<T : ClusterItem>(private val distanceDp: Int) : NonHierarchicalDistanceBasedAlgorithm<T>() {

    /** The latest groups, including places on their own (groups of one). */
    @Volatile
    var shown: Set<Cluster<T>> = emptySet()
        private set

    override fun getClusters(zoom: Float): Set<Cluster<T>> {
        maxDistanceBetweenClusteredItems = (distanceDp * 2f.pow(floor(zoom) - zoom)).roundToInt()
        return super.getClusters(zoom).also { shown = it }
    }
}
