package kr.gongdori.tvremote;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Base64;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * 아주 작은 웹소켓 연결. TV와 같은 와이파이 안에서만 써요.
 * TV는 스스로 만든 인증서를 쓰기 때문에 wss 연결에서 인증서 검사를 하지 않아요.
 * (집 안 TV 주소로만 연결하고, 밖의 인터넷 주소로는 이 클래스를 쓰지 않아요.)
 */
final class WebSocket {
    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private final SecureRandom rnd = new SecureRandom();
    private boolean closed;

    private WebSocket(Socket s, InputStream in, OutputStream out) {
        this.socket = s;
        this.in = in;
        this.out = out;
    }

    static WebSocket connect(String url, int timeoutMs) throws IOException {
        URI u = URI.create(url);
        boolean secure = "wss".equalsIgnoreCase(u.getScheme());
        String host = u.getHost();
        int port = u.getPort() > 0 ? u.getPort() : secure ? 443 : 80;
        String path = (u.getRawPath() == null || u.getRawPath().isEmpty()) ? "/" : u.getRawPath();
        if (u.getRawQuery() != null) path += "?" + u.getRawQuery();

        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), timeoutMs);
        s.setSoTimeout(timeoutMs);
        s.setTcpNoDelay(true);
        try {
            if (secure) {
                SSLContext ctx;
                try {
                    ctx = SSLContext.getInstance("TLS");
                    ctx.init(null, new TrustManager[]{new TrustAll()}, new SecureRandom());
                } catch (java.security.GeneralSecurityException e) {
                    throw new IOException("보안 연결을 준비하지 못했어요", e);
                }
                SSLSocket ss = (SSLSocket) ctx.getSocketFactory().createSocket(s, host, port, true);
                ss.setSoTimeout(timeoutMs);
                ss.startHandshake();
                s = ss;
            }
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            byte[] k = new byte[16];
            new SecureRandom().nextBytes(k);
            String key = Base64.getEncoder().encodeToString(k);
            String req = "GET " + path + " HTTP/1.1\r\n"
                    + "Host: " + host + ":" + port + "\r\n"
                    + "Upgrade: websocket\r\n"
                    + "Connection: Upgrade\r\n"
                    + "Sec-WebSocket-Key: " + key + "\r\n"
                    + "Sec-WebSocket-Version: 13\r\n"
                    + "\r\n";
            out.write(req.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String head = readHead(in);
            String first = head.split("\r\n", 2)[0];
            if (!first.contains(" 101")) throw new IOException("웹소켓 연결 거절: " + first);
            return new WebSocket(s, in, out);
        } catch (IOException e) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int state = 0;
        while (state < 4) {
            int c = in.read();
            if (c < 0) throw new IOException("연결이 끊겼어요");
            b.write(c);
            if (b.size() > 16384) throw new IOException("응답이 너무 길어요");
            if ((state == 0 || state == 2) && c == '\r') state++;
            else if ((state == 1 || state == 3) && c == '\n') state++;
            else state = c == '\r' ? 1 : 0;
        }
        return b.toString("ISO-8859-1");
    }

    synchronized void send(String text) throws IOException {
        sendFrame(0x1, text.getBytes(StandardCharsets.UTF_8));
    }

    private synchronized void sendFrame(int opcode, byte[] data) throws IOException {
        ByteArrayOutputStream f = new ByteArrayOutputStream(data.length + 14);
        f.write(0x80 | opcode);
        int n = data.length;
        if (n < 126) {
            f.write(0x80 | n);
        } else if (n < 65536) {
            f.write(0x80 | 126);
            f.write(n >>> 8);
            f.write(n & 0xFF);
        } else {
            f.write(0x80 | 127);
            for (int i = 7; i >= 0; i--) f.write((int) (((long) n >>> (8 * i)) & 0xFF));
        }
        byte[] mask = new byte[4];
        rnd.nextBytes(mask);
        f.write(mask, 0, 4);
        for (int i = 0; i < n; i++) f.write(data[i] ^ mask[i & 3]);
        out.write(f.toByteArray());
        out.flush();
    }

    /** 글 메시지 하나를 기다려요. 시간이 지나면 null. */
    String receive(int timeoutMs) throws IOException {
        socket.setSoTimeout(Math.max(1, timeoutMs));
        ByteArrayOutputStream msg = new ByteArrayOutputStream();
        try {
            while (true) {
                int b0 = readByte();
                int b1 = readByte();
                boolean fin = (b0 & 0x80) != 0;
                int op = b0 & 0x0F;
                long len = b1 & 0x7F;
                if (len == 126) len = (readByte() << 8) | readByte();
                else if (len == 127) {
                    len = 0;
                    for (int i = 0; i < 8; i++) len = (len << 8) | readByte();
                }
                if (len > 8 * 1024 * 1024) throw new IOException("메시지가 너무 커요");
                byte[] mask = null;
                if ((b1 & 0x80) != 0) {
                    mask = new byte[4];
                    readFully(mask);
                }
                byte[] data = new byte[(int) len];
                readFully(data);
                if (mask != null) for (int i = 0; i < data.length; i++) data[i] ^= mask[i & 3];
                if (op == 0x8) {
                    closed = true;
                    throw new IOException("TV가 연결을 닫았어요");
                } else if (op == 0x9) {
                    sendFrame(0xA, data);
                } else if (op == 0xA) {
                    // 대답 신호, 무시해요
                } else {
                    msg.write(data, 0, data.length);
                    if (fin) return msg.toString("UTF-8");
                }
            }
        } catch (SocketTimeoutException e) {
            if (msg.size() > 0) throw new IOException("메시지를 다 받지 못했어요");
            return null;
        }
    }

    private int readByte() throws IOException {
        int c = in.read();
        if (c < 0) {
            closed = true;
            throw new IOException("연결이 끊겼어요");
        }
        return c;
    }

    private void readFully(byte[] b) throws IOException {
        int off = 0;
        while (off < b.length) {
            int n = in.read(b, off, b.length - off);
            if (n < 0) {
                closed = true;
                throw new IOException("연결이 끊겼어요");
            }
            off += n;
        }
    }

    boolean isOpen() {
        return !closed && !socket.isClosed();
    }

    void close() {
        closed = true;
        try {
            sendFrame(0x8, new byte[]{0x03, (byte) 0xE8});
        } catch (Exception ignored) {
        }
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private static final class TrustAll implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] c, String a) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] c, String a) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
