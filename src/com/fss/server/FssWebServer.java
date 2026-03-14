package com.fss.server;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsParameters;
import com.fss.core.Config;

import java.io.IOException;
import java.io.FileInputStream;
import java.net.InetSocketAddress;
import java.security.KeyStore;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

public class FssWebServer {
    private HttpServer server;

    public void start() throws IOException {
        String protocol = "http://";
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            char[] password = "fss_secure".toCharArray();
            KeyStore ks = KeyStore.getInstance("JKS");
            FileInputStream fis = new FileInputStream("fss.keystore");
            ks.load(fis, password);
            
            KeyManagerFactory kmf = KeyManagerFactory.getInstance("SunX509");
            kmf.init(ks, password);
            
            TrustManagerFactory tmf = TrustManagerFactory.getInstance("SunX509");
            tmf.init(ks);
            
            sslContext.init(kmf.getKeyManagers(), tmf.getTrustManagers(), null);
            
            HttpsServer httpsServer = HttpsServer.create(new InetSocketAddress(Config.PORT), 0);
            httpsServer.setHttpsConfigurator(new HttpsConfigurator(sslContext) {
                public void configure(HttpsParameters params) {
                    try {
                        SSLContext c = getSSLContext();
                        params.setSSLParameters(c.getDefaultSSLParameters());
                    } catch (Exception ex) {
                        System.out.println("Failed to configure HTTPS");
                    }
                }
            });
            server = httpsServer;
            protocol = "https://";
            System.out.println("\u001B[32m[+] FSS Secure (HTTPS) layer enabled!\u001B[0m");
        } catch (Exception e) {
            System.out.println("\u001B[33m[!] SSL keystore not loaded. Falling back to HTTP.\u001B[0m");
            server = HttpServer.create(new InetSocketAddress(Config.PORT), 0);
        }

        // Serve Static HTML/CSS/JS UI
        server.createContext("/", new Handlers.UIHandler());

        // API routes
        server.createContext("/api/auth", new Handlers.AuthHandler());
        server.createContext("/api/list", new Handlers.ListHandler());
        server.createContext("/api/download", new Handlers.DownloadHandler());
        server.createContext("/api/downloadZip", new Handlers.DownloadZipHandler());
        server.createContext("/api/thumbnail", new Handlers.ThumbnailHandler());
        server.createContext("/api/action", new Handlers.FileActionHandler());
        server.createContext("/api/upload", new Handlers.UploadHandler());
        server.createContext("/api/events", new Handlers.EventsHandler());

        // Executor
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();

        System.out.println("\u001B[32m[+] FSS Web Server started!\u001B[0m");
        System.out.println("\u001B[36mAccess the web interface at:\u001B[0m");
        System.out.println("Local:  " + protocol + "localhost:" + Config.PORT);
        
        String mobileUrl = protocol + getLocalIP() + ":" + Config.PORT;
        System.out.println("Mobile: " + mobileUrl);
        System.out.println("\n\u001B[33mScan to Connect:\u001B[0m");
        printQRCode(mobileUrl);
    }

    private void printQRCode(String url) {
        try {
            ProcessBuilder pb;
            if (new java.io.File("qr_gen.exe").exists()) {
                pb = new ProcessBuilder("qr_gen.exe", url);
            } else {
                pb = new ProcessBuilder("python", "qr_gen.py", url);
            }
            pb.environment().put("PYTHONIOENCODING", "utf-8"); // Force Python to output UTF-8
            pb.redirectErrorStream(true);
            Process p = pb.start();
            
            // Explicitly read the Python output stream as UTF-8, instead of Windows default cp1252
            java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(p.getInputStream(), "UTF-8")
            );
            
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println(line);
            }
            p.waitFor();
        } catch (Exception e) {
            System.out.println("\u001B[31m[!] QR Code generator failed: " + e.getMessage() + "\u001B[0m");
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            System.out.println("\u001B[31m[-] Web Server stopped.\u001B[0m");
        }
    }

    private String getLocalIP() {
        try {
            java.util.Enumeration<java.net.NetworkInterface> interfaces = java.net.NetworkInterface
                    .getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                java.net.NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual())
                    continue;
                java.util.Enumeration<java.net.InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    java.net.InetAddress addr = addrs.nextElement();
                    if (addr instanceof java.net.Inet4Address)
                        return addr.getHostAddress();
                }
            }
            return java.net.InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            return "127.0.0.1";
        }
    }
}
