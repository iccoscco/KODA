// KODA Caja: app de escritorio de la caja instalada.
//
// Levanta en esta PC el backend (perfil "edge", base SQLite local) y el frontend (Next
// standalone), espera a que respondan y abre la ventana. La caja trabaja siempre contra
// su base local; el backend sincroniza con la nube en segundo plano cuando hay internet.
//
// Datos: %APPDATA%\KODA Caja\data  (koda.db, backups\, logs\, jwt.secret)

const { app, BrowserWindow, dialog, shell } = require("electron");
const { spawn, execFile } = require("child_process");
const crypto = require("crypto");
const fs = require("fs");
const http = require("http");
const path = require("path");

const BACKEND_PORT = 18080;
const FRONTEND_PORT = 17300;
const HOST = "127.0.0.1";
const START_TIMEOUT_MS = 180_000;

const resources = app.isPackaged ? process.resourcesPath : path.join(__dirname, "build-resources");
const dataDir = path.join(app.getPath("userData"), "data");
const logsDir = path.join(dataDir, "logs");

let backend = null;
let frontend = null;
let mainWindow = null;
let splash = null;
let quitting = false;

// Una sola instancia: dos procesos sobre la misma base local no deben convivir.
if (!app.requestSingleInstanceLock()) {
    app.quit();
} else {
    app.on("second-instance", () => {
        if (mainWindow) {
            if (mainWindow.isMinimized()) mainWindow.restore();
            mainWindow.focus();
        }
    });
    app.whenReady().then(start);
}

function jwtSecret() {
    const file = path.join(dataDir, "jwt.secret");
    if (!fs.existsSync(file)) {
        fs.writeFileSync(file, crypto.randomBytes(32).toString("hex"), { mode: 0o600 });
    }
    return fs.readFileSync(file, "utf8").trim();
}

function logStream(name) {
    return fs.createWriteStream(path.join(logsDir, name), { flags: "a" });
}

function startBackend() {
    const java = path.join(resources, "jre", "bin", process.platform === "win32" ? "java.exe" : "java");
    const jar = path.join(resources, "backend", "store-backend.jar");
    const out = logStream("backend.log");
    backend = spawn(java, ["-Duser.timezone=UTC", "-Xmx512m", "-Dfile.encoding=UTF-8", "-jar", jar], {
        cwd: dataDir,
        windowsHide: true,
        env: {
            ...process.env,
            SPRING_PROFILES_ACTIVE: "edge",
            KODA_DATA_DIR: dataDir,
            KODA_BACKEND_PORT: String(BACKEND_PORT),
            JWT_SECRET: jwtSecret(),
            JWT_ISSUER: "koda-caja",
            CORS_ALLOWED_ORIGINS: `http://${HOST}:${FRONTEND_PORT}`,
        },
    });
    backend.stdout.pipe(out);
    backend.stderr.pipe(out);
    backend.on("exit", (code) => onChildExit("backend", code));
}

function startFrontend() {
    const dir = path.join(resources, "frontend");
    const out = logStream("frontend.log");
    // El Node que trae Electron ejecuta el servidor de Next.
    frontend = spawn(process.execPath, [path.join(dir, "server.js")], {
        cwd: dir,
        windowsHide: true,
        env: {
            ...process.env,
            ELECTRON_RUN_AS_NODE: "1",
            NODE_ENV: "production",
            PORT: String(FRONTEND_PORT),
            HOSTNAME: HOST,
        },
    });
    frontend.stdout.pipe(out);
    frontend.stderr.pipe(out);
    frontend.on("exit", (code) => onChildExit("frontend", code));
}

function onChildExit(name, code) {
    if (quitting) return;
    dialog.showErrorBox(
        "KODA Caja",
        `El componente "${name}" se detuvo (código ${code}). La aplicación se reiniciará.\n\n` +
            `Las ventas ya registradas están guardadas en este equipo.\nRegistro: ${path.join(logsDir, name + ".log")}`,
    );
    stopChildren().then(() => {
        // Se reintenta una sola vez; si vuelve a fallar, se cierra (evita un bucle de errores).
        if (!process.argv.includes("--relaunched")) {
            app.relaunch({ args: process.argv.slice(1).concat(["--relaunched"]) });
        }
        app.exit(0);
    });
}

function waitFor(url) {
    const deadline = Date.now() + START_TIMEOUT_MS;
    return new Promise((resolve, reject) => {
        const attempt = () => {
            const req = http.get(url, (res) => {
                res.resume();
                if (res.statusCode && res.statusCode < 500) return resolve();
                retry();
            });
            req.on("error", retry);
            req.setTimeout(3000, () => req.destroy());
        };
        const retry = () => {
            if (Date.now() > deadline) return reject(new Error("Tiempo de espera agotado: " + url));
            setTimeout(attempt, 700);
        };
        attempt();
    });
}

function killTree(child) {
    return new Promise((resolve) => {
        if (!child || child.exitCode !== null) return resolve();
        if (process.platform === "win32") {
            execFile("taskkill", ["/PID", String(child.pid), "/T", "/F"], () => resolve());
        } else {
            child.kill("SIGTERM");
            resolve();
        }
    });
}

function stopChildren() {
    quitting = true;
    return Promise.all([killTree(frontend), killTree(backend)]);
}

async function start() {
    fs.mkdirSync(logsDir, { recursive: true });

    splash = new BrowserWindow({ width: 420, height: 260, frame: false, resizable: false, show: true });
    splash.loadFile(path.join(__dirname, "splash.html"));

    try {
        startBackend();
        startFrontend();
        await waitFor(`http://${HOST}:${BACKEND_PORT}/api/edge/status`);
        await waitFor(`http://${HOST}:${FRONTEND_PORT}/login`);
    } catch (e) {
        dialog.showErrorBox("KODA Caja", "No se pudo iniciar la caja.\n\n" + e.message + "\n\nRegistros: " + logsDir);
        await stopChildren();
        app.exit(1);
        return;
    }

    mainWindow = new BrowserWindow({
        width: 1366,
        height: 820,
        show: false,
        title: "KODA Caja",
        autoHideMenuBar: true,
        webPreferences: { contextIsolation: true, sandbox: true },
    });
    mainWindow.setMenuBarVisibility(false);
    // Enlaces externos en el navegador del sistema.
    mainWindow.webContents.setWindowOpenHandler(({ url }) => {
        if (!url.startsWith(`http://${HOST}:${FRONTEND_PORT}`)) {
            shell.openExternal(url);
            return { action: "deny" };
        }
        return { action: "allow" };
    });
    await mainWindow.loadURL(`http://${HOST}:${FRONTEND_PORT}/`);
    mainWindow.maximize();
    mainWindow.show();
    if (splash) {
        splash.destroy();
        splash = null;
    }
    mainWindow.on("closed", () => (mainWindow = null));

    checkForUpdates();
}

function checkForUpdates() {
    if (!app.isPackaged) return;
    try {
        const { autoUpdater } = require("electron-updater");
        // Baja la versión nueva en segundo plano y la instala al cerrar la app (no interrumpe ventas).
        autoUpdater.autoInstallOnAppQuit = true;
        const log = logStream("updater.log");
        const line = (lvl) => (m) => log.write(`${new Date().toISOString()} ${lvl} ${m}
`);
        autoUpdater.logger = { info: line("INFO"), warn: line("WARN"), error: line("ERROR"), debug: () => {} };
        autoUpdater.on("update-downloaded", (info) => {
            if (mainWindow) {
                mainWindow.setTitle(`KODA Caja — versión ${info.version} lista: se instalará al cerrar`);
            }
        });
        autoUpdater.checkForUpdates().catch(() => { /* sin internet o sin servidor de actualizaciones */ });
        // Revisa de nuevo cada 6 horas (la caja puede quedar abierta días).
        setInterval(() => autoUpdater.checkForUpdates().catch(() => {}), 6 * 60 * 60 * 1000);
    } catch {
        /* electron-updater no disponible */
    }
}

app.on("window-all-closed", async () => {
    await stopChildren();
    app.quit();
});

app.on("before-quit", () => {
    quitting = true;
});

app.on("will-quit", (e) => {
    if (backend?.exitCode === null || frontend?.exitCode === null) {
        e.preventDefault();
        stopChildren().then(() => app.exit(0));
    }
});
