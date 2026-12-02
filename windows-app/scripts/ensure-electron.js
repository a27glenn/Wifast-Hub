const fs = require("fs");
const path = require("path");
const { spawnSync } = require("child_process");

const ROOT_DIR = path.resolve(__dirname, "..");

function getElectronDir(rootDir = ROOT_DIR) {
  return path.join(rootDir, "node_modules", "electron");
}

function getElectronBinaryPath(rootDir = ROOT_DIR) {
  const electronDir = getElectronDir(rootDir);
  const pathTxt = path.join(electronDir, "path.txt");
  if (!fs.existsSync(pathTxt)) return null;
  const rel = fs.readFileSync(pathTxt, "utf8").trim();
  if (!rel) return null;
  return path.join(electronDir, "dist", rel);
}

function getMissingReason(rootDir = ROOT_DIR) {
  const electronDir = getElectronDir(rootDir);
  if (!fs.existsSync(electronDir)) return "missing-package";
  const pathTxt = path.join(electronDir, "path.txt");
  if (!fs.existsSync(pathTxt)) return "missing-path-txt";
  const rel = fs.readFileSync(pathTxt, "utf8").trim();
  if (!rel) return "empty-path-txt";
  const binPath = path.join(electronDir, "dist", rel);
  if (!fs.existsSync(binPath)) return "missing-binary";
  return null;
}

function isElectronInstalled(rootDir = ROOT_DIR) {
  return getMissingReason(rootDir) === null;
}

function cleanEnv() {
  const env = { ...process.env };
  delete env.ELECTRON_RUN_AS_NODE;
  return env;
}

function ensureElectron(rootDir = ROOT_DIR) {
  const initialReason = getMissingReason(rootDir);
  if (!initialReason) return true;

  const env = cleanEnv();
  const electronDir = getElectronDir(rootDir);
  const installScript = path.join(electronDir, "install.js");

  console.log(
    `[WiFast Repair Hub] Electron desktop runtime check: ${initialReason}. Repairing installation...`
  );

  if (fs.existsSync(installScript)) {
    spawnSync(process.execPath, [installScript], {
      cwd: rootDir,
      env,
      stdio: "inherit"
    });
    if (isElectronInstalled(rootDir)) {
      console.log("[WiFast Repair Hub] Electron desktop runtime verified.");
      return true;
    }
  }

  if (fs.existsSync(electronDir)) {
    console.log("[WiFast Repair Hub] Removing incomplete node_modules/electron directory...");
    fs.rmSync(electronDir, { recursive: true, force: true });
  }

  const npmCmd = process.platform === "win32" ? "npm.cmd" : "npm";
  console.log("[WiFast Repair Hub] Reinstalling Electron desktop runtime (electron@^33.2.0)...");
  const npmRes = spawnSync(
    npmCmd,
    ["install", "electron@^33.2.0", "--no-save", "--foreground-scripts"],
    {
      cwd: rootDir,
      env,
      shell: process.platform === "win32",
      stdio: "inherit"
    }
  );

  if (npmRes.status === 0 && !isElectronInstalled(rootDir) && fs.existsSync(installScript)) {
    spawnSync(process.execPath, [installScript], {
      cwd: rootDir,
      env,
      stdio: "inherit"
    });
  }

  if (!isElectronInstalled(rootDir)) {
    const finalReason = getMissingReason(rootDir);
    console.error(
      `[WiFast Repair Hub] Electron installation is still incomplete (${finalReason}). Check internet connection/antivirus exclusions or run Setup-WiFast-Windows.bat.`
    );
    return false;
  }

  console.log("[WiFast Repair Hub] Electron desktop runtime repaired and ready.");
  return true;
}

module.exports = {
  getElectronDir,
  getElectronBinaryPath,
  getMissingReason,
  isElectronInstalled,
  ensureElectron
};

if (require.main === module) {
  const ok = ensureElectron(ROOT_DIR);
  process.exit(ok ? 0 : 1);
}
