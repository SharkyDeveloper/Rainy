package com.rainy.weather

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import org.json.JSONObject

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var alerts: LinearLayout
    private val channelId = "rainy_alerts"
    private var lastAlertIds = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(242, 247, 252))
        }
        val title = TextView(this).apply {
            text = "Rainy"
            textSize = 32f
            setTextColor(Color.rgb(20, 48, 78))
            gravity = Gravity.CENTER_VERTICAL
        }
        val subtitle = TextView(this).apply {
            text = "Weather alerts for your area"
            textSize = 15f
            setTextColor(Color.rgb(85, 105, 125))
        }
        status = TextView(this).apply {
            text = "Tap below to check your local weather alerts."
            textSize = 15f
            setTextColor(Color.rgb(35, 55, 75))
            setPadding(0, 24, 0, 16)
        }
        val refresh = Button(this).apply {
            text = "Find my location & check alerts"
            setOnClickListener { requestLocationAndLoad() }
        }
        val heading = TextView(this).apply {
            text = "Active NOAA alerts"
            textSize = 21f
            setTextColor(Color.rgb(20, 48, 78))
            setPadding(0, 24, 0, 12)
        }
        alerts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(title)
        root.addView(subtitle)
        root.addView(status)
        root.addView(refresh)
        root.addView(heading)
        val scroll = ScrollView(this).apply { addView(alerts) }
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 22)
        }
    }

    private fun requestLocationAndLoad() {
        val fine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 11)
            status.text = "Allow location access, then tap the button again."
            return
        }
        status.text = "Getting your location…"
        try {
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val provider = when {
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> null
            }
            val last: Location? = provider?.let { manager.getLastKnownLocation(it) }
            if (last != null) {
                loadAlerts(last.latitude, last.longitude)
            } else if (provider != null) {
                manager.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        loadAlerts(location.latitude, location.longitude)
                    }
                    @Deprecated("Deprecated")
                    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                    override fun onProviderEnabled(p: String) {}
                    override fun onProviderDisabled(p: String) {}
                }, mainLooper)
            } else {
                status.text = "Location is unavailable. Turn on Location services and try again."
            }
        } catch (_: SecurityException) {
            status.text = "Location permission is needed to check nearby alerts."
        } catch (e: Exception) {
            status.text = "Could not get location: ${e.localizedMessage ?: "unknown error"}"
        }
    }

    private fun loadAlerts(lat: Double, lon: Double) {
        runOnUiThread { status.text = "Checking NOAA alerts for %.3f, %.3f…".format(lat, lon) }
        worker.execute {
            try {
                val url = URL("https://api.weather.gov/alerts/active?point=$lat,$lon")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "RainyAndroid/1.0 (weather-alert app)")
                    setRequestProperty("Accept", "application/geo+json")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val features = JSONObject(body).optJSONArray("features")
                val results = mutableListOf<Triple<String, String, String>>()
                if (features != null) {
                    for (i in 0 until features.length()) {
                        val feature = features.getJSONObject(i)
                        val props = feature.optJSONObject("properties") ?: continue
                        val id = feature.optString("id", "alert-$i")
                        val event = props.optString("event", "Weather alert")
                        val headline = props.optString("headline", "")
                        val description = props.optString("description", "")
                        results.add(Triple(id, event, if (headline.isNotBlank()) headline else description))
                    }
                }
                runOnUiThread {
                    status.text = if (results.isEmpty()) "No active NOAA alerts found for this location." else
                        "${results.size} active alert(s) found for your location."
                    alerts.removeAllViews()
                    if (results.isEmpty()) {
                        addAlertCard("No active alerts", "There are currently no active NOAA alerts for this location.")
                    } else {
                        results.forEach { (id, event, detail) ->
                            addAlertCard(event, detail)
                            if (!lastAlertIds.contains(id)) sendAlertNotification(event, detail)
                        }
                    }
                    lastAlertIds = results.map { it.first }.toMutableSet()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Could not load NOAA alerts. Check your internet connection and try again."
                    alerts.removeAllViews()
                    addAlertCard("Unable to load alerts", e.localizedMessage ?: "Please try again later.")
                }
            }
        }
    }

    private fun addAlertCard(title: String, detail: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 16)
            setBackgroundColor(Color.WHITE)
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.bottomMargin = 14
            layoutParams = params
        }
        val heading = TextView(this).apply {
            text = title
            textSize = 17f
            setTextColor(Color.rgb(20, 48, 78))
        }
        val body = TextView(this).apply {
            text = detail.take(900)
            textSize = 14f
            setTextColor(Color.rgb(70, 85, 100))
            setPadding(0, 8, 0, 0)
        }
        card.addView(heading)
        card.addView(body)
        alerts.addView(card)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Weather alerts", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Notifications for newly detected NOAA weather alerts"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun sendAlertNotification(title: String, detail: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Rainy: $title")
            .setContentText(detail.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail.take(500)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(title.hashCode(), notification)
    }
}
