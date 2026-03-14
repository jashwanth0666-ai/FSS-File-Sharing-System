# FSS v3.0 - Key Technical Features 🚀

The FSS v3.0 logic stack is composed of a completely custom Java Server backend, and a vanilla JavaScript frontend interface styled dynamically using CSS `backdrop-filter` (Glassmorphism). It utilizes zero external dependencies on the server to execute all features below:

## 1. Zero-Copy Network Architecture (Hardware Stream)
The `DownloadHandler` utilizes a native OS execution layer via Java NIO channels (`java.nio.channels.FileChannel`), piping raw bytes from the physical disk directly into the active TCP socket without mapping memory arrays into RAM. This effectively maximizes Wi-Fi and Ethernet routing speeds.

## 2. 5MB Upload Chunk Slicing
To handle Gigabyte-level file inputs without crashing the browser's DOM or JVM RAM, `app.js` runs a recursive HTTP function. The file is split into exact `5MB` array buffer payloads (`slice()`), tagged with `X-Chunk-Index` headers, and streamed securely to the Java `UploadHandler` where it is appended sequentially down to the disk.

## 3. Server-Sent Events (Live Refresh Sockets)
Clients don't need to refresh the page to see changes. FSS integrates an `/api/events` HTTP hook utilizing HTML5 `EventSource` technology. If any user (Mobile or Desktop) triggers a file-move/upload/delete on the network, the Backend triggers the `broadcastRefresh()` loop, forcing 100% of all actively connected clients in the household to silently and instantly re-render the DOM.

## 4. Role-Based Access Control (RBAC)
No master passwords. FSS differentiates session integrity based on login hashes:
* **Admin Role Token:** Full permission variables unlocked server-side, and all client-rendering elements visible.
* **Guest Role Token:** `app.js` checks the `localStorage('fss_role')` key and permanently slices the Upload button and Modifier tools off the Dashboard DOM. At the network level, API calls intercept Guest tokens, automatically dropping them into `HTTP 403 Forbidden` state if they attempt malicious path mutation attacks.

## 5. End-To-End Security (SSL/TLS Encryption)
An `HTTPS` cryptographic handshake protects traffic utilizing a native Java `.keystore`. Local area attackers utilizing tools such as Wireshark physically cannot map what directories you are accessing or what bytes you are transmitting. 

## 6. Real-Time Transport Interactions (Pause/Cancel)
The JavaScript Engine employs robust flow-control interception. 
* By hooking into the `fetch()` API's `ReadableStream` reader pipeline natively, massive HTTP GET file streams can be legitimately **Paused** on your local machine—freezing TCP Window scaling buffers rather than killing the socket connection entirely.
* True HTTP **AbortControllers** permit the client to kill rogue multi-gigabyte uploads gracefully.

## 7. Media Parsing & Thumbnail Hardware Caching
Images in a heavily saturated directory drop network speeds due to thumbnail overhead loading. The `ThumbnailHandler` endpoint utilizes Java `BufferedImage.getScaledInstance()` to dynamically shrink raw MB-sized `.png` & `.jpg` images to 250px sizes in physical memory. It applies standard Cache-Control headers over the network, drastically speeding up Mobile App user scrolling.
* Includes Native Interception modal popups (`<video>` tags) displaying `.mp4`, `.webm`, etc., flawlessly.

## 8. Dynamic Native Archive (Zip Stream)
Clicking the Download icon on an entire physical folder invokes the `DownloadZipHandler`. Using `java.util.zip.ZipOutputStream`, the engine parses native Windows sub-directories and streams a physical compressed `.zip` artifact to the user, completely independent of the actual folder geometry.
