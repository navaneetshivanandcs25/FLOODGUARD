import mysql from "mysql2/promise";

let pool = null;

export function isDbConfigured() {
  return Boolean(process.env.DATABASE_URL || (process.env.MYSQL_HOST && process.env.MYSQL_USER));
}

export function getPool() {
  if (!isDbConfigured()) return null;
  if (pool) return pool;

  const ssl =
    process.env.MYSQL_SSL === "false"
      ? undefined
      : {
          rejectUnauthorized: process.env.MYSQL_SSL_STRICT === "true",
          ca: process.env.MYSQL_CA_CERT || undefined,
        };

  if (process.env.DATABASE_URL) {
    const u = new URL(process.env.DATABASE_URL);
    pool = mysql.createPool({
      host: u.hostname,
      port: Number(u.port || 3306),
      user: decodeURIComponent(u.username),
      password: decodeURIComponent(u.password),
      database: u.pathname.replace(/^\//, "") || "floodguard_db",
      ssl,
      waitForConnections: true,
      connectionLimit: 5,
    });
  } else {
    pool = mysql.createPool({
      host: process.env.MYSQL_HOST,
      port: Number(process.env.MYSQL_PORT || 3306),
      user: process.env.MYSQL_USER,
      password: process.env.MYSQL_PASSWORD,
      database: process.env.MYSQL_DATABASE || "floodguard_db",
      ssl,
      waitForConnections: true,
      connectionLimit: 5,
    });
  }
  return pool;
}

export async function readJsonBody(req) {
  if (req.body && typeof req.body === "object") return req.body;
  const chunks = [];
  for await (const chunk of req) chunks.push(chunk);
  const raw = Buffer.concat(chunks).toString("utf8");
  return raw ? JSON.parse(raw) : {};
}

export function sendJson(res, status, data) {
  res.statusCode = status;
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.end(JSON.stringify(data));
}
