package com.bernaferrari.quietguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Process;
import android.os.SystemClock;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

// The separate test APK process cannot use Kotlin dependencies packaged in the target APK.
public final class ProbeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        int port = intent.getIntExtra("port", 0);
        boolean expectVpn = intent.getBooleanExtra("vpn", false);
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        PendingResult pending = goAsync();
        new Thread(() -> {
            try (Socket socket = new Socket()) {
                // establish() can return before Android switches this UID's default network.
                long deadline = SystemClock.elapsedRealtime() + 15000;
                while (true) {
                    NetworkCapabilities caps = connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
                    if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == expectVpn) break;
                    if (SystemClock.elapsedRealtime() >= deadline) {
                        pending.setResultCode(-2);
                        return;
                    }
                    SystemClock.sleep(100);
                }
                socket.setSoTimeout(5000);
                socket.connect(new InetSocketAddress("10.0.2.2", port), 5000);
                socket.getOutputStream().write(42);
                pending.setResultCode(socket.getInputStream().read() == 42 ? 1 : -1);
            } catch (IOException failure) {
                pending.setResultCode(0);
            } finally {
                pending.setResultData(Integer.toString(Process.myUid()));
                pending.finish();
            }
        }).start();
    }
}
