package com.fss.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.fss.core.Config;
import com.fss.core.Security;

import java.io.*;
import java.nio.file.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.awt.Image;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class Handlers {
    
    // Live Socket Connections for SSE Broadcasting
    public static final Set<OutputStream> activeClients = ConcurrentHashMap.newKeySet();
    
    public static void broadcastRefresh() {
        for (OutputStream os : activeClients) {
            try {
                os.write("data: refresh\n\n".getBytes());
                os.flush();
            } catch (Exception e) {
                activeClients.remove(os);
            }
        }
    }

    // ---------------- AUTHENTICATION ----------------
    public static class AuthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
            
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStream is = exchange.getRequestBody();
                String body = new String(is.readAllBytes());
                String pwd = "";
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"password\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
                if (m.find()) {
                    pwd = m.group(1);
                } else if (body.startsWith("password=")) {
                    pwd = body.substring(9);
                }

                String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
                String[] authData = Security.authenticate(pwd, ip);

                if (authData != null) {
                    String response = "{\"success\":true, \"token\":\"" + authData[0] + "\", \"role\":\"" + authData[1] + "\"}";
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                    exchange.sendResponseHeaders(200, response.length());
                    OutputStream os = exchange.getResponseBody();
                    os.write(response.getBytes());
                    os.close();
                } else {
                    String response = "{\"success\":false, \"message\":\"Invalid password\"}";
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                    exchange.sendResponseHeaders(401, response.length());
                    OutputStream os = exchange.getResponseBody();
                    os.write(response.getBytes());
                    os.close();
                }
            }
        }
    }

    // ---------------- LIST DIRECTORY ----------------
    public static class ListHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
            if (!isAuthenticated(exchange)) return;

            String query = exchange.getRequestURI().getQuery();
            String reqDir = "";
            if (query != null && query.startsWith("dir=")) {
                String val = query.substring(4);
                // Handle multiple parameters gracefully
                if (val.contains("&")) val = val.substring(0, val.indexOf("&"));
                reqDir = java.net.URLDecoder.decode(val, "UTF-8");
            }
            
            File dir = new File(Config.SHARED_DIRECTORY, reqDir);
            String rootPath = new File(Config.SHARED_DIRECTORY).getCanonicalPath();
            
            if (!dir.getCanonicalPath().startsWith(rootPath)) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }

            StringBuilder json = new StringBuilder("[");
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (int i = 0; i < files.length; i++) {
                        File f = files[i];
                        json.append(String.format("{\"name\":\"%s\", \"isDirectory\":%b, \"size\":%d}",
                            f.getName().replace("\"", "\\\""),
                            f.isDirectory(),
                            f.length()
                        ));
                        if (i < files.length - 1) json.append(",");
                    }
                }
            }
            json.append("]");

            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            exchange.sendResponseHeaders(200, json.toString().getBytes("UTF-8").length);
            OutputStream os = exchange.getResponseBody();
            os.write(json.toString().getBytes("UTF-8"));
            os.close();
        }
    }

    // ---------------- DOWNLOAD FILE ----------------
    public static class DownloadHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
             if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
             if (!isAuthenticated(exchange)) return;

             String query = exchange.getRequestURI().getQuery();
             String filename = null;
             if (query != null && query.contains("file=")) {
                 String[] params = query.split("&");
                 for (String p : params) {
                     if (p.startsWith("file=")) {
                         filename = java.net.URLDecoder.decode(p.substring(5), "UTF-8");
                     }
                 }
             }

             if (filename == null) {
                 exchange.sendResponseHeaders(400, -1);
                 return;
             }

             File file = new File(Config.SHARED_DIRECTORY, filename);
             if (!file.getCanonicalPath().startsWith(new File(Config.SHARED_DIRECTORY).getCanonicalPath())) {
                 exchange.sendResponseHeaders(403, -1);
                 return;
             }
             if (!file.exists() || file.isDirectory()) {
                 exchange.sendResponseHeaders(404, -1);
                 return;
             }

             String mimeType = "application/octet-stream";
             String disposition = "attachment";
             String lowerName = file.getName().toLowerCase();
             
             if (lowerName.endsWith(".mp4")) mimeType = "video/mp4";
             else if (lowerName.endsWith(".webm")) mimeType = "video/webm";
             else if (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) mimeType = "image/jpeg";
             else if (lowerName.endsWith(".png")) mimeType = "image/png";
             else if (lowerName.endsWith(".gif")) mimeType = "image/gif";
             
             if (!mimeType.equals("application/octet-stream")) {
                 disposition = "inline"; // Allow browsers to stream/view natively in modals
             }
             
             exchange.getResponseHeaders().set("Content-Type", mimeType);
             exchange.getResponseHeaders().set("Content-Disposition", disposition + "; filename=\"" + file.getName() + "\"");
             exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
             
             // Check for Resumable Range request
             exchange.getResponseHeaders().set("Accept-Ranges", "bytes");
             String rangeHeader = exchange.getRequestHeaders().getFirst("Range");
             
             long length = file.length();
             long start = 0;
             long end = length - 1;
             
             if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                 String[] ranges = rangeHeader.substring(6).split("-");
                 try {
                     start = Long.parseLong(ranges[0]);
                     if (ranges.length > 1 && !ranges[1].isEmpty()) {
                         end = Long.parseLong(ranges[1]);
                     }
                 } catch (NumberFormatException ignored) {}
                 
                 exchange.getResponseHeaders().set("Content-Range", "bytes " + start + "-" + end + "/" + length);
                 exchange.sendResponseHeaders(206, end - start + 1); // 206 Partial Content
             } else {
                 exchange.sendResponseHeaders(200, length); // 200 OK
             }
             
             // Optimized Zero-Copy NIO File Download Architecture
             try (FileInputStream fis = new FileInputStream(file);
                  java.nio.channels.FileChannel fileChannel = fis.getChannel();
                  java.nio.channels.WritableByteChannel outChannel = java.nio.channels.Channels.newChannel(exchange.getResponseBody())) {
                 
                 long position = start;
                 long remaining = end - start + 1;
                 // Transfer in 10MB chunks for smooth network buffering without memory saturation
                 long chunk = 10 * 1024 * 1024;
                 
                 while (remaining > 0) {
                     long bytesToTransfer = Math.min(chunk, remaining);
                     long transferred = fileChannel.transferTo(position, bytesToTransfer, outChannel);
                     position += transferred;
                     remaining -= transferred;
                 }
             } catch (IOException ignored) {
                 // Ignore broken pipes when media streaming cancels
             }
        }
    }

    // ---------------- ZIP DIRECTORY ----------------
    public static class DownloadZipHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
             if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
             if (!isAuthenticated(exchange)) return;
             
             String query = exchange.getRequestURI().getQuery();
             String dirName = "";
             if (query != null && query.contains("dir=")) {
                 String[] params = query.split("&");
                 for (String p : params) {
                     if (p.startsWith("dir=")) {
                         dirName = java.net.URLDecoder.decode(p.substring(4), "UTF-8");
                     }
                 }
             }

             File dir = new File(Config.SHARED_DIRECTORY, dirName);
             if (!dir.getCanonicalPath().startsWith(new File(Config.SHARED_DIRECTORY).getCanonicalPath()) || !dir.isDirectory()) {
                 exchange.sendResponseHeaders(403, -1);
                 return;
             }

             exchange.getResponseHeaders().set("Content-Type", "application/zip");
             exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + dir.getName().replace("\"", "") + ".zip\"");
             exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
             exchange.sendResponseHeaders(200, 0); // Chunked response

             try (ZipOutputStream zos = new ZipOutputStream(exchange.getResponseBody())) {
                 zipFolder(dir, dir.getName(), zos);
             } catch (Exception ignored) {}
        }

        private void zipFolder(File folder, String parentFolder, ZipOutputStream zos) throws IOException {
            for (File file : folder.listFiles()) {
                if (file.isDirectory()) {
                    zipFolder(file, parentFolder + "/" + file.getName(), zos);
                    continue;
                }
                zos.putNextEntry(new ZipEntry(parentFolder + "/" + file.getName()));
                try (FileInputStream fis = new FileInputStream(file)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = fis.read(buffer)) != -1) {
                        zos.write(buffer, 0, count);
                    }
                }
                zos.closeEntry();
            }
        }
    }

    // ---------------- UPLOAD FILE ----------------
    public static class UploadHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
            if (!isAuthenticated(exchange)) return;
            if (!isAdmin(exchange)) return;
            
            if ("POST".equals(exchange.getRequestMethod())) {
                String filename = exchange.getRequestHeaders().getFirst("X-File-Name");
                String destPath = exchange.getRequestHeaders().getFirst("X-Directory");
                
                String chunkIdxStr = exchange.getRequestHeaders().getFirst("X-Chunk-Index");
                String chunkTotalStr = exchange.getRequestHeaders().getFirst("X-Chunk-Total");

                if (filename == null || filename.isEmpty()) {
                    filename = "uploaded_file_" + System.currentTimeMillis();
                }
                filename = java.net.URLDecoder.decode(filename, "UTF-8");
                if (destPath == null) destPath = "";
                destPath = java.net.URLDecoder.decode(destPath, "UTF-8");

                File targetDir = new File(Config.SHARED_DIRECTORY, destPath);
                String rootPath = new File(Config.SHARED_DIRECTORY).getCanonicalPath();
                
                if (!targetDir.getCanonicalPath().startsWith(rootPath)) {
                    exchange.sendResponseHeaders(403, -1);
                    return;
                }
                if (!targetDir.exists()) targetDir.mkdirs();
                
                File target = new File(targetDir, filename);
                
                boolean append = false;
                if (chunkIdxStr != null && chunkTotalStr != null) {
                    int chunkIdx = Integer.parseInt(chunkIdxStr);
                    append = chunkIdx > 0;
                }

                // Native stream buffering to disk (either overwrite or append)
                try (InputStream is = exchange.getRequestBody();
                     OutputStream fout = new java.io.FileOutputStream(target, append)) {
                     byte[] buffer = new byte[8192];
                     int read;
                     while ((read = is.read(buffer)) != -1) {
                         fout.write(buffer, 0, read);
                     }
                }
                
                // Only broadcast refresh when the VERY last chunk has completed
                if (chunkIdxStr == null || Integer.parseInt(chunkIdxStr) == Integer.parseInt(chunkTotalStr) - 1) {
                    System.out.println("File uploaded: " + filename + " to " + targetDir.getAbsolutePath());
                    broadcastRefresh(); // Instantly update all connected clients
                }
                
                String response = "{\"success\":true}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                exchange.sendResponseHeaders(200, response.length());
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();
            }
        }
    }

    // ---------------- LIVE EVENTS STREAMS ----------------
    public static class EventsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
            if (!isAuthenticated(exchange)) return;
            
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.getResponseHeaders().set("Connection", "keep-alive");
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            exchange.sendResponseHeaders(200, 0); // Chunked
            
            OutputStream os = exchange.getResponseBody();
            activeClients.add(os);
            
            while (true) {
                try {
                    Thread.sleep(5000);
                    os.write(":\n\n".getBytes()); // Keep-alive ping
                    os.flush();
                } catch (Exception e) {
                    activeClients.remove(os);
                    break;
                }
            }
        }
    }

    // ---------------- STATIC UI FILES ----------------
    public static class UIHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/") || path.equals("/index.html")) path = "/index.html";
            else if (path.equals("/style.css")) path = "/style.css";
            else if (path.equals("/app.js")) path = "/app.js";
            else {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            File publicDir = new File("public"); 
            File file = new File(publicDir, path);

            if (!file.exists()) {
                String response = "UI missing: " + file.getAbsolutePath();
                exchange.sendResponseHeaders(404, response.length());
                exchange.getResponseBody().write(response.getBytes());
                exchange.getResponseBody().close();
                return;
            }

            if (path.endsWith(".html")) exchange.getResponseHeaders().set("Content-Type", "text/html");
            else if (path.endsWith(".css")) exchange.getResponseHeaders().set("Content-Type", "text/css");
            else if (path.endsWith(".js")) exchange.getResponseHeaders().set("Content-Type", "application/javascript");

            byte[] bytes = Files.readAllBytes(file.toPath());
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.getResponseBody().close();
        }
    }

    // ---------------- UTILS ----------------
    private static boolean isAuthenticated(HttpExchange exchange) throws IOException {
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
        
        String token = null;
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            token = authHeader.substring(7);
        } else {
            String query = exchange.getRequestURI().getQuery();
            if (query != null && query.contains("token=")) {
                String[] params = query.split("&");
                for (String p : params) {
                    if (p.startsWith("token=")) token = p.substring(6);
                }
            }
        }
        
        if (Security.validateToken(token, ip)) {
            return true;
        }
        
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(401, -1);
        return false;
    }
    
    private static boolean isAdmin(HttpExchange exchange) throws IOException {
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        String token = null;
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            token = authHeader.substring(7);
        } else {
            String query = exchange.getRequestURI().getQuery();
            if (query != null && query.contains("token=")) {
                String[] params = query.split("&");
                for (String p : params) {
                    if (p.startsWith("token=")) token = p.substring(6);
                }
            }
        }
        
        if (Security.isAdmin(token)) {
            return true;
        }
        
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(403, -1); // 403 Forbidden for insufficient permissions
        return false;
    }

    // ---------------- THUMBNAILS ----------------
    public static class ThumbnailHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
             if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
             if (!isAuthenticated(exchange)) return;

             String query = exchange.getRequestURI().getQuery();
             String filename = null;
             if (query != null && query.contains("file=")) {
                 String[] params = query.split("&");
                 for (String p : params) {
                     if (p.startsWith("file=")) filename = java.net.URLDecoder.decode(p.substring(5), "UTF-8");
                 }
             }

             if (filename == null) {
                 exchange.sendResponseHeaders(400, -1);
                 return;
             }

             File file = new File(Config.SHARED_DIRECTORY, filename);
             if (!file.getCanonicalPath().startsWith(new File(Config.SHARED_DIRECTORY).getCanonicalPath()) || !file.exists() || file.isDirectory()) {
                 exchange.sendResponseHeaders(404, -1);
                 return;
             }
             
             // Simple in-memory scaling to prevent massive OOM for large image folders
             try {
                 BufferedImage original = ImageIO.read(file);
                 if (original == null) { exchange.sendResponseHeaders(500, -1); return; }
                 
                 int tWidth = 250;
                 int tHeight = (int) (original.getHeight() * ((double) tWidth / original.getWidth()));
                 Image scaled = original.getScaledInstance(tWidth, tHeight, Image.SCALE_FAST);
                 BufferedImage bImage = new BufferedImage(tWidth, tHeight, BufferedImage.TYPE_INT_RGB);
                 bImage.getGraphics().drawImage(scaled, 0, 0, null);
                 
                 ByteArrayOutputStream baos = new ByteArrayOutputStream();
                 ImageIO.write(bImage, "jpg", baos);
                 byte[] bytes = baos.toByteArray();
                 
                 exchange.getResponseHeaders().set("Content-Type", "image/jpeg");
                 exchange.getResponseHeaders().set("Cache-Control", "max-age=86400"); // Cache thumbnail for 1 Day
                 exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                 exchange.sendResponseHeaders(200, bytes.length);
                 OutputStream os = exchange.getResponseBody();
                 os.write(bytes);
                 os.close();
             } catch (Exception e) {
                 exchange.sendResponseHeaders(500, -1);
             }
        }
    }

    // ---------------- FILE ACTIONS (RENAME, DELETE, MKDIR) ----------------
    public static class FileActionHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
             if ("OPTIONS".equals(exchange.getRequestMethod())) { handleCors(exchange); return; }
             if (!isAuthenticated(exchange)) return;
             if (!isAdmin(exchange)) return;
             
             if ("POST".equals(exchange.getRequestMethod())) {
                 InputStream is = exchange.getRequestBody();
                 String body = new String(is.readAllBytes());
                 String action = extractVal(body, "action");
                 String target = extractVal(body, "target");
                 String newName = extractVal(body, "newName");
                 
                 if (action == null || target == null) {
                     exchange.sendResponseHeaders(400, -1);
                     return;
                 }
                 
                 File targetFile = new File(Config.SHARED_DIRECTORY, target);
                 String rootPath = new File(Config.SHARED_DIRECTORY).getCanonicalPath();
                 
                 // Prevent path traversal
                 if (!targetFile.getCanonicalPath().startsWith(rootPath)) {
                     exchange.sendResponseHeaders(403, -1);
                     return;
                 }
                 
                 boolean success = false;
                 if (action.equals("delete")) {
                     success = deleteDir(targetFile);
                 } else if (action.equals("rename") && newName != null) {
                     File dest = new File(targetFile.getParentFile(), newName);
                     if (dest.getCanonicalPath().startsWith(rootPath)) {
                         success = targetFile.renameTo(dest);
                     }
                 } else if (action.equals("mkdir")) {
                     success = targetFile.mkdirs();
                 }
                 
                 if (success) {
                     broadcastRefresh(); // Instantly refresh all connected clients
                     String res = "{\"success\":true}";
                     exchange.getResponseHeaders().set("Content-Type", "application/json");
                     exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                     exchange.sendResponseHeaders(200, res.length());
                     OutputStream os = exchange.getResponseBody();
                     os.write(res.getBytes());
                     os.close();
                 } else {
                     exchange.sendResponseHeaders(500, -1);
                 }
             }
        }
        
        private boolean deleteDir(File file) {
            if (file.isDirectory()) {
                File[] children = file.listFiles();
                if (children != null) {
                    for (File c : children) deleteDir(c);
                }
            }
            return file.delete();
        }
        
        private String extractVal(String json, String key) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
            if (m.find()) return m.group(1);
            return null;
        }
    }

    private static void handleCors(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Authorization, Content-Type, X-File-Name, X-Directory");
        exchange.sendResponseHeaders(204, -1);
    }
}
