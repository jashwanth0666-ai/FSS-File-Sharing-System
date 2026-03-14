const overlay = document.getElementById('login-overlay');
const dashboard = document.getElementById('dashboard');
const errorMsg = document.getElementById('login-error');
const searchInput = document.getElementById('seaarch-input');
const breadcrumb = document.getElementById('breadcrumb');

const progressBlock = document.getElementById('transfer-progress-container');
const progressFill = document.getElementById('transfer-fill');
const progressTitle = document.getElementById('transfer-title');
const progressStats = document.getElementById('transfer-stats');
const progressSpeed = document.getElementById('transfer-speed');

const mediaModal = document.getElementById('media-modal');
const mediaVideo = document.getElementById('media-video');
const mediaImg = document.getElementById('media-img');

let currentDir = ""; 
let eventSource = null;

// Validate existing token
if(localStorage.getItem('fss_token')) {
    startSession();
}

function startSession() {
    fetchList(currentDir);
    const tkn = localStorage.getItem('fss_token');
    
    // Connect to Live SSE
    if(eventSource) eventSource.close();
    eventSource = new EventSource(`/api/events?token=${tkn}`);
    eventSource.onmessage = (e) => {
        if (e.data === 'refresh') fetchList(currentDir);
    };
    eventSource.onerror = () => {
        console.log("Live stream connection lost. Attempting reconnect...");
    }
}

document.getElementById('login-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const pwd = document.getElementById('password-input').value;
    
    try {
        const res = await fetch('/api/auth', {
            method: 'POST',
            body: JSON.stringify({password: pwd})
        });
        const data = await res.json();
        
        if(data.success) {
            localStorage.setItem('fss_token', data.token);
            localStorage.setItem('fss_role', data.role);
            startSession();
        } else {
            errorMsg.innerText = data.message || "Authentication failed.";
        }
    } catch(err) {
        errorMsg.innerText = "Network error connecting to Server.";
    }
});

function logout() {
    localStorage.removeItem('fss_token');
    localStorage.removeItem('fss_role');
    if(eventSource) eventSource.close();
    dashboard.classList.add('hidden');
    overlay.classList.remove('hidden');
    document.getElementById('password-input').value = '';
}

function renderBreadcrumb() {
    breadcrumb.innerHTML = '';
    const parts = currentDir.split('/').filter(p => p.trim() !== '');
    
    const rootEl = document.createElement('span');
    rootEl.innerText = "🏠 Root";
    rootEl.style.cursor = 'pointer';
    rootEl.style.color = '#58a6ff';
    rootEl.onclick = () => fetchList('');
    breadcrumb.appendChild(rootEl);

    let buildPath = '';
    parts.forEach((p, index) => {
        buildPath += (index === 0 ? p : '/' + p);
        const arrow = document.createElement('span');
        arrow.innerText = ' / ';
        breadcrumb.appendChild(arrow);
        
        const partEl = document.createElement('span');
        partEl.innerText = p;
        partEl.style.cursor = 'pointer';
        partEl.style.color = '#c9d1d9';
        
        const myPath = buildPath;
        partEl.onclick = () => fetchList(myPath);
        breadcrumb.appendChild(partEl);
    });
}

async function fetchList(dirPath) {
    const tkn = localStorage.getItem('fss_token');
    currentDir = dirPath;
    
    renderBreadcrumb();
    
    try {
        const res = await fetch(`/api/list?dir=${encodeURIComponent(dirPath)}`, {
            headers: { 'Authorization': 'Bearer ' + tkn }
        });
        
        if (res.status === 401) {
            logout(); return;
        }

        const files = await res.json();
        
        // Hide Admin Actions if Guest
        const role = localStorage.getItem('fss_role') || 'GUEST';
        if (role === 'GUEST') {
            document.getElementById('admin-actions').style.display = 'none';
        } else {
            document.getElementById('admin-actions').style.display = 'flex';
        }
        
        renderFiles(files);
        
        overlay.classList.add('hidden');
        dashboard.classList.remove('hidden');
        
        searchInput.oninput = (e) => {
            const val = e.target.value.toLowerCase();
            const filtered = files.filter(f => f.name.toLowerCase().includes(val));
            renderFiles(filtered);
        };
        
    } catch(err) {
        console.error("Failed to fetch list", err);
        if(!dashboard.classList.contains('hidden')) {
            alert("Connection lost to host.");
        }
    }
}

function renderFiles(files) {
    const grid = document.getElementById('files-grid');
    grid.innerHTML = '';
    
    if (currentDir !== "") {
        const upItem = document.createElement('div');
        upItem.className = 'file-item';
        upItem.innerHTML = `
            <div class="file-icon folder-icon"> <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M19 12H5M12 19l-7-7 7-7"/></svg> </div>
            <div class="file-name">.. (Up)</div>
            <div class="file-size">-</div>
        `;
        upItem.onclick = () => {
            const parts = currentDir.split('/');
            parts.pop();
            fetchList(parts.join('/'));
        };
        grid.appendChild(upItem);
    }

    if(files.length === 0) {
        const emptyAlert = document.createElement('div');
        emptyAlert.style.gridColumn = '1/-1';
        emptyAlert.style.textAlign = 'center';
        emptyAlert.style.color = '#8b949e';
        emptyAlert.style.marginTop = '50px';
        emptyAlert.innerText = 'Directory is empty';
        grid.appendChild(emptyAlert);
    } else {
        files.sort((a,b) => b.isDirectory - a.isDirectory || a.name.localeCompare(b.name));
        files.forEach(f => {
            const item = document.createElement('div');
            item.className = 'file-item';
            
            const isFolder = f.isDirectory;
            const fullPath = currentDir === '' ? f.name : currentDir + '/' + f.name;
            let iconBody = '';
            
            const isImg = f.name.match(/\.(jpg|jpeg|png|gif|webp)$/i);
            const isVid = f.name.match(/\.(mp4|webm|ogg)$/i);
            
            if (isFolder) {
                // Modified Folder display with Zip Download button
                item.className = 'file-item';
                item.innerHTML = `
                    <div class="file-icon folder-icon" onclick="fetchList('${fullPath}')" style="width:100%;">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="width:30px;height:30px; margin-bottom:5px;"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>
                    </div>
                    <div class="file-name" title="${f.name}" onclick="fetchList('${fullPath}')">${f.name}</div>
                    <div style="display:flex; justify-content:space-between; width:100%; align-items:center; margin-top:5px;">
                        <span class="file-size">-</span>
                        <div style="background:var(--primary); padding:3px 8px; border-radius:4px; font-size:0.7em; cursor:pointer;" onclick="downloadZip('${fullPath}')">ZIP ⏬</div>
                    </div>
                `;
                grid.appendChild(item);
                return; // skip rest
            } else if (isImg) {
                const tkn = localStorage.getItem('fss_token');
                iconBody = `<div class="file-icon" style="background-image:url('/api/thumbnail?file=${encodeURIComponent(fullPath)}&token=${tkn}'); background-size:cover; background-position:center; width:100%; height:100px; border-radius:8px;"></div>`;
                item.style.padding = '10px';
            } else if (isVid) {
                iconBody = `<div class="file-icon folder-icon" style="background:rgba(200,88,255,0.1); color:#c858ff;"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polygon points="5 3 19 12 5 21 5 3"></polygon></svg></div>`;
            } else {
                iconBody = `<div class="file-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M13 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9z"/><polyline points="13 2 13 9 20 9"/></svg></div>`;
            }
                
            const sizeStr = formatBytes(f.size);

            item.innerHTML = `
                ${iconBody}
                <div class="file-name" title="${f.name}">${f.name}</div>
                <div class="file-size">${sizeStr}</div>
            `;

            const role = localStorage.getItem('fss_role') || 'GUEST';
            let actionMenu = `<div style="position:absolute; top:5px; right:5px; background:var(--glass-bg); padding:4px 8px; border-radius:6px; display:none; z-index:10; font-size:1em; border: 1px solid var(--glass-border); box-shadow: 0 4px 10px rgba(0,0,0,0.5);" class="quick-dl">`;
            
            if (role === 'ADMIN') {
                actionMenu += `<span style="cursor:pointer;" title="Delete" onclick="event.stopPropagation(); deleteFile('${fullPath}')">🗑️</span>`;
                actionMenu += `<span style="cursor:pointer; margin-left:5px;" title="Rename" onclick="event.stopPropagation(); renameFile('${fullPath}', '${f.name.replace(/'/g, "\\'")}')">✏️</span>`;
                actionMenu += `<span style="cursor:pointer; margin-left:5px;" title="Download" onclick="event.stopPropagation(); downloadFile('${f.name}')">⏬</span>`;
            } else {
                actionMenu += `<span style="cursor:pointer;" title="Download" onclick="event.stopPropagation(); downloadFile('${f.name}')">⏬</span>`;
            }
            actionMenu += `</div>`;
            item.innerHTML += actionMenu;
            
            // Hover styling for direct download button
            item.onmouseover = () => item.querySelector('.quick-dl').style.display = 'block';
            item.onmouseleave = () => item.querySelector('.quick-dl').style.display = 'none';
            item.style.position = 'relative';

            // Click behavior
            item.onclick = () => {
                if (isVid) {
                    playMedia(fullPath, 'video');
                } else if (isImg) {
                    playMedia(fullPath, 'image');
                } else {
                    downloadFile(f.name);
                }
            };
            
            grid.appendChild(item);
        });
    }
}

function playMedia(path, type) {
    const tkn = localStorage.getItem('fss_token');
    const url = `/api/download?file=${encodeURIComponent(path)}&token=${tkn}`;
    
    mediaModal.classList.remove('hidden');
    
    if (type === 'video') {
        mediaVideo.style.display = 'block';
        mediaImg.style.display = 'none';
        
        // Ensure old streams are completely dumped from memory
        mediaVideo.src = '';
        mediaVideo.load();
        
        // Inject fresh live stream URL
        const stamp = new Date().getTime();
        mediaVideo.src = `${url}&ts=${stamp}`;
        
        // Native Promise catch for browser auto-play policies
        const playPromise = mediaVideo.play();
        if (playPromise !== undefined) {
            playPromise.catch(error => { console.log('Autoplay blocked, waiting for user interaction.', error); });
        }
    } else {
        mediaVideo.style.display = 'none';
        mediaImg.style.display = 'block';
        
        // Dump old image memory
        mediaImg.src = '';
        
        // Inject new image
        const stamp = new Date().getTime();
        mediaImg.src = `${url}&ts=${stamp}`;
    }
}

function closeMedia() {
    mediaModal.classList.add('hidden');
    mediaVideo.pause();
    mediaVideo.src = '';
    mediaImg.src = '';
}

function downloadZip(path) {
    const tkn = localStorage.getItem('fss_token');
    window.location.href = `/api/downloadZip?dir=${encodeURIComponent(path)}&token=${tkn}`;
}

async function deleteFile(path) {
    if (!confirm('Are you sure you want to permanently delete this?')) return;
    const tkn = localStorage.getItem('fss_token');
    await fetch('/api/action', {
        method: 'POST',
        headers: { 'Authorization': 'Bearer ' + tkn },
        body: JSON.stringify({ action: 'delete', target: path })
    });
}

async function renameFile(path, oldName) {
    const newName = prompt('Enter new name:', oldName);
    if (!newName || newName === oldName) return;
    const tkn = localStorage.getItem('fss_token');
    await fetch('/api/action', {
        method: 'POST',
        headers: { 'Authorization': 'Bearer ' + tkn },
        body: JSON.stringify({ action: 'rename', target: path, newName: newName })
    });
}

async function createNewFolder() {
    const fn = prompt("Enter new folder name:");
    if (!fn) return;
    const tkn = localStorage.getItem('fss_token');
    const path = currentDir === '' ? fn : currentDir + '/' + fn;
    await fetch('/api/action', {
        method: 'POST',
        headers: { 'Authorization': 'Bearer ' + tkn },
        body: JSON.stringify({ action: 'mkdir', target: path })
    });
}

window.isTransferPaused = false;
window.isTransferCancelled = false;
window.currentUploadXHR = null;
window.currentDownloadController = null;

window.lastPauseStart = null;
window.totalPausedTime = 0;

window.toggleTransferPause = function() {
    window.isTransferPaused = !window.isTransferPaused;
    document.getElementById('transfer-pause-btn').innerText = window.isTransferPaused ? "Resume" : "Pause";
    
    if (window.isTransferPaused) {
        window.lastPauseStart = Date.now();
        document.getElementById('transfer-speed').innerText = "Paused...";
    } else {
        if (window.lastPauseStart) {
            window.totalPausedTime += (Date.now() - window.lastPauseStart);
            window.lastPauseStart = null;
        }
    }
};

window.cancelCurrentTransfer = function() {
    if (confirm('Cancel the current transfer?')) {
        window.isTransferCancelled = true;
        window.isTransferPaused = false;
        if (window.currentUploadXHR) window.currentUploadXHR.abort();
        if (window.currentDownloadController) window.currentDownloadController.abort();
    }
};

async function downloadFile(name) {
    const token = localStorage.getItem('fss_token');
    const filePath = currentDir === '' ? name : currentDir + '/' + name;
    const url = `/api/download?file=${encodeURIComponent(filePath)}`;
    
    window.isTransferPaused = false;
    window.isTransferCancelled = false;
    window.currentDownloadController = new AbortController();
    document.getElementById('transfer-pause-btn').innerText = "Pause";

    progressBlock.classList.remove('hidden');
    progressTitle.innerText = `⏬ Downloading: ${name}`;
    progressFill.style.width = '0%';
    progressStats.innerText = '0%';
    progressSpeed.innerText = 'Starting...';

    let startTime = Date.now();
    let loadedBytes = 0;
    window.lastPauseStart = null;
    window.totalPausedTime = 0;

    try {
        const response = await fetch(url, { headers: { 'Authorization': 'Bearer ' + token } });
        if(response.status === 401) return logout();
        if(!response.ok) throw new Error("Download failed");

        const contentLength = response.headers.get('content-length');
        const total = parseInt(contentLength, 10);
        
        let loaded = 0;
        const resStream = new Response(new ReadableStream({
            async start(controller) {
                const reader = response.body.getReader();
                while (true) {
                    if (window.isTransferCancelled) {
                        controller.close();
                        try { reader.cancel(); } catch(e){}
                        return;
                    }
                    if (window.isTransferPaused) {
                        await new Promise(r => setTimeout(r, 200));
                        continue;
                    }

                    const { done, value } = await reader.read();
                    if (done) break;
                    loaded += value.byteLength;
                    loadedBytes += value.byteLength;
                    
                    const percent = Math.round((loaded / total) * 100);
                    progressFill.style.width = percent + '%';
                    progressStats.innerText = percent + '%';
                    
                    const timeElapsed = (Date.now() - startTime - window.totalPausedTime) / 1000;
                    if(timeElapsed > 0.5) {
                        const speedBps = loadedBytes / timeElapsed;
                        progressSpeed.innerText = formatSpeed(speedBps);
                    }
                    
                    controller.enqueue(value);
                }
                controller.close();
            }
        }));

        if (window.isTransferCancelled) {
            progressBlock.classList.add('hidden');
            return;
        }

        const blob = await resStream.blob();
        const a = document.createElement('a');
        a.href = window.URL.createObjectURL(blob);
        a.download = name;
        document.body.appendChild(a);
        a.click();
        a.remove();
        
        setTimeout(() => progressBlock.classList.add('hidden'), 2000);

    } catch(err) {
        if (!window.isTransferCancelled) {
            alert("Download error: " + err.message);
        }
        progressBlock.classList.add('hidden');
    }
}

// Upload Handling
const fileInput = document.getElementById('file-uploader');
const dropZone = document.getElementById('drop-zone');

let uploadQueue = [];
let isUploading = false;

// Drag and drop events
document.body.addEventListener('dragover', (e) => {
    e.preventDefault();
    if (!dashboard.classList.contains('hidden')) {
        dropZone.style.display = 'flex';
    }
});
document.body.addEventListener('dragleave', (e) => {
    e.preventDefault();
    if (e.relatedTarget === null || e.relatedTarget.nodeName === "HTML") {
        dropZone.style.display = 'none';
    }
});
document.body.addEventListener('drop', (e) => {
    e.preventDefault();
    dropZone.style.display = 'none';
    if(e.dataTransfer.files.length > 0 && !dashboard.classList.contains('hidden')) {
        handleUploads(e.dataTransfer.files);
    }
});

fileInput.addEventListener('change', (e) => {
    if(e.target.files.length > 0) {
        handleUploads(e.target.files);
    }
    e.target.value = '';
});

function handleUploads(files) {
    if (localStorage.getItem('fss_role') !== 'ADMIN') {
        alert("Guests cannot upload files!");
        return;
    }
    for (let i = 0; i < files.length; i++) {
        uploadQueue.push(files[i]);
    }
    processQueue();
}

function processQueue() {
    if (isUploading || uploadQueue.length === 0) return;
    
    isUploading = true;
    window.isTransferPaused = false;
    window.isTransferCancelled = false;
    document.getElementById('transfer-pause-btn').innerText = "Pause";

    const file = uploadQueue.shift();
    const token = localStorage.getItem('fss_token');
    
    progressBlock.classList.remove('hidden');
    progressTitle.innerText = `⏫ Uploading (${uploadQueue.length + 1} item(s)): ${file.name}`;
    progressFill.style.width = '0%';
    progressStats.innerText = '0%';
    progressSpeed.innerText = 'Starting...';
    
    const CHUNK_SIZE = 5 * 1024 * 1024; // 5MB per chunk
    const totalChunks = Math.ceil(file.size / CHUNK_SIZE);
    let currentChunk = 0;
    let loadedBytes = 0;
    const startTime = Date.now();
    window.lastPauseStart = null;
    window.totalPausedTime = 0;

    function uploadNextChunk() {
        if (window.isTransferCancelled) {
            isUploading = false;
            uploadQueue = [];
            progressBlock.classList.add('hidden');
            return;
        }
        if (window.isTransferPaused) {
            setTimeout(uploadNextChunk, 200);
            return;
        }

        const start = currentChunk * CHUNK_SIZE;
        const end = Math.min(file.size, start + CHUNK_SIZE);
        const chunk = file.slice(start, end);

        let xhr = new XMLHttpRequest();
        window.currentUploadXHR = xhr;
        xhr.open('POST', '/api/upload', true);
        xhr.setRequestHeader('Authorization', 'Bearer ' + token);
        xhr.setRequestHeader('X-File-Name', encodeURIComponent(file.name));
        xhr.setRequestHeader('X-Directory', encodeURIComponent(currentDir));
        xhr.setRequestHeader('X-Chunk-Index', currentChunk);
        xhr.setRequestHeader('X-Chunk-Total', totalChunks);

        xhr.onload = () => {
            if (xhr.status === 200) {
                loadedBytes += chunk.size;
                const percent = Math.round((loadedBytes / file.size) * 100);
                progressFill.style.width = percent + '%';
                progressStats.innerText = percent + '%';
                
                const timeElapsed = (Date.now() - startTime - window.totalPausedTime) / 1000;
                if (timeElapsed > 0.5) {
                    const speedBps = loadedBytes / timeElapsed;
                    progressSpeed.innerText = formatSpeed(speedBps);
                }
                
                currentChunk++;
                if (currentChunk < totalChunks) {
                    uploadNextChunk();
                } else {
                    progressSpeed.innerText = 'Complete!';
                    setTimeout(() => {
                        fetchList(currentDir);
                        isUploading = false;
                        if (uploadQueue.length === 0) {
                            progressBlock.classList.add('hidden');
                        } else {
                            processQueue();
                        }
                    }, 500);
                }
            } else {
                if (window.isTransferCancelled) return;
                alert(`Failed to upload chunk ${currentChunk} of ${file.name}: ` + xhr.responseText);
                isUploading = false;
                processQueue();
            }
        };

        xhr.onerror = () => {
            if (window.isTransferCancelled) return;
            alert(`Network Error uploading chunk ${currentChunk} of ${file.name}`);
            isUploading = false;
            processQueue();
        };

        xhr.send(chunk);
    }

    uploadNextChunk();
}

function formatBytes(bytes, decimals = 2) {
    if (bytes === 0) return '0 Bytes';
    const k = 1024;
    const dm = decimals < 0 ? 0 : decimals;
    const sizes = ['Bytes', 'KB', 'MB', 'GB', 'TB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return parseFloat((bytes / Math.pow(k, i)).toFixed(dm)) + ' ' + sizes[i];
}

function formatSpeed(bytesPerSec) {
    if (bytesPerSec === 0) return '0 B/s';
    const k = 1024;
    const sizes = ['B/s', 'KB/s', 'MB/s', 'GB/s'];
    const i = Math.floor(Math.log(bytesPerSec) / Math.log(k));
    return parseFloat((bytesPerSec / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
}
