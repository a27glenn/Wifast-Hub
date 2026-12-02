const electron = require("electron");
const http = require("http");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { spawn } = require("child_process");

// Self-heal if Windows environment (e.g. VS Code / terminal) has ELECTRON_RUN_AS_NODE set
if (typeof electron === "string" || !electron || !electron.app) {
  const cleanEnv = { ...process.env };
  delete cleanEnv.ELECTRON_RUN_AS_NODE;
  spawn(process.execPath, [__dirname, ...process.argv.slice(2)], {
    env: cleanEnv,
    detached: true,
    stdio: "ignore"
  }).unref();
  process.exit(0);
}

const { app, BrowserWindow, ipcMain, shell, Notification } = electron;

const USER_DATA_DIR = path.join(app.getPath("appData"), "WiFastRepairHub");
app.setPath("userData", USER_DATA_DIR);

const RENDERER_DIR = path.join(__dirname, "renderer");
const ASSETS_DIR = path.join(__dirname, "assets");
const ICON_ICO_PATH = path.join(ASSETS_DIR, "icon.ico");
const ICON_PNG_PATH = path.join(ASSETS_DIR, "icon.png");
const SHORTCUT_FLAG_PATH = path.join(USER_DATA_DIR, ".shortcut-created");
const PREFERRED_PORT = 4173;

const MIME_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".mjs": "application/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".webmanifest": "application/manifest+json; charset=utf-8",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".ico": "image/x-icon"
};

let mainWindow = null;
let server = null;
let serverPort = PREFERRED_PORT;
let pendingOAuthNonce = null;
let deepLinkReferralCode = "";

function extractReferralFromArgs(argv) {
  for (const arg of argv || []) {
    if (typeof arg !== "string") continue;
    const match = arg.match(/[?&#]ref=([a-zA-Z0-9]+)/i);
    if (match && match[1]) {
      return match[1].toUpperCase().slice(0, 20);
    }
  }
  return "";
}

function isLoopbackAddress(remoteAddress) {
  if (!remoteAddress) return false;
  return (
    remoteAddress === "127.0.0.1" ||
    remoteAddress === "::1" ||
    remoteAddress === "::ffff:127.0.0.1"
  );
}

deepLinkReferralCode = extractReferralFromArgs(process.argv);

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
  process.exit(0);
}

app.on("second-instance", (_event, argv) => {
  const ref = extractReferralFromArgs(argv);
  if (ref) deepLinkReferralCode = ref;
  if (mainWindow && !mainWindow.isDestroyed()) {
    if (mainWindow.isMinimized()) mainWindow.restore();
    mainWindow.focus();
  }
});

function getAppIconPath() {
  if (process.platform === "win32" && fs.existsSync(ICON_ICO_PATH)) {
    return ICON_ICO_PATH;
  }
  if (fs.existsSync(ICON_PNG_PATH)) {
    return ICON_PNG_PATH;
  }
  return undefined;
}

function markShortcutCreatedFlag() {
  try {
    fs.mkdirSync(USER_DATA_DIR, { recursive: true });
    fs.writeFileSync(SHORTCUT_FLAG_PATH, new Date().toISOString(), "utf8");
  } catch {
    // Non-fatal
  }
}

function createWindowsShortcuts({ overwrite = true } = {}) {
  if (process.platform !== "win32") {
    return {
      ok: false,
      error: "Desktop .lnk shortcuts are created on Windows PCs. On browser/other OS, install via PWA or run Create-Desktop-Shortcut.bat on Windows."
    };
  }
  try {
    const desktopDir = app.getPath("desktop");
    const appDataDir = app.getPath("appData");
    const startMenuDir = path.join(appDataDir, "Microsoft", "Windows", "Start Menu", "Programs");
    const desktopShortcutPath = path.join(desktopDir, "WiFast Repair Hub.lnk");
    const startMenuShortcutPath = path.join(startMenuDir, "WiFast Repair Hub.lnk");

    const launcherBat = path.join(__dirname, "Launch-WiFast-Windows.bat");
    const target = app.isPackaged
      ? process.execPath
      : fs.existsSync(launcherBat)
      ? launcherBat
      : process.execPath;
    const args = app.isPackaged || target === launcherBat ? "" : `"${__dirname}"`;
    const icon = app.isPackaged ? process.execPath : ICON_ICO_PATH;

    const options = {
      target,
      args,
      cwd: app.isPackaged ? path.dirname(process.execPath) : __dirname,
      description: "WiFast Repair Hub — Cross-Platform Repair & Parts Hub",
      icon,
      iconIndex: 0,
      appUserModelId: "com.aistudio.wifastrepair.windows"
    };

    const created = [];
    if (overwrite || !fs.existsSync(desktopShortcutPath)) {
      if (shell.writeShortcutLink(desktopShortcutPath, "create", options)) {
        created.push(desktopShortcutPath);
      }
    }
    if (fs.existsSync(startMenuDir) && (overwrite || !fs.existsSync(startMenuShortcutPath))) {
      if (shell.writeShortcutLink(startMenuShortcutPath, "create", options)) {
        created.push(startMenuShortcutPath);
      }
    }
    markShortcutCreatedFlag();
    return { ok: true, paths: created, desktopShortcutPath };
  } catch (err) {
    return { ok: false, error: err?.message || "Failed to create desktop shortcut." };
  }
}

function startLocalServer() {
  return new Promise((resolve, reject) => {
    const srv = http.createServer((req, res) => {
      if (!isLoopbackAddress(req.socket?.remoteAddress)) {
        res.writeHead(403);
        res.end("Loopback only");
        return;
      }

      const urlObj = new URL(req.url || "/", `http://localhost:${serverPort}`);

      if (req.method === "POST" && urlObj.pathname === "/oauth-callback") {
        let body = "";
        req.on("data", (chunk) => {
          body += chunk;
          if (body.length > 64 * 1024) {
            req.destroy();
          }
        });
        req.on("end", () => {
          try {
            const payload = JSON.parse(body || "{}");
            if (!pendingOAuthNonce || payload.nonce !== pendingOAuthNonce) {
              res.writeHead(403, { "Content-Type": "application/json" });
              res.end(JSON.stringify({ ok: false, error: "Invalid OAuth session nonce." }));
              return;
            }
            pendingOAuthNonce = null;
            if (mainWindow && !mainWindow.isDestroyed()) {
              mainWindow.webContents.send("wifast:google-signin-result", {
                ok: Boolean(payload.idToken || payload.accessToken),
                idToken: payload.idToken || "",
                accessToken: payload.accessToken || "",
                error: payload.error || ""
              });
              if (mainWindow.isMinimized()) mainWindow.restore();
              mainWindow.focus();
            }
            res.writeHead(200, { "Content-Type": "application/json" });
            res.end(JSON.stringify({ ok: true }));
          } catch (err) {
            res.writeHead(400, { "Content-Type": "application/json" });
            res.end(JSON.stringify({ ok: false, error: err.message }));
          }
        });
        return;
      }

      let relPath = "/";
      try {
        relPath = decodeURIComponent(urlObj.pathname);
      } catch {
        res.writeHead(400);
        res.end("Bad Request");
        return;
      }
      if (relPath === "/") relPath = "/index.html";

      const safePath = path.normalize(path.join(RENDERER_DIR, relPath));
      const allowedPrefix = process.platform === "win32" ? RENDERER_DIR.toLowerCase() : RENDERER_DIR;
      const checkedPath = process.platform === "win32" ? safePath.toLowerCase() : safePath;
      if (!checkedPath.startsWith(allowedPrefix)) {
        res.writeHead(403);
        res.end("Forbidden");
        return;
      }

      fs.readFile(safePath, (err, content) => {
        if (err) {
          res.writeHead(404);
          res.end("Not Found");
          return;
        }
        const ext = path.extname(safePath).toLowerCase();
        res.writeHead(200, {
          "Content-Type": MIME_TYPES[ext] || "application/octet-stream",
          "Cache-Control": "no-store"
        });
        res.end(content);
      });
    });

    let retriedRandom = false;
    let retriedIpv4Only = false;
    srv.on("error", (err) => {
      if ((err.code === "EAFNOSUPPORT" || err.code === "EADDRNOTAVAIL") && !retriedIpv4Only) {
        retriedIpv4Only = true;
        srv.listen(PREFERRED_PORT, "127.0.0.1");
      } else if (err.code === "EADDRINUSE" && !retriedRandom) {
        retriedRandom = true;
        srv.listen(0);
      } else {
        reject(err);
      }
    });

    srv.on("listening", () => {
      const addr = srv.address();
      serverPort = typeof addr === "object" && addr ? addr.port : PREFERRED_PORT;
      resolve(srv);
    });

    // Listen dual-stack so localhost works on both IPv4 (127.0.0.1) and IPv6 (::1) on Windows
    srv.listen(PREFERRED_PORT);
  });
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 840,
    minWidth: 960,
    minHeight: 680,
    title: "WiFast Repair Hub",
    icon: getAppIconPath(),
    backgroundColor: "#0B162C",
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  const query = deepLinkReferralCode ? `?ref=${encodeURIComponent(deepLinkReferralCode)}` : "";
  const targetUrl = `http://localhost:${serverPort}/${query}`;
  mainWindow.loadURL(targetUrl);

  mainWindow.webContents.on("did-fail-load", (_event, errorCode, errorDesc, validatedURL) => {
    if (errorCode === -3) return; // Aborted navigation
    const html = `
      <!doctype html><html><body style="font-family:'Segoe UI',sans-serif;background:#071124;color:#F8FAFC;display:grid;place-items:center;min-height:100vh;margin:0;padding:24px;">
      <div style="max-width:460px;background:#0F1E3A;border:1px solid rgba(148,163,184,0.3);border-radius:16px;padding:24px;text-align:center;">
        <h2>WiFast Repair Hub could not load</h2>
        <p style="color:#94A3B8;font-size:14px;">${String(errorDesc || "Connection error")} (${Number(errorCode)})<br/>${String(validatedURL || "")}</p>
        <button onclick="location.href='${targetUrl}'" style="padding:10px 18px;border:none;border-radius:10px;background:#2563EB;color:#fff;font-weight:600;cursor:pointer;">Retry Launch</button>
      </div></body></html>`;
    mainWindow?.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(html)}`);
  });

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//i.test(url)) {
      shell.openExternal(url);
    }
    return { action: "deny" };
  });

  mainWindow.on("closed", () => {
    mainWindow = null;
  });
}

ipcMain.handle("wifast:start-google-signin", async () => {
  const nonce = crypto.randomBytes(24).toString("hex");
  pendingOAuthNonce = nonce;
  const bridgeUrl = `http://localhost:${serverPort}/auth-bridge.html?nonce=${encodeURIComponent(nonce)}`;
  await shell.openExternal(bridgeUrl);
  return { ok: true, bridgeUrl };
});

ipcMain.handle("wifast:open-external", async (_event, targetUrl) => {
  if (typeof targetUrl === "string" && /^https?:\/\//i.test(targetUrl.trim())) {
    await shell.openExternal(targetUrl.trim());
    return { ok: true };
  }
  return { ok: false, error: "Only http(s) links are permitted." };
});

ipcMain.handle("wifast:show-notification", (_event, payload) => {
  if (Notification.isSupported() && payload && payload.title) {
    const n = new Notification({
      title: String(payload.title).slice(0, 120),
      body: String(payload.body || "").slice(0, 300),
      icon: fs.existsSync(ICON_PNG_PATH) ? ICON_PNG_PATH : undefined
    });
    n.on("click", () => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        if (mainWindow.isMinimized()) mainWindow.restore();
        mainWindow.focus();
      }
    });
    n.show();
    return true;
  }
  return false;
});

ipcMain.handle("wifast:get-deep-link-ref", () => deepLinkReferralCode);

ipcMain.handle("wifast:create-desktop-shortcut", () => createWindowsShortcuts({ overwrite: true }));

app.whenReady().then(async () => {
  app.setAppUserModelId("com.aistudio.wifastrepair.windows");
  if (process.platform === "win32" && !fs.existsSync(SHORTCUT_FLAG_PATH)) {
    createWindowsShortcuts({ overwrite: false });
  }
  server = await startLocalServer();
  createWindow();

  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createWindow();
    }
  });
});

app.on("window-all-closed", () => {
  if (server) {
    server.close();
    server = null;
  }
  if (process.platform !== "darwin") {
    app.quit();
  }
});
