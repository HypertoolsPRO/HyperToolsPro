package com.dsh.pillmaster;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

/** 注入进程 ↔ 设置页：配置下发与自检回执。 */
final class Bridge {

    private Bridge() {
    }

    static void register(final Context context) {
        BroadcastReceiver rx = new BroadcastReceiver() {
            public void onReceive(Context ctx, Intent intent) {
                try {
                    if (intent == null || intent.getAction() == null) {
                        return;
                    }
                    String action = intent.getAction();
                    if (PrefStore.ACTION_CONFIG.equals(action)) {
                        Core.applyCfg(Cfg.fromIntent(intent, Core.cfg));
                    } else if (PrefStore.ACTION_ISLAND_REFRESH.equals(action)) {
                    } else if (PrefStore.ACTION_CLEAR.equals(action)) {
                        Xlog.clear();
                    } else if (android.content.Intent.ACTION_USER_UNLOCKED.equals(action)) {
                        Core.reloadNow();
                    } else if (PrefStore.ACTION_CHARGE_DEMO.equals(action)) {
                        CircularBridge.playChargeDemo();
                        HyperBarEngine.playChargeDemo();
                    } else if (PrefStore.ACTION_HYPERBAR_CONFIG.equals(action)) {
                        String json = intent.getStringExtra("config");
                        if (json != null) HyperBarEngine.applyConfigJson(json);
                    } else if (PrefStore.ACTION_PING.equals(action)) {
                        Intent pong = new Intent(PrefStore.ACTION_PONG);
                        pong.putExtra("status", Core.statusText());
                        pong.putExtra("pkg", Core.selfPkg);
                        ctx.sendBroadcast(pong);
                    }
                } catch (Throwable t) {
                    Xlog.e("bridge", "onReceive", t);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(PrefStore.ACTION_CONFIG);
        filter.addAction(PrefStore.ACTION_PING);
        filter.addAction(PrefStore.ACTION_CLEAR);
        filter.addAction(PrefStore.ACTION_ISLAND_REFRESH);
        filter.addAction(PrefStore.ACTION_CHARGE_DEMO);
        filter.addAction(PrefStore.ACTION_HYPERBAR_CONFIG);
        filter.addAction(android.content.Intent.ACTION_USER_UNLOCKED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(rx, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(rx, filter);
            }
            Xlog.i("bridge", "配置通道就绪");
        } catch (Throwable t) {
            Xlog.e("bridge", "registerReceiver 失败", t);
        }
    }
}
