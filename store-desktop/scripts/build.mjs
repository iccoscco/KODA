// Arma build-resources/ para el instalador de KODA Caja:
//   backend/store-backend.jar   (Spring Boot, perfil edge)
//   jre/                        (Java 21 reducido con jlink: la PC de la caja no necesita Java)
//   frontend/                   (Next standalone en modo caja)
//
// Requisitos en la máquina que compila: Maven, Node y un JDK 21 (KODA_JDK o JAVA_HOME).
// Uso: node scripts/build.mjs [--skip-backend] [--skip-frontend] [--skip-jre]

import { execSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const desktop = path.resolve(here, "..");
const root = path.resolve(desktop, "..");
const out = path.join(desktop, "build-resources");
const args = new Set(process.argv.slice(2));

function run(cmd, cwd, env = {}) {
    console.log(`\n> ${cmd}   (${path.relative(root, cwd) || "."})`);
    execSync(cmd, { cwd, stdio: "inherit", env: { ...process.env, ...env } });
}

function fresh(dir) {
    fs.rmSync(dir, { recursive: true, force: true });
    fs.mkdirSync(dir, { recursive: true });
}

// ── Backend ──────────────────────────────────────────────────────────────────
if (!args.has("--skip-backend")) {
    const be = path.join(root, "store-backend");
    run("mvn -q -DskipTests package", be);
    const jar = fs.readdirSync(path.join(be, "target")).find((f) => /^store-backend-.*\.jar$/.test(f));
    if (!jar) throw new Error("No se encontró el jar del backend en store-backend/target");
    fresh(path.join(out, "backend"));
    fs.copyFileSync(path.join(be, "target", jar), path.join(out, "backend", "store-backend.jar"));
}

// ── Java reducido ────────────────────────────────────────────────────────────
if (!args.has("--skip-jre")) {
    const jdk = process.env.KODA_JDK || process.env.JAVA_HOME;
    if (!jdk) throw new Error("Define KODA_JDK (o JAVA_HOME) con la ruta de un JDK 21.");
    const jlink = path.join(jdk, "bin", process.platform === "win32" ? "jlink.exe" : "jlink");
    if (!fs.existsSync(jlink)) throw new Error("No existe " + jlink);
    const modules = [
        "java.base", "java.compiler", "java.desktop", "java.instrument", "java.logging", "java.management",
        "java.naming", "java.net.http", "java.prefs", "java.rmi", "java.scripting", "java.security.jgss",
        "java.security.sasl", "java.sql", "java.transaction.xa", "java.xml", "jdk.charsets", "jdk.crypto.ec",
        "jdk.localedata", "jdk.management", "jdk.net", "jdk.unsupported", "jdk.zipfs",
    ].join(",");
    fs.rmSync(path.join(out, "jre"), { recursive: true, force: true });
    run(`"${jlink}" --add-modules ${modules} --include-locales=en,es --strip-debug --no-man-pages ` +
        `--no-header-files --compress=zip-6 --output "${path.join(out, "jre")}"`, desktop);
}

// ── Frontend ─────────────────────────────────────────────────────────────────
if (!args.has("--skip-frontend")) {
    const fe = path.join(root, "store-frontend");
    run("npm run build", fe, {
        NEXT_OUTPUT: "standalone",
        NEXT_PUBLIC_KODA_EDGE: "1",
        NEXT_PUBLIC_APP_URL: "/api",
        BACKEND_URL: "http://127.0.0.1:18080",
    });
    const dest = path.join(out, "frontend");
    fresh(dest);
    fs.cpSync(path.join(fe, ".next", "standalone"), dest, { recursive: true });
    fs.cpSync(path.join(fe, ".next", "static"), path.join(dest, ".next", "static"), { recursive: true });
    if (fs.existsSync(path.join(fe, "public"))) {
        fs.cpSync(path.join(fe, "public"), path.join(dest, "public"), { recursive: true });
    }
}

console.log("\nRecursos listos en", out);
