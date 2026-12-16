package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.maplibre.android.MapLibre;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/** Interactive alternative for a single shared position. No location permission is needed. */
public final class NabdhOpenMapActivity extends BaseFragment {
    private static final String STYLE = "https://tiles.openfreemap.org/styles/liberty";

    private final LatLng position;
    private MapView mapView;
    private boolean started;

    NabdhOpenMapActivity(double latitude, double longitude) {
        position = new LatLng(latitude, longitude);
    }

    @Override
    public View createView(Context context) {
        destroyMap();
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("OpenFreeMap");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        FrameLayout layout = new FrameLayout(context);
        layout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        fragmentView = layout;
        TextView status = new TextView(context);
        status.setText(NabdhStrings.get(context, R.string.NabdhOpenMapUnavailable));
        status.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        status.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        status.setGravity(android.view.Gravity.CENTER);
        status.setVisibility(View.GONE);
        try {
            MapLibre.getInstance(context);
            MapView view = new MapView(context, MapLibreMapOptions.createFromAttributes(context)
                    .camera(new CameraPosition.Builder().target(position).zoom(15).build())
                    .textureMode(true));
            mapView = view;
            view.onCreate(null);
            layout.addView(view, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            view.addOnDidFailLoadingMapListener(error -> {
                if (mapView == view) status.setVisibility(View.VISIBLE);
            });
            view.getMapAsync(map -> {
                if (mapView == view) {
                    map.setStyle(new Style.Builder().fromUri(STYLE), style -> {
                        if (mapView != view) return;
                        map.addMarker(new MarkerOptions().position(position));
                        status.setVisibility(View.GONE);
                    });
                }
            });
        } catch (RuntimeException | LinkageError error) {
            destroyMap();
            layout.removeAllViews();
            status.setVisibility(View.VISIBLE);
        }
        layout.addView(status, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                android.view.Gravity.TOP));
        return layout;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null && !started) {
            mapView.onStart();
            mapView.onResume();
            started = true;
        }
    }

    @Override
    public void onPause() {
        stopMap();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        destroyMap();
        super.onFragmentDestroy();
    }

    private void stopMap() {
        if (mapView != null && started) {
            mapView.onPause();
            mapView.onStop();
            started = false;
        }
    }

    private void destroyMap() {
        stopMap();
        if (mapView != null) {
            MapView view = mapView;
            mapView = null;
            view.onDestroy();
        }
    }
}
