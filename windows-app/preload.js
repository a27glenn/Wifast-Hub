const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("wifastDesktop", {
  isDesktop: true,
  platform: process.platform,
  startGoogleSignIn: () => ipcRenderer.invoke("wifast:start-google-signin"),
  openExternalUrl: (url) => ipcRenderer.invoke("wifast:open-external", url),
  showDesktopNotification: (title, body) =>
    ipcRenderer.invoke("wifast:show-notification", { title, body }),
  getDeepLinkReferral: () => ipcRenderer.invoke("wifast:get-deep-link-ref"),
  createDesktopShortcut: () => ipcRenderer.invoke("wifast:create-desktop-shortcut"),
  onGoogleSignInResult: (callback) => {
    const listener = (_event, payload) => callback(payload);
    ipcRenderer.on("wifast:google-signin-result", listener);
    return () => ipcRenderer.removeListener("wifast:google-signin-result", listener);
  }
});
