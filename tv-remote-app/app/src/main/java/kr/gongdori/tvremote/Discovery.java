package kr.gongdori.tvremote;

import android.content.Context;
import android.net.wifi.WifiManager;

import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 집 와이파이에서 삼성·LG TV를 찾아요. 먼저 "TV 있어요?" 하고 묻고, 대답이 없으면 주소를 하나씩 두드려 봐요. */
final class Discovery {
    static final String LG = "lg", SAMSUNG = "samsung";

    static final class Found {
        final String ip;
        final String name;
        final String brand;

        Found(String ip, String name, String brand) {
            this.ip = ip;
            this.name = name;
            this.brand = brand;
        }
    }

    private Discovery() {
    }

    /** 다른 스레드에서 불러야 해요. 몇 초 걸려요. */
    static List<Found> find(Context c) {
        Map<String, Found> found = new LinkedHashMap<>();
        ssdp(c, found);
        if (found.isEmpty()) scan(found);
        return new ArrayList<>(found.values());
    }

    /** 주소 하나가 어느 회사 TV인지 알아봐요. 모르면 null */
    static Found probe(String ip) {
        org.json.JSONObject si = SamsungTv.info(ip, 1500);
        if (si != null) return new Found(ip, SamsungTv.nameOf(si), SAMSUNG);
        if (open(ip, 3001, 1200) || open(ip, 3000, 1200)) return new Found(ip, "LG TV", LG);
        return null;
    }

    private static void ssdp(Context c, Map<String, Found> found) {
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = null;
        DatagramSocket sock = null;
        try {
            if (wm != null) {
                lock = wm.createMulticastLock("tvremote");
                lock.setReferenceCounted(false);
                lock.acquire();
            }
            sock = new DatagramSocket();
            sock.setSoTimeout(600);
            InetAddress group = InetAddress.getByName("239.255.255.250");
            String[] targets = {"urn:samsung.com:device:RemoteControlReceiver:1",
                    "urn:lge-com:service:webos-second-screen:1", "urn:dial-multiscreen-org:service:dial:1"};
            for (int round = 0; round < 2; round++) {
                for (String st : targets) {
                    String q = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: "
                            + st + "\r\n\r\n";
                    byte[] b = q.getBytes(StandardCharsets.US_ASCII);
                    sock.send(new DatagramPacket(b, b.length, group, 1900));
                }
            }
            long end = System.currentTimeMillis() + 3000;
            byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    sock.receive(p);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                String t = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                String low = t.toLowerCase();
                String ip = p.getAddress().getHostAddress();
                if (found.containsKey(ip)) continue;
                if (low.contains("samsung") || low.contains("tizen")) {
                    org.json.JSONObject si = SamsungTv.info(ip, 1500);
                    if (si != null) found.put(ip, new Found(ip, SamsungTv.nameOf(si), SAMSUNG));
                    continue;
                }
                if (!(low.contains("webos") || low.contains("lge") || low.contains("lg electronics"))) continue;
                String name = "LG TV";
                Matcher m = Pattern.compile("(?im)^location:\\s*(\\S+)").matcher(t);
                if (m.find()) {
                    String n = friendlyName(m.group(1));
                    if (!n.isEmpty()) name = n;
                }
                found.put(ip, new Found(ip, name, LG));
            }
        } catch (Exception ignored) {
        } finally {
            if (sock != null) sock.close();
            if (lock != null && lock.isHeld()) lock.release();
        }
    }

    private static String friendlyName(String location) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(location).openConnection();
            h.setConnectTimeout(1500);
            h.setReadTimeout(1500);
            InputStream in = h.getInputStream();
            byte[] b = new byte[16384];
            int n, off = 0;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            in.close();
            h.disconnect();
            Matcher m = Pattern.compile("<friendlyName>([^<]+)</friendlyName>").matcher(new String(b, 0, off, StandardCharsets.UTF_8));
            return m.find() ? m.group(1).trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    /** 폰의 와이파이 주소 (없으면 빈 글자) */
    static String myIp() {
        String any = "";
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (!(ia.getAddress() instanceof Inet4Address)) continue;
                    String a = ia.getAddress().getHostAddress();
                    if (ni.getName().startsWith("wlan")) return a;
                    if (any.isEmpty() && a.startsWith("192.168.")) any = a;
                }
            }
        } catch (Exception ignored) {
        }
        return any;
    }

    /** 내 폰 주소 (예: 192.168.0.23) 와 같은 동네 주소 254개를 3000번 문으로 두드려 봐요. */
    private static void scan(final Map<String, Found> found) {
        String base = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (!(ia.getAddress() instanceof Inet4Address)) continue;
                    String a = ia.getAddress().getHostAddress();
                    if (a.startsWith("192.168.") || a.startsWith("10.") || a.matches("172\\.(1[6-9]|2\\d|3[01])\\..*")) {
                        base = a.substring(0, a.lastIndexOf('.') + 1);
                        if (ni.getName().startsWith("wlan")) break;
                    }
                }
                if (base != null && ni.getName().startsWith("wlan")) break;
            }
        } catch (Exception ignored) {
        }
        if (base == null) return;
        final String b = base;
        final List<Found> hits = Collections.synchronizedList(new ArrayList<Found>());
        ExecutorService ex = Executors.newFixedThreadPool(48);
        for (int i = 1; i < 255; i++) {
            final String ip = b + i;
            ex.execute(new Runnable() {
                @Override
                public void run() {
                    if (open(ip, 8001, 500)) {
                        org.json.JSONObject si = SamsungTv.info(ip, 2000);
                        if (si != null) hits.add(new Found(ip, SamsungTv.nameOf(si), SAMSUNG));
                    } else if (open(ip, 3000, 500) || open(ip, 3001, 500)) {
                        hits.add(new Found(ip, "LG TV (" + ip + ")", LG));
                    }
                }
            });
        }
        ex.shutdown();
        try {
            ex.awaitTermination(12, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
        for (Found f : hits) found.put(f.ip, f);
    }

    private static boolean open(String ip, int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** TV 켜기 신호(매직 패킷). TV 설정에서 '모바일로 TV 켜기'가 켜져 있어야 해요. */
    static void wake(String ip, String... macs) {
        for (String mac : macs) {
            if (mac == null || mac.replaceAll("[^0-9A-Fa-f]", "").length() != 12) continue;
            String hex = mac.replaceAll("[^0-9A-Fa-f]", "");
            byte[] p = new byte[102];
            for (int i = 0; i < 6; i++) p[i] = (byte) 0xFF;
            for (int r = 0; r < 16; r++) {
                for (int i = 0; i < 6; i++) {
                    p[6 + r * 6 + i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                }
            }
            try (DatagramSocket s = new DatagramSocket()) {
                s.setBroadcast(true);
                List<String> to = new ArrayList<>();
                to.add("255.255.255.255");
                if (ip != null && ip.contains(".")) {
                    to.add(ip.substring(0, ip.lastIndexOf('.') + 1) + "255");
                    to.add(ip);
                }
                for (int k = 0; k < 3; k++) {
                    for (String t : to) {
                        InetAddress a = InetAddress.getByName(t);
                        s.send(new DatagramPacket(p, p.length, a, 9));
                        s.send(new DatagramPacket(p, p.length, a, 7));
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }
}
