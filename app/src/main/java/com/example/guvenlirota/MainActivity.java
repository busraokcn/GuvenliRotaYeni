package com.example.guvenlirota;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Color;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.JointType;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.gms.maps.model.RoundCap;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.maps.android.PolyUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private GoogleMap mMap;
    private boolean isScreenDimmed = false;
    private List<LatLng> currentRoutePath;
    private LatLng myCurrentLocation;
    private CardView btnSosCard;
    private FusedLocationProviderClient fusedLocationClient;

    private Polyline currentPolyline;
    private Marker startMarker;
    private Marker destMarker;

    // YENİ: Tehlikeli bölgeleri aklında tutacak hafıza listesi
    private List<LatLng> dangerZones = new ArrayList<>();

    // YENİ: Ekranda sabit duracak Bilgi Kartı
    private CardView routeInfoCard;
    private TextView tvRouteInfo;

    private static final int SMS_PERMISSION_CODE = 100;
    private static final int LOCATION_PERMISSION_CODE = 101;
    private EditText etSearch;

    private android.os.CountDownTimer sosTimer;
    private android.app.AlertDialog sosDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etSearch = findViewById(R.id.etSearch);
        routeInfoCard = findViewById(R.id.routeInfoCard);
        tvRouteInfo = findViewById(R.id.tvRouteInfo);

        ImageButton btnAra = findViewById(R.id.btnAra);
        btnAra.setOnClickListener(view -> searchLocation());

        com.google.android.material.floatingactionbutton.FloatingActionButton btnSimulate = findViewById(R.id.btnSimulate);
        btnSimulate.setOnClickListener(v -> startSimulation());

        com.google.android.material.floatingactionbutton.FloatingActionButton btnDimMode = findViewById(R.id.btnDimMode);
        btnDimMode.setOnClickListener(v -> toggleDimMode());

        com.google.android.material.floatingactionbutton.FloatingActionButton btnReport = findViewById(R.id.btnReport);
        btnReport.setOnClickListener(v -> reportDangerZone());

        btnSosCard = findViewById(R.id.btnSosCard);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        btnSosCard.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.SEND_SMS}, SMS_PERMISSION_CODE);
                } else {
                    startSosCountdown();
                }
                return true;
            }
        });
    }

    // YENİ: Tehlikeli Bölgeyi Hafızaya Alma ve Haritaya Çizme
    // YENİ: Tehlikeli Bölgeyi Hafızaya Alma ve Haritaya Karantina Çemberi Çizme
    private void reportDangerZone() {
        if (myCurrentLocation != null) {
            dangerZones.add(myCurrentLocation);

            // Koyu mor bir uyarı pini
            mMap.addMarker(new MarkerOptions()
                    .position(myCurrentLocation)
                    .title("⚠ KARANLIK / TEHLİKELİ BÖLGE")
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_MAGENTA)));

            // Etrafına 150 metrelik Kırmızı Karantina Çemberi
            mMap.addCircle(new com.google.android.gms.maps.model.CircleOptions()
                    .center(myCurrentLocation)
                    .radius(150)
                    .strokeColor(Color.RED)
                    .strokeWidth(2f)
                    .fillColor(Color.argb(50, 255, 0, 0))); // Yarı şeffaf kırmızı

            Toast.makeText(this, "Bu bölge haritada KIRMIZI karantina alanına alındı!\nRota buradan geçerse sistem alarm verecek.", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "Konumunuz henüz bulunamadı.", Toast.LENGTH_SHORT).show();
        }
    }

    private void sendSOSMessage() {
        String phoneNumber = "TELEFON_NUMARASINI_BURAYA_YAZ";
        String message = "ACİL DURUM! Lütfen bana ulaş. Konumum: https://maps.google.com/?q=39.1458,34.1639";

        try {
            SmsManager smsManager = SmsManager.getDefault();
            smsManager.sendTextMessage(phoneNumber, null, message, null, null);
            Toast.makeText(this, "SOS Mesajı Gönderildi!", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Mesaj gönderilemedi. İzinleri kontrol et.", Toast.LENGTH_SHORT).show();
            e.printStackTrace();
        }
    }

    private void toggleDimMode() {
        android.view.WindowManager.LayoutParams layoutParams = getWindow().getAttributes();

        if (isScreenDimmed) {
            layoutParams.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            Toast.makeText(this, "Gizlilik Modu Kapatıldı: Ekran Parlaklığı Normal", Toast.LENGTH_SHORT).show();
            isScreenDimmed = false;
        } else {
            layoutParams.screenBrightness = 0.1f;
            Toast.makeText(this, "Gizlilik Modu Aktif! Ekran Karartıldı.", Toast.LENGTH_SHORT).show();
            isScreenDimmed = true;
        }

        getWindow().setAttributes(layoutParams);
    }

    private void startSosCountdown() {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle("🚨 DİKKAT: SOS AKTİF!");
        builder.setMessage("Yardım çağrısı gönderiliyor...\nKalan süre: 3");
        builder.setCancelable(false);

        builder.setNegativeButton("İPTAL ET", (dialog, which) -> {
            if (sosTimer != null) sosTimer.cancel();
            Toast.makeText(MainActivity.this, "SOS İptal Edildi.", Toast.LENGTH_SHORT).show();
        });

        sosDialog = builder.create();
        sosDialog.show();

        sosTimer = new android.os.CountDownTimer(3000, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                sosDialog.setMessage("Yardım çağrısı gönderiliyor...\nKalan süre: " + (millisUntilFinished / 1000));
            }

            @Override
            public void onFinish() {
                sosDialog.dismiss();
                sendSOSMessage();
                playSiren();
            }
        }.start();
    }

    private void playSiren() {
        try {
            android.net.Uri notification = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM);
            android.media.Ringtone r = android.media.RingtoneManager.getRingtone(getApplicationContext(), notification);
            r.play();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private boolean isNightTime() {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        int hour = calendar.get(java.util.Calendar.HOUR_OF_DAY);
        return hour >= 19 || hour < 7;
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        mMap = googleMap;

        try {
            googleMap.setMapStyle(com.google.android.gms.maps.model.MapStyleOptions.loadRawResourceStyle(this, R.raw.map_style_dark));
        } catch (android.content.res.Resources.NotFoundException e) {
            e.printStackTrace();
        }

        mMap.getUiSettings().setZoomControlsEnabled(false);
        mMap.getUiSettings().setMapToolbarEnabled(false);
        mMap.getUiSettings().setCompassEnabled(false);

        // YENİ: HARİTAYA UZUN BASINCA İSTEDİĞİN YERE TEHLİKE PİNİ ATMA!
        mMap.setOnMapLongClickListener(new GoogleMap.OnMapLongClickListener() {
            @Override
            public void onMapLongClick(@NonNull LatLng latLng) {
                // Dokunduğun yeri Karantina Hafızasına ekle
                dangerZones.add(latLng);

                // Dokunduğun yere pini at
                mMap.addMarker(new MarkerOptions()
                        .position(latLng)
                        .title("⚠ KARANLIK / TEHLİKELİ BÖLGE")
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_MAGENTA)));

                // 150 Metrelik Kırmızı Çemberi Çiz
                mMap.addCircle(new com.google.android.gms.maps.model.CircleOptions()
                        .center(latLng)
                        .radius(150)
                        .strokeColor(Color.RED)
                        .strokeWidth(2f)
                        .fillColor(Color.argb(50, 255, 0, 0)));

                Toast.makeText(MainActivity.this, "Seçtiğiniz alan Karantina'ya alındı!", Toast.LENGTH_SHORT).show();

                // Eğer ekranda zaten çizili bir hedef varsa, rotayı anında güncelle ve Kırmızıya boya!
                if (!etSearch.getText().toString().isEmpty()) {
                    searchLocation();
                }
            }
        });

        getCurrentLocation();
    }

    private void getCurrentLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION_CODE);
        } else {
            mMap.setMyLocationEnabled(true);
            fusedLocationClient.getLastLocation().addOnSuccessListener(this, new OnSuccessListener<Location>() {
                @Override
                public void onSuccess(Location location) {
                    if (location != null) {
                        myCurrentLocation = new LatLng(location.getLatitude(), location.getLongitude());
                        mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(myCurrentLocation, 15f));
                        fetchRealSafePoints(myCurrentLocation, null, null);
                    }
                }
            });
        }
    }

    private void searchLocation() {
        String locationName = etSearch.getText().toString().trim();

        locationName = locationName.replace("ı", "i").replace("ş", "s").replace("ğ", "g")
                .replace("ü", "u").replace("ö", "o").replace("ç", "c")
                .replace("İ", "I").replace("Ş", "S").replace("Ğ", "G")
                .replace("Ü", "U").replace("Ö", "O").replace("Ç", "C");

        if (locationName.isEmpty()) return;

        Geocoder geocoder = new Geocoder(this);
        try {
            List<Address> addressList = geocoder.getFromLocationName(locationName, 1);

            if (addressList != null && !addressList.isEmpty()) {
                Address address = addressList.get(0);
                LatLng targetLatLng = new LatLng(address.getLatitude(), address.getLongitude());

                if (myCurrentLocation != null) {
                    mMap.clear();

                    // Harita temizlendiğinde Tehlikeli Bölgeleri (Çemberleriyle) geri çiziyoruz
                    for (LatLng dangerPoint : dangerZones) {
                        mMap.addMarker(new MarkerOptions()
                                .position(dangerPoint)
                                .title("⚠ KARANLIK / TEHLİKELİ BÖLGE")
                                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_MAGENTA)));

                        mMap.addCircle(new com.google.android.gms.maps.model.CircleOptions()
                                .center(dangerPoint)
                                .radius(150) // 150 Metre Karantina Çapı
                                .strokeColor(Color.RED)
                                .strokeWidth(2f)
                                .fillColor(Color.argb(50, 255, 0, 0))); // Yarı şeffaf kırmızı
                    }

                    fetchRealSafePoints(myCurrentLocation, null, null);
                    fetchRealSafePoints(targetLatLng, myCurrentLocation, targetLatLng);
                    mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(targetLatLng, 14f));
                }
            } else {
                Toast.makeText(this, "Hedef bulunamadı, yanına şehir ekleyerek deneyin.", Toast.LENGTH_LONG).show();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void fetchRealSafePoints(LatLng centerLocation, LatLng routeStart, LatLng routeTarget) {
        String query = "[out:json];(" +
                "nwr[\"amenity\"=\"police\"](around:1500," + centerLocation.latitude + "," + centerLocation.longitude + ");" +
                "nwr[\"amenity\"=\"hospital\"](around:1500," + centerLocation.latitude + "," + centerLocation.longitude + ");" +
                "nwr[\"amenity\"=\"pharmacy\"](around:1500," + centerLocation.latitude + "," + centerLocation.longitude + ");" +
                "nwr[\"amenity\"=\"fuel\"][\"opening_hours\"=\"24/7\"](around:1500," + centerLocation.latitude + "," + centerLocation.longitude + ");" +
                "node[\"highway\"=\"street_lamp\"](around:1500," + centerLocation.latitude + "," + centerLocation.longitude + ");" +
                ");out center;";

        String url = "https://overpass-api.de/api/interpreter?data=" + android.net.Uri.encode(query);
        RequestQueue queue = Volley.newRequestQueue(this);

        JsonObjectRequest jsonObjectRequest = new JsonObjectRequest(Request.Method.GET, url, null,
                new Response.Listener<JSONObject>() {
                    @Override
                    public void onResponse(JSONObject response) {
                        try {
                            JSONArray elements = response.getJSONArray("elements");

                            if (routeStart != null && routeTarget != null) {
                                LatLng bestSafeSpot = null;
                                double minTotalDistance = Double.MAX_VALUE;

                                for (int i = 0; i < elements.length(); i++) {
                                    JSONObject element = elements.getJSONObject(i);
                                    JSONObject tags = element.optJSONObject("tags");

                                    if (tags != null && "street_lamp".equals(tags.optString("highway"))) continue;

                                    double lat = element.has("lat") ? element.getDouble("lat") : element.optJSONObject("center").getDouble("lat");
                                    double lon = element.has("lon") ? element.getDouble("lon") : element.optJSONObject("center").getDouble("lon");
                                    LatLng spot = new LatLng(lat, lon);

                                    // YENİ: GÜVENSİZ BÖLGE KONTROLÜ (KARANTİNA)
                                    // Eğer bu potansiyel güvenli dükkan, kullanıcının işaretlediği bir tehlikeye 300 metreden yakınsa, onu anında çöpe at!
                                    boolean isTooCloseToDanger = false;
                                    for (LatLng danger : dangerZones) {
                                        float[] dDist = new float[1];
                                        android.location.Location.distanceBetween(spot.latitude, spot.longitude, danger.latitude, danger.longitude, dDist);
                                        if (dDist[0] < 300) {
                                            isTooCloseToDanger = true;
                                            break;
                                        }
                                    }
                                    // Eğer tehlikeye yakınsa, bu noktayı rota durağı olarak SEÇME
                                    if (isTooCloseToDanger) continue;

                                    float[] dist1 = new float[1];
                                    android.location.Location.distanceBetween(routeStart.latitude, routeStart.longitude, spot.latitude, spot.longitude, dist1);

                                    float[] dist2 = new float[1];
                                    android.location.Location.distanceBetween(spot.latitude, spot.longitude, routeTarget.latitude, routeTarget.longitude, dist2);

                                    double totalDetour = dist1[0] + dist2[0];
                                    if (totalDetour < minTotalDistance) {
                                        minTotalDistance = totalDetour;
                                        bestSafeSpot = spot;
                                    }
                                }
                                drawRealRoute(routeStart, routeTarget, bestSafeSpot);
                            }

                            for (int i = 0; i < elements.length(); i++) {
                                JSONObject element = elements.getJSONObject(i);
                                JSONObject tags = element.optJSONObject("tags");

                                double lat = element.has("lat") ? element.getDouble("lat") : element.optJSONObject("center").getDouble("lat");
                                double lon = element.has("lon") ? element.getDouble("lon") : element.optJSONObject("center").getDouble("lon");
                                LatLng point = new LatLng(lat, lon);

                                mMap.addCircle(new com.google.android.gms.maps.model.CircleOptions()
                                        .center(point)
                                        .radius(50)
                                        .strokeWidth(0)
                                        .fillColor(Color.argb(60, 255, 235, 59)));

                                if (tags != null && "street_lamp".equals(tags.optString("highway"))) continue;

                                String type = tags != null ? tags.optString("amenity", "Bilinmeyen") : "Bilinmeyen";
                                String name = tags != null ? tags.optString("name", "Güvenli Nokta") : "Güvenli Nokta";

                                float markerColor = BitmapDescriptorFactory.HUE_YELLOW;
                                String title = name;

                                if (type.equals("police")) {
                                    markerColor = BitmapDescriptorFactory.HUE_AZURE;
                                    title = "Polis: " + name;
                                } else if (type.equals("pharmacy")) {
                                    markerColor = BitmapDescriptorFactory.HUE_GREEN;
                                    title = "Eczane: " + name;
                                } else if (type.equals("hospital")) {
                                    markerColor = BitmapDescriptorFactory.HUE_RED;
                                    title = "Hastane: " + name;
                                } else if (type.equals("fuel")) {
                                    markerColor = BitmapDescriptorFactory.HUE_ORANGE;
                                    title = "Benzinlik: " + name;
                                }

                                mMap.addMarker(new MarkerOptions()
                                        .position(point)
                                        .title(title)
                                        .icon(BitmapDescriptorFactory.defaultMarker(markerColor)));
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    }
                }, new Response.ErrorListener() {
            @Override
            public void onErrorResponse(VolleyError error) {
                if(routeStart != null && routeTarget != null) {
                    drawRealRoute(routeStart, routeTarget, null);
                }
            }
        });

        queue.add(jsonObjectRequest);
    }

    private void drawRealRoute(LatLng startCoords, LatLng destCoords, LatLng safeWaypoint) {
        String url;

        if (isNightTime() && safeWaypoint != null) {
            url = "https://router.project-osrm.org/route/v1/driving/"
                    + startCoords.longitude + "," + startCoords.latitude + ";"
                    + safeWaypoint.longitude + "," + safeWaypoint.latitude + ";"
                    + destCoords.longitude + "," + destCoords.latitude
                    + "?overview=full&geometries=polyline";
        } else {
            url = "https://router.project-osrm.org/route/v1/driving/"
                    + startCoords.longitude + "," + startCoords.latitude + ";"
                    + destCoords.longitude + "," + destCoords.latitude
                    + "?overview=full&geometries=polyline";
        }

        RequestQueue queue = Volley.newRequestQueue(this);

        JsonObjectRequest jsonObjectRequest = new JsonObjectRequest(Request.Method.GET, url, null,
                new Response.Listener<JSONObject>() {
                    @Override
                    public void onResponse(JSONObject response) {
                        try {
                            String code = response.getString("code");

                            if (code.equals("Ok")) {
                                JSONArray routes = response.getJSONArray("routes");
                                JSONObject route = routes.getJSONObject(0);

                                double distanceMeters = route.getDouble("distance");
                                double durationSeconds = route.getDouble("duration");

                                String distStr = String.format(Locale.getDefault(), "%.1f km", distanceMeters / 1000.0);
                                int durationMins = (int) Math.round(durationSeconds / 60.0);

                                String encodedPolyline = route.getString("geometry");
                                List<LatLng> decodedPath = PolyUtil.decode(encodedPolyline);
                                currentRoutePath = decodedPath;

                                // ZEKİ ROTA TARAMASI: Çizilen rota bizim kırmızı çemberin içinden geçiyor mu?
                                boolean isRouteDangerous = false;
                                for (LatLng pathPoint : decodedPath) {
                                    for (LatLng danger : dangerZones) {
                                        float[] dist = new float[1];
                                        android.location.Location.distanceBetween(pathPoint.latitude, pathPoint.longitude, danger.latitude, danger.longitude, dist);
                                        if (dist[0] < 150) { // Çemberin yarıçapı olan 150 metrenin içine girmişse
                                            isRouteDangerous = true;
                                            break;
                                        }
                                    }
                                    if (isRouteDangerous) break;
                                }

                                // Tehlikeliyse KIRMIZI, Güvenliyse NEON MAVİ çiz!
                                int routeColor = isRouteDangerous ? Color.RED : Color.parseColor("#00E5FF");

                                PolylineOptions routeOptions = new PolylineOptions()
                                        .addAll(decodedPath)
                                        .width(20f)
                                        .color(routeColor)
                                        .startCap(new RoundCap())
                                        .endCap(new RoundCap())
                                        .jointType(JointType.ROUND)
                                        .geodesic(true);

                                if(currentPolyline != null) currentPolyline.remove();
                                if(startMarker != null) startMarker.remove();
                                if(destMarker != null) destMarker.remove();

                                currentPolyline = mMap.addPolyline(routeOptions);

                                startMarker = mMap.addMarker(new MarkerOptions()
                                        .position(decodedPath.get(0))
                                        .title("Başlangıç (Sen)")
                                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)));

                                destMarker = mMap.addMarker(new MarkerOptions()
                                        .position(decodedPath.get(decodedPath.size() - 1))
                                        .title("Varış Noktası")
                                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)));

                                // BİLGİ PANELİ GÜNCELLEMESİ (Tehlike varsa Kırmızı yazacak)
                                if (isRouteDangerous) {
                                    tvRouteInfo.setText("⚠ RİSKLİ YOL | Mesafe: " + distStr + " | Süre: " + durationMins + " dk");
                                    tvRouteInfo.setTextColor(Color.RED);
                                    Toast.makeText(MainActivity.this, "DİKKAT: En kısa rota raporladığınız tehlikeli bölgeden geçmek zorunda kalıyor!", Toast.LENGTH_LONG).show();
                                } else {
                                    tvRouteInfo.setText("Güvenli Mesafe: " + distStr + "  |  Süre: " + durationMins + " dk");
                                    tvRouteInfo.setTextColor(Color.WHITE);
                                }
                                routeInfoCard.setVisibility(View.VISIBLE);

                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    }
                }, new Response.ErrorListener() {
            @Override
            public void onErrorResponse(VolleyError error) {
                Toast.makeText(MainActivity.this, "Rota bulunamadı.", Toast.LENGTH_LONG).show();
            }
        }) {
            @Override
            public java.util.Map<String, String> getHeaders() throws com.android.volley.AuthFailureError {
                java.util.Map<String, String> headers = new java.util.HashMap<>();
                headers.put("User-Agent", "GuvenliGeceRotasiApp/1.0");
                return headers;
            }
        };

        queue.add(jsonObjectRequest);
    }

    private void startSimulation() {
        if (currentRoutePath == null || currentRoutePath.isEmpty()) {
            Toast.makeText(this, "Simülasyon için önce bir hedef aratıp rota çizmelisin!", Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, "Simülasyon Başlıyor... Yola çıkıldı!", Toast.LENGTH_SHORT).show();

        com.google.android.gms.maps.model.Marker simulationMarker = mMap.addMarker(new MarkerOptions()
                .position(currentRoutePath.get(0))
                .title("Sen")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)));

        android.os.Handler handler = new android.os.Handler();
        Runnable runnable = new Runnable() {
            int index = 0;
            @Override
            public void run() {
                if (index < currentRoutePath.size()) {
                    LatLng newPos = currentRoutePath.get(index);
                    simulationMarker.setPosition(newPos);
                    mMap.animateCamera(CameraUpdateFactory.newLatLng(newPos));
                    index++;
                    handler.postDelayed(this, 500);
                } else {
                    Toast.makeText(MainActivity.this, "Hedefe güvenle ulaştınız!", Toast.LENGTH_LONG).show();
                    simulationMarker.remove();
                }
            }
        };
        handler.post(runnable);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == SMS_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                sendSOSMessage();
            } else {
                Toast.makeText(this, "SMS izni reddedildi!", Toast.LENGTH_SHORT).show();
            }
        }

        if (requestCode == LOCATION_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                getCurrentLocation();
            } else {
                Toast.makeText(this, "Konum izni olmadan harita seni bulamaz!", Toast.LENGTH_SHORT).show();
            }
        }
    }
}