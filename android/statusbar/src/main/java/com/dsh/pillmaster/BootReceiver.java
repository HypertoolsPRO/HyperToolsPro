package com.dsh.pillmaster;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/** 开机后把配置重新下发一次，避免系统界面在 App 没打开前读不到设置。 */
public final class BootReceiver extends BroadcastReceiver {

    public void onReceive(final Context context, Intent intent) {
        if (context == null) {
            return;
        }
        try {
            final Cfg cfg = PrefStore.load(context);
            PrefStore.save(context, cfg);
            try {
                CutoutClient.push(context, cfg);
            } catch (Throwable ignored) {
            }
            try {
                Sh.run("mkdir -p /data/system 2>/dev/null; echo "
                        + (cfg.freeformEnabled ? "1" : "0")
                        + " > /data/system/dsh_freeform; chmod 644 /data/system/dsh_freeform");
            } catch (Throwable ignored) {
            }
            Xlog.i("boot", "开机配置已下发");
        } catch (Throwable t) {
            Xlog.e("boot", "开机下发失败", t);
        }
        // 系统界面可能还没完全起来，隔几秒再补一次
        final Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(new Runnable() {
            public void run() {
                try {
                    PrefStore.save(context, PrefStore.load(context));
                } catch (Throwable ignored) {
                }
            }
        }, 6000L);
        h.postDelayed(new Runnable() {
            public void run() {
                try {
                    PrefStore.save(context, PrefStore.load(context));
                } catch (Throwable ignored) {
                }
            }
        }, 20000L);
    }
}
