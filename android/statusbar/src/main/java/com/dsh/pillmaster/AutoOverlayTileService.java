package com.dsh.pillmaster;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** 快捷设置磁贴：一键开关活动悬浮窗。 */
public final class AutoOverlayTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (AutoOverlayService.isRunning()) {
            stopService(new Intent(this, AutoOverlayService.class));
            updateSoon();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityAndCollapse(i);
            } catch (Throwable ignored) {
            }
            return;
        }
        Intent svc = new Intent(this, AutoOverlayService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
        } catch (Throwable ignored) {
        }
        updateSoon();
    }

    private void updateSoon() {
        new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
            public void run() {
                updateTile();
            }
        }, 450L);
    }

    private void updateTile() {
        try {
            Tile t = getQsTile();
            if (t == null) return;
            boolean on = AutoOverlayService.isRunning();
            t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            t.setLabel("活动悬浮窗");
            if (Build.VERSION.SDK_INT >= 29) {
                t.setSubtitle(on ? "已开启" : "已关闭");
            }
            try {
                t.setIcon(Icon.createWithResource(this, R.drawable.ic_tile_overlay));
            } catch (Throwable ignored) {
            }
            t.updateTile();
        } catch (Throwable ignored) {
        }
    }
}
