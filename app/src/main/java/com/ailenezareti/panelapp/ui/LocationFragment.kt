package com.ailenezareti.panelapp.ui

import android.graphics.Color
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.ailenezareti.panelapp.R
import com.ailenezareti.panelapp.api.ApiClient
import com.ailenezareti.panelapp.databinding.FragmentLocationBinding
import com.ailenezareti.panelapp.model.LocationPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

class LocationFragment : Fragment(), Refreshable {

    private var _binding: FragmentLocationBinding? = null
    private val binding get() = _binding!!

    private var currentRange = "3h"
    private var lastPoints: List<GeoPoint> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        Configuration.getInstance().load(
            requireContext(),
            PreferenceManager.getDefaultSharedPreferences(requireContext())
        )

        Configuration.getInstance().userAgentValue =
            requireContext().packageName

        Configuration.getInstance().osmdroidBasePath =
            requireContext().cacheDir

        Configuration.getInstance().osmdroidTileCache =
            java.io.File(
                requireContext().cacheDir,
                "osmdroid_tiles"
            )

        _binding =
            FragmentLocationBinding.inflate(
                inflater,
                container,
                false
            )

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(
            view,
            savedInstanceState
        )

        setupMap()
        setupRanges()
        setupButtons()

        refresh()
    }

    private fun setupMap() {

        binding.mapView.setTileSource(
            TileSourceFactory.MAPNIK
        )

        binding.mapView.setMultiTouchControls(true)

        binding.mapView.controller.setZoom(14.0)
    }

    private fun setupRanges() {

        val ranges = listOf(
            "3h" to "3 saat",
            "6h" to "6 saat",
            "today" to "Bugün",
            "3d" to "3 gün",
            "7d" to "7 gün",
            "all" to "Hamısı"
        )

        binding.rangeRecycler.layoutManager =
            LinearLayoutManager(
                requireContext(),
                LinearLayoutManager.HORIZONTAL,
                false
            )

        binding.rangeRecycler.adapter =
            RangeAdapter(
                ranges,
                currentRange
            ) { key ->

                currentRange = key

                loadLocations()
            }
    }

    private fun setupButtons() {

        binding.recenterFab.setOnClickListener {
            recenter()
        }
    }

    override fun refresh() {

        loadLocations()
    }

    private fun loadLocations() {

        val activity =
            activity as? MainActivity
                ?: return

        val child =
            activity.activeChild()
                ?: return

        CoroutineScope(
            Dispatchers.IO
        ).launch {

            try {

                val response =
                    ApiClient
                        .get(requireContext())
                        .getLocations(
                            child.id,
                            currentRange
                        )

                requireActivity()
                    .runOnUiThread {

                        if (_binding == null)
                            return@runOnUiThread

                        val points =
                            response
                                .body()
                                ?.locations
                                ?: emptyList()

                        drawRoute(points)
                    }

            } catch (_: Exception) {

            }
        }
    }

    private fun drawRoute(
        points: List<LocationPoint>
    ) {

        binding.mapView.overlays.clear()

        val empty =
            points.isEmpty()

        binding.locationEmptyText.visibility =
            if (empty)
                View.VISIBLE
            else
                View.GONE

        binding.locationInfoCard.visibility =
            if (empty)
                View.GONE
            else
                View.VISIBLE

        if (empty) {

            binding.lastUpdateText.text =
                "Son yenilənmə: məlumat yoxdur"

            lastPoints =
                emptyList()

            binding.mapView.invalidate()

            return
        }

        val latest =
            points.first()

        binding.lastUpdateText.text =
            "Son yenilənmə: ${
                formatTime(
                    latest.recorded_at
                )
            }"

        /*
         * API-də ən yeni nöqtə
         * birinci gəlir.
         *
         * Xətti köhnədən yeniyə
         * çəkmək üçün reverse edirik.
         */

        val chronological =
            points.reversed()

        val geoPoints =
            chronological.map {

                GeoPoint(
                    it.latitude.toDouble(),
                    it.longitude.toDouble()
                )
            }

        lastPoints =
            geoPoints

        drawPolyline(
            geoPoints
        )

        drawHistoryMarkers(
            geoPoints
        )

        drawLatestMarker(
            geoPoints.last()
        )

        updateLocationCard(
            latest
        )

        binding.mapView.invalidate()

        recenter()
    }

    private fun drawPolyline(
        geoPoints: List<GeoPoint>
    ) {

        if (geoPoints.size <= 1)
            return

        val polyline =
            Polyline().apply {

                setPoints(
                    geoPoints
                )

                outlinePaint.color =
                    Color.parseColor(
                        "#168D86"
                    )

                outlinePaint.strokeWidth =
                    4f

                outlinePaint.alpha =
                    205
            }

        binding.mapView
            .overlays
            .add(polyline)
    }

    private fun drawHistoryMarkers(
        geoPoints: List<GeoPoint>
    ) {

        geoPoints
            .dropLast(1)
            .forEach { geoPoint ->

                val marker =
                    Marker(
                        binding.mapView
                    ).apply {

                        position =
                            geoPoint

                        setAnchor(
                            Marker.ANCHOR_CENTER,
                            Marker.ANCHOR_CENTER
                        )

                        icon =
                            ContextCompat
                                .getDrawable(
                                    requireContext(),
                                    R.drawable.map_dot
                                )

                        setOnMarkerClickListener {
                                _,
                                _ ->

                            true
                        }
                    }

                binding.mapView
                    .overlays
                    .add(marker)
            }
    }

    private fun drawLatestMarker(
        geoPoint: GeoPoint
    ) {

        val marker =
            Marker(
                binding.mapView
            ).apply {

                position =
                    geoPoint

                setAnchor(
                    Marker.ANCHOR_CENTER,
                    Marker.ANCHOR_BOTTOM
                )

                icon =
                    ContextCompat
                        .getDrawable(
                            requireContext(),
                            R.drawable.map_pin
                        )

                title =
                    null

                snippet =
                    null

                setOnMarkerClickListener {
                        _,
                        _ ->

                    binding
                        .locationInfoCard
                        .visibility =
                        View.VISIBLE

                    true
                }
            }

        binding.mapView
            .overlays
            .add(marker)
    }

    private fun updateLocationCard(
        latest: LocationPoint
    ) {

        binding.locationTimeText.text =
            formatRecordedAt(
                latest.recorded_at
            )

        binding.batteryText.text =
            latest.battery_pct
                ?.let {
                    "$it%"
                }
                ?: "—"

        binding.accuracyText.text =
            latest.accuracy_m
                ?.let {

                    "GPS dəqiqliyi: ${
                        formatAccuracy(it)
                    } m"
                }
                ?: "GPS dəqiqliyi: —"
    }

    private fun formatTime(
        value: String
    ): String {

        val clean =
            formatRecordedAt(
                value
            )

        return if (
            clean.length >= 16
        ) {

            clean.substring(
                11,
                16
            )

        } else {

            clean
        }
    }

    private fun formatAccuracy(
        value: String
    ): String {

        return value
            .toDoubleOrNull()
            ?.let { number ->

                if (
                    number % 1.0 == 0.0
                ) {

                    number
                        .toInt()
                        .toString()

                } else {

                    String.format(
                        "%.1f",
                        number
                    )
                }
            }
            ?: value
    }

    private fun formatRecordedAt(
        value: String
    ): String {

        return value
            .replace(
                "T",
                " "
            )
            .replace(
                "Z",
                ""
            )
            .substringBefore("+")
            .take(19)
            .ifBlank {
                value
            }
    }

    private fun recenter() {

        if (
            lastPoints.isEmpty()
        )
            return

        if (
            lastPoints.size == 1
        ) {

            binding
                .mapView
                .controller
                .setCenter(
                    lastPoints.first()
                )

            binding
                .mapView
                .controller
                .setZoom(
                    16.0
                )

        } else {

            val box =
                org.osmdroid.util
                    .BoundingBox
                    .fromGeoPoints(
                        lastPoints
                    )

            binding.mapView.post {

                binding.mapView
                    .zoomToBoundingBox(
                        box,
                        false,
                        80
                    )
            }
        }
    }

    override fun onResume() {

        super.onResume()

        binding.mapView
            .onResume()
    }

    override fun onPause() {

        binding.mapView
            .onPause()

        super.onPause()
    }

    override fun onDestroyView() {

        binding.mapView
            .overlays
            .clear()

        _binding =
            null

        super.onDestroyView()
    }
}
