import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
export const PUBLIC_DIR = path.join(__dirname, "public");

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
  ".ico": "image/x-icon",
  ".apk": "application/vnd.android.package-archive"
};

export function createWebAppServer({ publicDir = PUBLIC_DIR } = {}) {
  const resolvedRoot = path.resolve(publicDir);

  return http.createServer((req, res) => {
    const reqUrl = new URL(req.url || "/", "http://127.0.0.1");
    let relPath = decodeURIComponent(reqUrl.pathname || "/");

    if (relPath === "/health") {
      res.writeHead(200, { "Content-Type": "application/json; charset=utf-8" });
      res.end(JSON.stringify({ ok: true, service: "wifast-repair-hub-web" }));
      return;
    }

    if (relPath === "/") relPath = "/index.html";
    if (relPath === "/download-android" || relPath === "/download-android/") {
      relPath = "/downloads/wifast-repair-hub.apk";
    }
    if (relPath === "/icon.png" && !fs.existsSync(path.join(resolvedRoot, "icon.png"))) {
      relPath = "/icon.svg";
    }

    const safeRel = relPath.replace(/^\/+/, "");
    let filePath = path.resolve(resolvedRoot, safeRel);

    if (!filePath.startsWith(resolvedRoot)) {
      res.writeHead(403, { "Content-Type": "text/plain; charset=utf-8" });
      res.end("Forbidden");
      return;
    }

    const ext = path.extname(filePath).toLowerCase();
    const isAssetRequest = Boolean(ext);

    if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
      if (isAssetRequest && ext !== ".html") {
        res.writeHead(404, { "Content-Type": "text/plain; charset=utf-8" });
        res.end("Not Found");
        return;
      }
      // SPA deep-link fallback (/product, /shop, /track, /affiliate, etc.)
      filePath = path.join(resolvedRoot, "index.html");
    }

    const servedExt = path.extname(filePath).toLowerCase();
    const contentType = MIME_TYPES[servedExt] || "application/octet-stream";
    const stat = fs.statSync(filePath);
    const headers = {
      "Content-Type": contentType,
      "Content-Length": String(stat.size),
      "X-Content-Type-Options": "nosniff"
    };

    if (servedExt === ".html") {
      headers["Cross-Origin-Opener-Policy"] = "same-origin-allow-popups";
      headers["Cache-Control"] = "no-cache";
    } else if (servedExt === ".apk") {
      headers["Content-Disposition"] = 'attachment; filename="WiFast-Repair-Hub.apk"';
      headers["Cache-Control"] = "no-cache";
    } else if (servedExt === ".js" || servedExt === ".mjs" || servedExt === ".css") {
      headers["Cache-Control"] = "no-cache";
    } else {
      headers["Cache-Control"] = "public, max-age=3600";
    }

    res.writeHead(200, headers);
    if (req.method === "HEAD") {
      res.end();
      return;
    }
    const stream = fs.createReadStream(filePath);
    stream.on("error", () => {
      if (!res.headersSent) {
        res.writeHead(500, { "Content-Type": "text/plain; charset=utf-8" });
      }
      res.end("Internal Server Error");
    });
    stream.pipe(res);
  });
}

export function startWebAppServer({ port = Number(process.env.PORT || 4173), host = process.env.HOST || "127.0.0.1" } = {}) {
  const server = createWebAppServer();
  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(port, host, () => {
      const addr = server.address();
      resolve({ server, port: addr.port, host: addr.address });
    });
  });
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  startWebAppServer()
    .then(({ port, host }) => {
      const displayHost = host === "0.0.0.0" ? "localhost" : host;
      console.log(`WiFast Repair Hub Web running at http://${displayHost}:${port}`);
    })
    .catch((err) => {
      console.error("Failed to start WiFast Repair Hub Web:", err);
      process.exit(1);
    });
}
