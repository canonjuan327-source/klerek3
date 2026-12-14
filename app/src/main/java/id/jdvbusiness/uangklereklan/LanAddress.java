package id.jdvbusiness.uangklereklan;

import android.content.Context;
import android.net.wifi.WifiManager;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;

public final class LanAddress {
    private LanAddress() { }

    public static String findBestIpv4(Context context) {
        String wifiAddress = getWifiManagerAddress(context);
        String interfaceAddress = null;
        int bestScore = Integer.MIN_VALUE;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces != null) {
                for (NetworkInterface network : Collections.list(interfaces)) {
                    try {
                        if (!network.isUp() || network.isLoopback() || network.isVirtual()) continue;
                        String name = network.getName().toLowerCase();
                        if (name.startsWith("tun") || name.startsWith("wg") || name.startsWith("ppp")
                                || name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("dummy")) continue;
                        for (InetAddress address : Collections.list(network.getInetAddresses())) {
                            if (!(address instanceof Inet4Address) || address.isLoopbackAddress() || address.isAnyLocalAddress()) continue;
                            String ip = address.getHostAddress();
                            if (!isPrivateLan(ip)) continue;
                            int score = address.isSiteLocalAddress() ? 10 : 0;
                            if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("wifi")) score += 100;
                            else if (name.startsWith("eth")) score += 50;
                            if (score > bestScore) {
                                bestScore = score;
                                interfaceAddress = ip;
                            }
                        }
                    } catch (Exception ignored) { }
                }
            }
        } catch (Exception ignored) { }
        if (interfaceAddress != null) return interfaceAddress;
        return wifiAddress;
    }

    private static boolean isPrivateLan(String ip) {
        return ip.startsWith("10.") || ip.startsWith("192.168.")
                || ip.matches("172\\.(1[6-9]|2[0-9]|3[01])\\..*")
                || ip.startsWith("169.254.") || ip.matches("100\\.(6[4-9]|[7-9][0-9]|1[01][0-9]|12[0-7])\\..*");
    }

    @SuppressWarnings("deprecation")
    private static String getWifiManagerAddress(Context context) {
        try {
            WifiManager manager = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (manager == null) return null;
            int value = manager.getConnectionInfo().getIpAddress();
            if (value == 0) return null;
            return (value & 0xff) + "." + ((value >> 8) & 0xff) + "." + ((value >> 16) & 0xff) + "." + ((value >> 24) & 0xff);
        } catch (Exception ignored) {
            return null;
        }
    }
}
